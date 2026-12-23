package ru.founders.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class EntityValidationTest {

    private static final LocalDate START_DATE =
            LocalDate.of(2025, 1, 1);

    private final LegalEntity company =
            new LegalEntity("Компания А");

    private final LegalEntity legalFounder =
            new LegalEntity("Компания Б");

    private final Individual individual =
            new Individual("Иванов Иван Иванович");

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectInvalidCompanyName(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new LegalEntity(name));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void shouldRejectInvalidFullName(String name) {
        assertThrows(IllegalArgumentException.class,
                () -> new Individual(name));
    }

    @Test
    void shouldAcceptValidNames() {
        assertEquals("Компания А", company.getName());
        assertEquals("Иванов Иван Иванович",
                individual.getFullName());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "0", "100", "12.345678901234567890"
    })
    void shouldAcceptValidShare(String value) {

        BigDecimal share = value == null
                ? null : new BigDecimal(value);

        Founder founder = new Founder(
                company, null, individual,
                share, START_DATE, null
        );

        assertEquals(share, founder.getSharePercent());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "-0.01", "100.01", "0.0000000000000000001"
    })
    void shouldRejectInvalidShare(String value) {

        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        company, null, individual,
                        new BigDecimal(value),
                        START_DATE, null
                ));
    }

    @Test
    void shouldRejectMissingCompany() {
        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        null, null, individual,
                        BigDecimal.TEN, START_DATE, null
                ));
    }

    @Test
    void shouldRejectMissingFounder() {
        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        company, null, null,
                        BigDecimal.TEN, START_DATE, null
                ));
    }

    @Test
    void shouldRejectBothFounderTypes() {
        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        company, legalFounder, individual,
                        BigDecimal.TEN, START_DATE, null
                ));
    }

    @Test
    void shouldRejectMissingStartDate() {
        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        company, null, individual,
                        BigDecimal.TEN, null, null
                ));
    }

    @Test
    void shouldRejectEndDateBeforeStartDate() {
        assertThrows(IllegalArgumentException.class,
                () -> new Founder(
                        company, null, individual,
                        BigDecimal.TEN, START_DATE,
                        START_DATE.minusDays(1)
                ));
    }

    @Test
    void shouldAcceptSelfOwnershipAndSameDayPeriod() {

        Founder founder = new Founder(
                company, company, null,
                BigDecimal.TEN, START_DATE, START_DATE
        );

        assertSame(company, founder.getCompany());
        assertSame(company, founder.getFounderLegalEntity());
        assertNull(founder.getFounderIndividual());
        assertEquals(START_DATE, founder.getStartDate());
        assertEquals(START_DATE, founder.getEndDate());
    }
}