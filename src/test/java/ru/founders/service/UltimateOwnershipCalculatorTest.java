package ru.founders.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static ru.founders.service.UltimateOwnershipResult.Status.*;

class UltimateOwnershipCalculatorTest {

    @Test
    void shouldCalculateDirectShares() {

        var result = calculate(Map.of(
                1L, List.of(
                        person(1, "100"),
                        person(2, "0.00")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");
        assertShare(result, 1, "100", false);
        assertShare(result, 2, "0", false);
    }

    @Test
    void shouldCombineDirectAndIndirectShares() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "60"),
                        person(1, "40")
                ),
                2L, List.of(
                        person(1, "50"),
                        person(2, "50")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertShare(result, 1, "70", false);
        assertShare(result, 2, "30", false);
    }

    @Test
    void shouldCalculateDecimalShares() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "33.3"),
                        person(1, "66.7")
                ),
                2L, List.of(
                        person(1, "90"),
                        person(2, "10")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertShare(result, 1, "96.67", false);
        assertShare(result, 2, "3.33", false);
    }

    @Test
    void shouldCalculateTwoCompanyCycle() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "40"),
                        person(1, "60")
                ),
                2L, List.of(
                        legal(1, "50"),
                        person(2, "50")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertShare(result, 1, "75", false);
        assertShare(result, 2, "25", false);
    }

    @Test
    void shouldCalculateAlmostCompleteSelfOwnership() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(1, "99.999999999999999999"),
                        person(1, "0.000000000000000001")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertShare(result, 1, "100", false);
    }

    @Test
    void shouldCalculateRepeatingFractions() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(1, "70"),
                        person(1, "10"),
                        person(2, "20")
                )
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertShare(
                result, 1,
                "33.33333333333333333333333333333333",
                false
        );

        assertShare(
                result, 2,
                "66.66666666666666666666666666666667",
                false
        );
    }

    @Test
    void shouldHandleClosedCycle() {

        var result = calculate(Map.of(
                1L, List.of(legal(2, "100")),
                2L, List.of(legal(1, "100"))
        ));

        assertTotals(result, UNALLOCATED, "0", "100");

        assertTrue(result.founders().isEmpty());
    }

    @Test
    void shouldPreservePartiallyUnallocatedShare() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "50"),
                        person(1, "50")
                ),
                2L, List.of(legal(2, "100"))
        ));

        assertTotals(result, UNALLOCATED, "50", "50");

        assertShare(result, 1, "50", false);
    }

    @Test
    void shouldHandleUnknownShareInsideCycle() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, null),
                        person(1, "50")
                ),
                2L, List.of(
                        legal(1, "50"),
                        person(2, "50")
                )
        ));

        assertTotals(result, INCOMPLETE, "50", "50");

        assertShare(result, 1, "50", true);
        assertShare(result, 2, "0", true);
    }

    @Test
    void shouldIgnoreZeroLegalShare() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "0.00"),
                        person(1, "100")
                ),
                2L, List.of()
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertEquals(1, result.founders().size());
        assertShare(result, 1, "100", false);
    }

    @Test
    void shouldPreserveUnknownShareWhenKnownSumIs100() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, null),
                        person(1, "40"),
                        person(2, "60")
                ),
                2L, List.of(
                        person(1, "0"),
                        person(3, "100")
                )
        ));

        assertTotals(result, INCOMPLETE, "100", "0");

        assertShare(result, 1, "40", false);
        assertShare(result, 2, "60", false);
        assertShare(result, 3, "0", true);
    }

    @Test
    void shouldRejectExcessiveKnownSumWithNull() {

        var result = calculate(Map.of(
                1L, List.of(
                        person(1, "60"),
                        person(2, "60"),
                        person(3, null)
                )
        ));

        assertInvalid(result, 1L);
    }

    @Test
    void shouldRejectInvalidIntermediateCompany() {

        var result = calculate(Map.of(
                1L, List.of(legal(2, "100")),
                2L, List.of(person(1, "90"))
        ));

        assertInvalid(result, 2L);
    }

    @Test
    void shouldRejectCompanyWithoutFounders() {

        var result = calculate(Map.of(
                1L, List.of()
        ));

        assertInvalid(result, 1L);
    }

    @Test
    void shouldPreserveUnknownDirectShare() {

        var result = calculate(Map.of(
                1L, List.of(
                        person(1, "70"),
                        person(2, null)
                )
        ));

        assertTotals(result, INCOMPLETE, "70", "30");

        assertShare(result, 1, "70", false);
        assertShare(result, 2, "0", true);
    }

    @Test
    void shouldCombineMultiplePaths() {

        var result = calculate(Map.of(
                1L, List.of(
                        legal(2, "50"),
                        legal(3, "50")
                ),
                2L, List.of(legal(4, "100")),
                3L, List.of(legal(4, "100")),
                4L, List.of(person(1, "100"))
        ));

        assertTotals(result, COMPLETE, "100", "0");

        assertEquals(1, result.founders().size());
        assertShare(result, 1, "100", false);
    }

    @Test
    void shouldRejectNullService() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new UltimateOwnershipCalculator(null)
        );
    }

    private static UltimateOwnershipResult calculate(
            Map<Long, List<DirectFounder>> graph
    ) {
        return UltimateOwnershipCalculator.calculateFromGraph(
                1L, graph
        );
    }

    private static DirectFounder legal(long id, String share) {
        return new DirectFounder(
                DirectFounder.Type.LEGAL_ENTITY,
                id,
                "Компания " + id,
                share == null ? null : new BigDecimal(share)
        );
    }

    private static DirectFounder person(long id, String share) {
        return new DirectFounder(
                DirectFounder.Type.INDIVIDUAL,
                id,
                "ФЛ " + id,
                share == null ? null : new BigDecimal(share)
        );
    }

    private static void assertTotals(
            UltimateOwnershipResult result,
            UltimateOwnershipResult.Status status,
            String known,
            String unresolved
    ) {
        assertEquals(status, result.status());

        assertEquals(
                0,
                new BigDecimal(known)
                        .compareTo(result.knownTotalSharePercent())
        );

        assertEquals(
                0,
                new BigDecimal(unresolved)
                        .compareTo(result.unresolvedSharePercent())
        );

        assertTrue(result.invalidCompanyIds().isEmpty());
    }

    private static void assertShare(
            UltimateOwnershipResult result,
            long id,
            String expected,
            boolean unknown
    ) {
        var founder = result.founders().stream()
                .filter(item -> item.individualId() == id)
                .findFirst()
                .orElseThrow();

        assertEquals("ФЛ " + id, founder.fullName());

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

    private static void assertInvalid(
            UltimateOwnershipResult result,
            long companyId
    ) {
        assertEquals(INVALID, result.status());

        assertEquals(
                List.of(companyId),
                result.invalidCompanyIds()
        );

        assertTrue(result.founders().isEmpty());
        assertNull(result.knownTotalSharePercent());
        assertNull(result.unresolvedSharePercent());
    }
}