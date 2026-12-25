package ru.founders.service;

import java.math.BigDecimal;
import java.util.List;

public record UltimateOwnershipResult(
        Status status,
        List<FounderShare> founders,
        BigDecimal knownTotalSharePercent,
        BigDecimal unresolvedSharePercent,
        List<Long> invalidCompanyIds
) {

    public UltimateOwnershipResult {
        founders = List.copyOf(founders);
        invalidCompanyIds = List.copyOf(invalidCompanyIds);
    }

    public enum Status {
        COMPLETE,
        INCOMPLETE,
        UNALLOCATED,
        INVALID
    }

    public record FounderShare(
            long individualId,
            String fullName,
            BigDecimal knownSharePercent,
            boolean hasUnknownContribution
    ) {
    }
}