package ru.founders.service;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;
import ru.founders.persistence.HibernateFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FounderOwnershipGraphTest {

    private static final LocalDate DATE =
            LocalDate.of(2025, 6, 1);

    private SessionFactory factory;
    private FounderService service;

    private LegalEntity companyA;
    private LegalEntity companyB;
    private LegalEntity companyC;
    private LegalEntity companyD;
    private LegalEntity disconnectedCompany;
    private LegalEntity zeroCompany;
    private LegalEntity unknownCompany;

    private Individual person;

    @BeforeEach
    void setUp() {

        factory = HibernateFactory.create(
                "jdbc:h2:mem:founders_" + UUID.randomUUID(),
                "create-drop"
        );

        service = new FounderService(factory);

        companyA = new LegalEntity("Компания А");
        companyB = new LegalEntity("Компания Б");
        companyC = new LegalEntity("Компания В");
        companyD = new LegalEntity("Компания Г");

        disconnectedCompany =
                new LegalEntity("Отдельная компания");

        zeroCompany =
                new LegalEntity("Компания с нулевой долей");

        unknownCompany =
                new LegalEntity("Компания с неизвестной долей");

        person = new Individual("Иванов Иван Иванович");

        factory.inTransaction(session -> {

            session.persist(companyA);
            session.persist(companyB);
            session.persist(companyC);
            session.persist(companyD);
            session.persist(disconnectedCompany);
            session.persist(zeroCompany);
            session.persist(unknownCompany);
            session.persist(person);

            session.persist(new Founder(
                    companyA, companyB, null,
                    BigDecimal.valueOf(60), DATE, null
            ));

            session.persist(new Founder(
                    companyA, companyC, null,
                    BigDecimal.valueOf(40), DATE, null
            ));

            session.persist(new Founder(
                    companyB, companyD, null,
                    BigDecimal.valueOf(50), DATE, null
            ));

            session.persist(new Founder(
                    companyB, null, person,
                    BigDecimal.valueOf(50), DATE, null
            ));

            session.persist(new Founder(
                    companyC, companyD, null,
                    BigDecimal.valueOf(100), DATE, null
            ));

            session.persist(new Founder(
                    companyD, companyA, null,
                    BigDecimal.valueOf(25), DATE, null
            ));

            session.persist(new Founder(
                    companyD, null, person,
                    BigDecimal.valueOf(75), DATE, null
            ));

            session.persist(new Founder(
                    companyA, zeroCompany, null,
                    BigDecimal.ZERO, DATE, null
            ));

            session.persist(new Founder(
                    companyA, unknownCompany, null,
                    null, DATE, null
            ));

            session.persist(new Founder(
                    companyA, disconnectedCompany, null,
                    BigDecimal.TEN,
                    DATE.minusDays(10),
                    DATE.minusDays(1)
            ));

            session.persist(new Founder(
                    companyA, disconnectedCompany, null,
                    BigDecimal.TEN,
                    DATE.plusDays(1), null
            ));
        });
    }

    @AfterEach
    void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    @Test
    void shouldLoadGraphWithCyclesAndRepeatedCompanies() {

        Map<Long, List<DirectFounder>> graph =
                service.findOwnershipGraph(
                        companyA.getId(), DATE
                );

        assertEquals(Set.of(
                companyA.getId(),
                companyB.getId(),
                companyC.getId(),
                companyD.getId(),
                zeroCompany.getId(),
                unknownCompany.getId()
        ), graph.keySet());

        assertEquals(4, graph.get(companyA.getId()).size());
        assertEquals(2, graph.get(companyB.getId()).size());
        assertEquals(1, graph.get(companyC.getId()).size());
        assertEquals(2, graph.get(companyD.getId()).size());

        assertFalse(
                graph.containsKey(disconnectedCompany.getId())
        );

        assertTrue(graph.get(companyD.getId())
                .stream()
                .anyMatch(founder ->
                        founder.type()
                                == DirectFounder.Type.LEGAL_ENTITY
                                && founder.id() == companyA.getId()
                ));

        assertTrue(graph.get(companyB.getId())
                .stream()
                .anyMatch(founder ->
                        founder.type()
                                == DirectFounder.Type.INDIVIDUAL
                                && founder.id() == person.getId()
                ));
    }

    @Test
    void shouldPreserveUnknownAndZeroShares() {

        Map<Long, List<DirectFounder>> graph =
                service.findOwnershipGraph(
                        companyA.getId(), DATE
                );

        DirectFounder zero = graph.get(companyA.getId())
                .stream()
                .filter(founder ->
                        founder.type()
                                == DirectFounder.Type.LEGAL_ENTITY
                                && founder.id() == zeroCompany.getId()
                )
                .findFirst()
                .orElseThrow();

        DirectFounder unknown = graph.get(companyA.getId())
                .stream()
                .filter(founder ->
                        founder.type()
                                == DirectFounder.Type.LEGAL_ENTITY
                                && founder.id() == unknownCompany.getId()
                )
                .findFirst()
                .orElseThrow();

        assertEquals(0,
                BigDecimal.ZERO.compareTo(zero.sharePercent()));

        assertNull(unknown.sharePercent());
    }

    @Test
    void shouldReturnRootWithoutFounders() {

        Map<Long, List<DirectFounder>> graph =
                service.findOwnershipGraph(
                        disconnectedCompany.getId(), DATE
                );

        assertEquals(1, graph.size());

        assertTrue(
                graph.get(disconnectedCompany.getId()).isEmpty()
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MAX_VALUE})
    void shouldRejectInvalidCompanyId(long id) {

        assertThrows(IllegalArgumentException.class,
                () -> service.findOwnershipGraph(id, DATE));
    }

    @Test
    void shouldRejectMissingDate() {

        assertThrows(IllegalArgumentException.class,
                () -> service.findOwnershipGraph(
                        companyA.getId(), null
                ));
    }
}