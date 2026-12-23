package ru.founders.service;

import java.math.BigDecimal;

public record ShareValidationResult(
        Status status,
        BigDecimal knownShareSum,
        boolean hasUnknownShares
) {

    public enum Status {
        VALID,
        INVALID,
        INCOMPLETE
    }
}