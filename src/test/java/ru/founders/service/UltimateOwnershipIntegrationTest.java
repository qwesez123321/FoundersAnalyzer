package ru.founders.service;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;
import ru.founders.persistence.HibernateFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static ru.founders.service.UltimateOwnershipResult.Status.*;

class UltimateOwnershipIntegrationTest {

    private static final LocalDate DATE =
            LocalDate.of(2025, 6, 1);

    private SessionFactory factory;
    private UltimateOwnershipCalculator calculator;

    @BeforeEach
    void setUp() {
        factory = HibernateFactory.create(
                "jdbc:h2:mem:" + UUID.randomUUID(),
                "create-drop"
        );

        calculator = new UltimateOwnershipCalculator(
                new FounderService(factory)
        );
    }

    @AfterEach
    void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    @Test
    void shouldCalculateCycleFromDatabase() {

        LegalEntity companyA = new LegalEntity("Компания А");
        LegalEntity companyB = new LegalEntity("Компания Б");

        Individual ivanov = new Individual("Иванов Иван Иванович");
        Individual petrov = new Individual("Петров Петр Петрович");

        factory.inTransaction(session -> {

            session.persist(companyA);
            session.persist(companyB);
            session.persist(ivanov);
            session.persist(petrov);

            session.persist(new Founder(
                    companyA, companyB, null,
                    new BigDecimal("40"), DATE, null
            ));

            session.persist(new Founder(
                    companyA, null, ivanov,
                    new BigDecimal("60"), DATE, null
            ));

            session.persist(new Founder(
                    companyB, companyA, null,
                    new BigDecimal("50"), DATE, null
            ));

            session.persist(new Founder(
                    companyB, null, petrov,
                    new BigDecimal("50"), DATE, null
            ));
        });

        var result = calculator.calculate(
                companyA.getId(), DATE
        );

        assertEquals(COMPLETE, result.status());
        assertEquals(2, result.founders().size());

        assertShare(result, ivanov, "75", false);
        assertShare(result, petrov, "25", false);

        assertEquals(
                0,
                new BigDecimal("100")
                        .compareTo(result.knownTotalSharePercent())
        );
    }

    @Test
    void shouldHandleUnknownShareFromDatabase() {

        LegalEntity company = new LegalEntity("Компания");

        Individual ivanov = new Individual("Иванов Иван Иванович");
        Individual petrov = new Individual("Петров Петр Петрович");

        factory.inTransaction(session -> {

            session.persist(company);
            session.persist(ivanov);
            session.persist(petrov);

            session.persist(new Founder(
                    company, null, ivanov,
                    new BigDecimal("60"), DATE, null
            ));

            session.persist(new Founder(
                    company, null, petrov,
                    null, DATE, null
            ));
        });

        var result = calculator.calculate(
                company.getId(), DATE
        );

        assertEquals(INCOMPLETE, result.status());
        assertEquals(2, result.founders().size());

        assertShare(result, ivanov, "60", false);
        assertShare(result, petrov, "0", true);

        assertEquals(
                0,
                new BigDecimal("40")
                        .compareTo(result.unresolvedSharePercent())
        );
    }

    @Test
    void shouldDetectInvalidTotalWithUnknownShare() {

        LegalEntity company = new LegalEntity("Компания");

        Individual first = new Individual("Первый учредитель");
        Individual second = new Individual("Второй учредитель");
        Individual third = new Individual("Третий учредитель");

        factory.inTransaction(session -> {

            session.persist(company);
            session.persist(first);
            session.persist(second);
            session.persist(third);

            session.persist(new Founder(
                    company, null, first,
                    new BigDecimal("60"), DATE, null
            ));

            session.persist(new Founder(
                    company, null, second,
                    new BigDecimal("60"), DATE, null
            ));

            session.persist(new Founder(
                    company, null, third,
                    null, DATE, null
            ));
        });

        var result = calculator.calculate(
                company.getId(), DATE
        );

        assertEquals(INVALID, result.status());
        assertTrue(result.founders().isEmpty());

        assertEquals(
                List.of(company.getId()),
                result.invalidCompanyIds()
        );

        assertNull(result.knownTotalSharePercent());
        assertNull(result.unresolvedSharePercent());
    }

    @Test
    void shouldHandleClosedCycleFromDatabase() {

        LegalEntity companyA = new LegalEntity("Компания А");
        LegalEntity companyB = new LegalEntity("Компания Б");

        factory.inTransaction(session -> {

            session.persist(companyA);
            session.persist(companyB);

            session.persist(new Founder(
                    companyA, companyB, null,
                    new BigDecimal("100"), DATE, null
            ));

            session.persist(new Founder(
                    companyB, companyA, null,
                    new BigDecimal("100"), DATE, null
            ));
        });

        var result = calculator.calculate(
                companyA.getId(), DATE
        );

        assertEquals(UNALLOCATED, result.status());
        assertTrue(result.founders().isEmpty());

        assertEquals(
                0,
                new BigDecimal("100")
                        .compareTo(result.unresolvedSharePercent())
        );
    }

    @Test
    void shouldCalculateSharesForRequestedDate() {

        LegalEntity company = new LegalEntity("Компания");

        Individual previous = new Individual("Предыдущий учредитель");
        Individual current = new Individual("Текущий учредитель");
        Individual future = new Individual("Будущий учредитель");

        factory.inTransaction(session -> {

            session.persist(company);
            session.persist(previous);
            session.persist(current);
            session.persist(future);

            session.persist(new Founder(
                    company, null, previous,
                    new BigDecimal("100"),
                    DATE.minusDays(10),
                    DATE.minusDays(1)
            ));

            session.persist(new Founder(
                    company, null, current,
                    new BigDecimal("100"),
                    DATE,
                    DATE
            ));

            session.persist(new Founder(
                    company, null, future,
                    new BigDecimal("100"),
                    DATE.plusDays(1),
                    null
            ));
        });

        var previousResult = calculator.calculate(
                company.getId(), DATE.minusDays(1)
        );

        var currentResult = calculator.calculate(
                company.getId(), DATE
        );

        var futureResult = calculator.calculate(
                company.getId(), DATE.plusDays(1)
        );

        assertEquals(COMPLETE, previousResult.status());
        assertEquals(COMPLETE, currentResult.status());
        assertEquals(COMPLETE, futureResult.status());

        assertEquals(1, previousResult.founders().size());
        assertEquals(1, currentResult.founders().size());
        assertEquals(1, futureResult.founders().size());

        assertShare(previousResult, previous, "100", false);
        assertShare(currentResult, current, "100", false);
        assertShare(futureResult, future, "100", false);
    }

    @Test
    void shouldRejectInvalidArguments() {

        LegalEntity company = new LegalEntity("Компания");

        factory.inTransaction(session ->
                session.persist(company)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(0, DATE)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(Long.MAX_VALUE, DATE)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> calculator.calculate(company.getId(), null)
        );
    }

    private static void assertShare(
            UltimateOwnershipResult result,
            Individual individual,
            String expected,
            boolean unknown
    ) {

        var founder = result.founders().stream()
                .filter(item ->
                        item.individualId() == individual.getId()
                )
                .findFirst()
                .orElseThrow();

        assertEquals(
                individual.getFullName(),
                founder.fullName()
        );

        assertEquals(
                0,
                new BigDecimal(expected)
                        .compareTo(founder.knownSharePercent())
        );

        assertEquals(
                unknown,
                founder.hasUnknownContribution()
        );
    }
}