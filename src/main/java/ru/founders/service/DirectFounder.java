package ru.founders.service;

import java.math.BigDecimal;

public record DirectFounder(
        Type type,
        long id,
        String name,
        BigDecimal sharePercent
) {

    public enum Type {
        LEGAL_ENTITY,
        INDIVIDUAL
    }
}