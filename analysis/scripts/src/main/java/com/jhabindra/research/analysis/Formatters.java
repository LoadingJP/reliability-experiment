package com.jhabindra.research.analysis;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Formatters {
    private Formatters() {
    }

    static String text(String value) {
        return value == null ? "" : value;
    }

    static String bool(Boolean value) {
        return value == null ? "" : value.toString();
    }

    static String integer(Number value) {
        return value == null ? "" : String.valueOf(value.longValue());
    }

    static String decimal(Double value) {
        if (value == null || value.isNaN() || value.isInfinite()) {
            return "";
        }
        BigDecimal decimal = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros();
        return decimal.compareTo(BigDecimal.ZERO) == 0 ? "0" : decimal.toPlainString();
    }

    static String decimal(double value) {
        return decimal(Double.valueOf(value));
    }
}
