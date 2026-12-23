package ru.founders.service;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;
import ru.founders.persistence.HibernateFactory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ShareValidationServiceTest {

    private static final LocalDate DATE =
            LocalDate.of(2025, 6, 1);

    private static final BigDecimal FULL_SHARE =
            BigDecimal.valueOf(100);

    private SessionFactory factory;
    private ShareValidationService service;

    private LegalEntity company;
    private LegalEntity legalFounder;
    private Individual firstPerson;
    private Individual secondPerson;

    @BeforeEach
    void setUp() {

        factory = HibernateFactory.create(
                "jdbc:h2:mem:founders_" + UUID.randomUUID(),
                "create-drop"
        );

        service = new ShareValidationService(
                new FounderService(factory)
        );

        company = new LegalEntity("Компания А");
        legalFounder = new LegalEntity("Компания Б");

        firstPerson = new Individual("Иванов Иван Иванович");
        secondPerson = new Individual("Петров Пётр Петрович");

        factory.inTransaction(session -> {
            session.persist(company);
            session.persist(legalFounder);
            session.persist(firstPerson);
            session.persist(secondPerson);
        });
    }

    @AfterEach
    void tearDown() {
        if (factory != null) {
            factory.close();
        }
    }

    @ParameterizedTest
    @CsvSource(
            value = {
                    "40, 35, 25, 100, false, VALID",
                    "60, 40, 0, 100, false, VALID",
                    "33.333333333333333333, 33.333333333333333333, 33.333333333333333334, 100, false, VALID",
                    "60, 30, 0, 90, false, INVALID",
                    "60, 50, 0, 110, false, INVALID",
                    "60, 60, NULL, 120, true, INVALID",
                    "60, NULL, 0, 60, true, INCOMPLETE",
                    "100, NULL, 0, 100, true, INCOMPLETE",
                    "NULL, NULL, NULL, 0, true, INCOMPLETE",
                    "0, 0, 0, 0, false, INVALID"
            },
            nullValues = "NULL"
    )
    void shouldValidateShares(
            String firstShare,
            String secondShare,
            String thirdShare,
            String expectedSum,
            boolean expectedUnknown,
            ShareValidationResult.Status expectedStatus
    ) {

        persistShares(
                parseShare(firstShare),
                parseShare(secondShare),
                parseShare(thirdShare)
        );

        ShareValidationResult result =
                service.validateDirectShares(
                        company.getId(), DATE
                );

        assertResult(
                result,
                new BigDecimal(expectedSum),
                expectedUnknown,
                expectedStatus
        );
    }

    @Test
    void shouldRejectMissingFounderService() {
        assertThrows(IllegalArgumentException.class,
                () -> new ShareValidationService(null));
    }

    @Test
    void shouldReturnInvalidWhenNoFounders() {

        ShareValidationResult result =
                service.validateDirectShares(
                        company.getId(), DATE
                );

        assertResult(
                result,
                BigDecimal.ZERO,
                false,
                ShareValidationResult.Status.INVALID
        );
    }

    @Test
    void shouldValidateOnlyActiveShares() {

        persistShares(
                FULL_SHARE,
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );

        factory.inTransaction(session -> {

            session.persist(new Founder(
                    company, null, firstPerson,
                    FULL_SHARE,
                    DATE.minusDays(10),
                    DATE.minusDays(1)
            ));

            session.persist(new Founder(
                    company, null, secondPerson,
                    FULL_SHARE,
                    DATE.plusDays(1), null
            ));

            session.persist(new Founder(
                    legalFounder, company, null,
                    FULL_SHARE, DATE, null
            ));
        });

        ShareValidationResult result =
                service.validateDirectShares(
                        company.getId(), DATE
                );

        assertResult(
                result,
                FULL_SHARE,
                false,
                ShareValidationResult.Status.VALID
        );
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MAX_VALUE})
    void shouldRejectInvalidCompanyId(long id) {
        assertThrows(IllegalArgumentException.class,
                () -> service.validateDirectShares(id, DATE));
    }

    @Test
    void shouldRejectMissingDate() {
        assertThrows(IllegalArgumentException.class,
                () -> service.validateDirectShares(
                        company.getId(), null
                ));
    }

    private void persistShares(
            BigDecimal first,
            BigDecimal second,
            BigDecimal third
    ) {

        factory.inTransaction(session -> {

            session.persist(new Founder(
                    company, legalFounder, null,
                    first, DATE, null
            ));

            session.persist(new Founder(
                    company, null, firstPerson,
                    second, DATE, null
            ));

            session.persist(new Founder(
                    company, null, secondPerson,
                    third, DATE, null
            ));
        });
    }

    private static BigDecimal parseShare(String value) {
        return value == null
                ? null : new BigDecimal(value);
    }

    private static void assertResult(
            ShareValidationResult result,
            BigDecimal expectedSum,
            boolean expectedUnknown,
            ShareValidationResult.Status expectedStatus
    ) {

        assertEquals(0,
                expectedSum.compareTo(result.knownShareSum()));

        assertEquals(expectedUnknown,
                result.hasUnknownShares());

        assertEquals(expectedStatus,
                result.status());
    }
}