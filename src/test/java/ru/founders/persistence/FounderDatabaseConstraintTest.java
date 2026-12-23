package ru.founders.persistence;

import org.hibernate.SessionFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FounderDatabaseConstraintTest {

    private static final String INSERT_SQL = """
            INSERT INTO founders (
                company_id,
                founder_legal_entity_id,
                founder_individual_id,
                share_percent,
                start_date,
                end_date
            )
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    @ParameterizedTest(name = "{0}")
    @CsvSource(
            value = {
                    "No founder, true, false, false, 50, 2025-01-01, 2025-01-02, 23513",
                    "Both founders, true, true, true, 50, 2025-01-01, 2025-01-02, 23513",
                    "Negative share, true, true, false, -1, 2025-01-01, 2025-01-02, 23513",
                    "Share above 100, true, false, true, 101, 2025-01-01, 2025-01-02, 23513",
                    "Invalid dates, true, true, false, 50, 2025-01-01, 2024-12-31, 23513",
                    "No company, false, true, false, 50, 2025-01-01, 2025-01-02, 23502",
                    "No start date, true, true, false, 50, NULL, 2025-01-02, 23502"
            },
            nullValues = "NULL"
    )
    void shouldRejectInvalidDatabaseRow(
            String scenario,
            boolean hasCompany,
            boolean hasLegalFounder,
            boolean hasIndividual,
            String share,
            String startDate,
            String endDate,
            String expectedSqlState
    ) {

        String databaseUrl =
                "jdbc:h2:mem:founders_" + UUID.randomUUID();

        LegalEntity company = new LegalEntity("Компания А");
        LegalEntity legalFounder = new LegalEntity("Компания Б");
        Individual person = new Individual("Иванов Иван Иванович");

        try (SessionFactory factory =
                     HibernateFactory.create(
                             databaseUrl, "create-drop")) {

            factory.inTransaction(session -> {
                session.persist(company);
                session.persist(legalFounder);
                session.persist(person);
            });

            factory.inTransaction(session ->
                    session.doWork(connection -> {

                        try (PreparedStatement statement =
                                     connection.prepareStatement(INSERT_SQL)) {

                            statement.setObject(1,
                                    hasCompany ? company.getId() : null,
                                    Types.BIGINT);

                            statement.setObject(2,
                                    hasLegalFounder ? legalFounder.getId() : null,
                                    Types.BIGINT);

                            statement.setObject(3,
                                    hasIndividual ? person.getId() : null,
                                    Types.BIGINT);

                            statement.setBigDecimal(4,
                                    new BigDecimal(share));

                            statement.setDate(5,
                                    startDate == null
                                            ? null : Date.valueOf(startDate));

                            statement.setDate(6,
                                    endDate == null
                                            ? null : Date.valueOf(endDate));

                            SQLException exception =
                                    assertThrows(SQLException.class,
                                            statement::executeUpdate,
                                            scenario);

                            assertEquals(expectedSqlState,
                                    exception.getSQLState(),
                                    scenario);
                        }
                    })
            );
        }
    }
}