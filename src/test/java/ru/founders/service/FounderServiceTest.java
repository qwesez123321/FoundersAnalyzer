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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FounderServiceTest {

    private static final LocalDate DATE =
            LocalDate.of(2025, 6, 1);

    private static final BigDecimal SIXTY_PERCENT =
            BigDecimal.valueOf(60);

    private static final BigDecimal FULL_SHARE =
            BigDecimal.valueOf(100);

    private SessionFactory factory;
    private FounderService service;

    private LegalEntity company;
    private LegalEntity legalFounder;
    private LegalEntity otherCompany;

    private Individual individual;
    private Individual zeroFounder;

    @BeforeEach
    void setUp() {

        factory = HibernateFactory.create(
                "jdbc:h2:mem:founders_" + UUID.randomUUID(),
                "create-drop"
        );

        service = new FounderService(factory);

        company = new LegalEntity("Компания А");
        legalFounder = new LegalEntity("Компания Б");
        otherCompany = new LegalEntity("Компания В");

        individual = new Individual("Иванов Иван Иванович");
        zeroFounder = new Individual("Петров Пётр Петрович");

        factory.inTransaction(session -> {

            session.persist(company);
            session.persist(legalFounder);
            session.persist(otherCompany);
            session.persist(individual);
            session.persist(zeroFounder);

            session.persist(new Founder(
                    company, legalFounder, null,
                    SIXTY_PERCENT, DATE.minusDays(1), DATE
            ));

            session.persist(new Founder(
                    company, null, individual,
                    null, DATE, null
            ));

            session.persist(new Founder(
                    company, null, zeroFounder,
                    BigDecimal.ZERO, DATE, null
            ));

            session.persist(new Founder(
                    company, null, individual,
                    BigDecimal.TEN, DATE.minusDays(10),
                    DATE.minusDays(1)
            ));

            session.persist(new Founder(
                    company, legalFounder, null,
                    BigDecimal.TEN, DATE.plusDays(1), null
            ));

            session.persist(new Founder(
                    otherCompany, otherCompany, null,
                    FULL_SHARE, DATE, null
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
    void shouldRejectMissingFactory() {
        assertThrows(IllegalArgumentException.class,
                () -> new FounderService(null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidCompanyId(long id) {
        assertThrows(IllegalArgumentException.class,
                () -> service.findDirectFounders(id, DATE));
    }

    @Test
    void shouldRejectMissingDate() {
        assertThrows(IllegalArgumentException.class,
                () -> service.findDirectFounders(
                        company.getId(), null
                ));
    }

    @Test
    void shouldRejectUnknownCompany() {
        assertThrows(IllegalArgumentException.class,
                () -> service.findDirectFounders(
                        Long.MAX_VALUE, DATE
                ));
    }

    @Test
    void shouldReturnOnlyActiveFounders() {

        List<DirectFounder> founders =
                service.findDirectFounders(
                        company.getId(), DATE
                );

        assertEquals(3, founders.size());

        DirectFounder legal = founders.get(0);

        assertEquals(DirectFounder.Type.LEGAL_ENTITY,
                legal.type());

        assertEquals(legalFounder.getId().longValue(),
                legal.id());

        assertEquals(legalFounder.getName(), legal.name());

        assertEquals(0,
                SIXTY_PERCENT.compareTo(legal.sharePercent()));

        DirectFounder person = founders.get(1);

        assertEquals(DirectFounder.Type.INDIVIDUAL,
                person.type());

        assertEquals(individual.getId().longValue(),
                person.id());

        assertEquals(individual.getFullName(), person.name());
        assertNull(person.sharePercent());

        DirectFounder zero = founders.get(2);

        assertEquals(DirectFounder.Type.INDIVIDUAL,
                zero.type());

        assertEquals(zeroFounder.getId().longValue(),
                zero.id());

        assertEquals(zeroFounder.getFullName(), zero.name());

        assertEquals(0,
                BigDecimal.ZERO.compareTo(zero.sharePercent()));
    }

    @Test
    void shouldReturnEmptyListForCompanyWithoutFounders() {

        assertTrue(service.findDirectFounders(
                legalFounder.getId(), DATE
        ).isEmpty());
    }

    @Test
    void shouldReturnEmptyListBeforeFirstPeriod() {

        assertTrue(service.findDirectFounders(
                company.getId(), DATE.minusDays(30)
        ).isEmpty());
    }

    @Test
    void shouldReturnSelfOwnershipWithoutRecursion() {

        List<DirectFounder> founders =
                service.findDirectFounders(
                        otherCompany.getId(), DATE
                );

        assertEquals(1, founders.size());

        DirectFounder founder = founders.get(0);

        assertEquals(DirectFounder.Type.LEGAL_ENTITY,
                founder.type());

        assertEquals(otherCompany.getId().longValue(),
                founder.id());

        assertEquals(otherCompany.getName(), founder.name());

        assertEquals(0,
                FULL_SHARE.compareTo(founder.sharePercent()));
    }
}