package ru.founders.persistence;

import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import ru.founders.entity.Founder;
import ru.founders.entity.Individual;
import ru.founders.entity.LegalEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HibernateIntegrationTest {

    @Test
    void shouldSaveAndLoadFounders() {

        String databaseUrl =
                "jdbc:h2:mem:founders_" + UUID.randomUUID();

        LegalEntity company = new LegalEntity("Компания А");
        LegalEntity legalFounder = new LegalEntity("Компания Б");
        Individual person = new Individual("Иванов Иван Иванович");

        LocalDate startDate = LocalDate.of(2025, 1, 1);

        Founder firstFounder = new Founder(
                company,
                legalFounder,
                null,
                new BigDecimal("60"),
                startDate,
                null
        );

        Founder secondFounder = new Founder(
                company,
                null,
                person,
                null,
                startDate,
                null
        );

        try (SessionFactory factory =
                     HibernateFactory.create(
                             databaseUrl, "create-drop")) {

            factory.inTransaction(session -> {
                session.persist(company);
                session.persist(legalFounder);
                session.persist(person);
                session.persist(firstFounder);
                session.persist(secondFounder);
            });

            factory.inTransaction(session -> {
                Founder first = session.find(
                        Founder.class, firstFounder.getId());

                Founder second = session.find(
                        Founder.class, secondFounder.getId());

                assertNotNull(first);
                assertNotNull(second);

                assertEquals("Компания А",
                        first.getCompany().getName());

                assertEquals("Компания Б",
                        first.getFounderLegalEntity().getName());

                assertEquals(0,
                        new BigDecimal("60")
                                .compareTo(first.getSharePercent()));

                assertNull(first.getFounderIndividual());

                assertEquals("Иванов Иван Иванович",
                        second.getFounderIndividual().getFullName());

                assertNull(second.getFounderLegalEntity());
                assertNull(second.getSharePercent());

                assertEquals(startDate, second.getStartDate());
                assertNull(second.getEndDate());
            });
        }
    }
}