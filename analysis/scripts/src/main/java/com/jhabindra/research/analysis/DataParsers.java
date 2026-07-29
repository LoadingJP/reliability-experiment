package com.jhabindra.research.analysis;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;

final class DataParsers {
    private DataParsers() {
    }

    static String required(Map<String, String> row, String field, String source) {
        String value = row.get(field);
        if (value == null || value.isBlank()) {
            throw new DataValidationException("Missing required value " + source + "." + field);
        }
        return value;
    }

    static String nullable(Map<String, String> row, String field) {
        return blankToNull(row.get(field));
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    static int requiredInt(String value, String source) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new DataValidationException("Invalid integer for " + source + ": " + value, e);
        }
    }

    static Integer nullableInt(String value, String source) {
        String safe = blankToNull(value);
        return safe == null ? null : requiredInt(safe, source);
    }

    static long requiredLong(String value, String source) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new DataValidationException("Invalid long integer for " + source + ": " + value, e);
        }
    }

    static Long nullableLong(String value, String source) {
        String safe = blankToNull(value);
        return safe == null ? null : requiredLong(safe, source);
    }

    static double requiredDouble(String value, String source) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new DataValidationException("Invalid decimal number for " + source + ": " + value, e);
        }
    }

    static Double nullableDouble(String value, String source) {
        String safe = blankToNull(value);
        return safe == null ? null : requiredDouble(safe, source);
    }

    static boolean requiredBoolean(String value, String source) {
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new DataValidationException("Invalid boolean for " + source + ": " + value);
    }

    static Instant requiredInstant(String value, String source) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException e) {
            throw new DataValidationException("Invalid timestamp for " + source + ": " + value, e);
        }
    }

    static JsonNode require(JsonNode node, String field, String source) {
        JsonNode value = node.get(field);
        if (value == null || value.isMissingNode()) {
            throw new DataValidationException("Missing required JSON field " + source + "." + field);
        }
        return value;
    }

    static String requiredText(JsonNode node, String field, String source) {
        JsonNode value = require(node, field, source);
        if (value.isNull() || value.asText().isBlank()) {
            throw new DataValidationException("Missing required JSON value " + source + "." + field);
        }
        return value.asText();
    }

    static String nullableText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return blankToNull(value.asText());
    }

    static Integer nullableInt(JsonNode node, String field, String source) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.canConvertToInt()) {
            throw new DataValidationException("Invalid integer for " + source + "." + field + ": " + value);
        }
        return value.asInt();
    }

    static int requiredInt(JsonNode node, String field, String source) {
        JsonNode value = require(node, field, source);
        if (!value.canConvertToInt()) {
            throw new DataValidationException("Invalid integer for " + source + "." + field + ": " + value);
        }
        return value.asInt();
    }

    static long requiredLong(JsonNode node, String field, String source) {
        JsonNode value = require(node, field, source);
        if (!value.canConvertToLong()) {
            throw new DataValidationException("Invalid long integer for " + source + "." + field + ": " + value);
        }
        return value.asLong();
    }

    static double requiredDouble(JsonNode node, String field, String source) {
        JsonNode value = require(node, field, source);
        if (!value.isNumber()) {
            throw new DataValidationException("Invalid decimal number for " + source + "." + field + ": " + value);
        }
        return value.asDouble();
    }

    static boolean requiredBoolean(JsonNode node, String field, String source) {
        JsonNode value = require(node, field, source);
        if (!value.isBoolean()) {
            throw new DataValidationException("Invalid boolean for " + source + "." + field + ": " + value);
        }
        return value.asBoolean();
    }

    static Instant requiredInstant(JsonNode node, String field, String source) {
        return requiredInstant(requiredText(node, field, source), source + "." + field);
    }
}
