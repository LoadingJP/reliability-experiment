package com.jhabindra.research.analysis;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

record CsvTable(List<String> header, List<Map<String, String>> rows) {
    static CsvTable read(Path path) {
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return parse(reader, path.toString());
        } catch (IOException e) {
            throw new DataValidationException("Unable to read CSV file: " + path, e);
        }
    }

    static CsvTable parse(String csv, String source) {
        return parse(new StringReader(csv), source);
    }

    static CsvTable parse(Reader input, String source) {
        List<List<String>> records = parseRecords(input, source);
        if (records.isEmpty()) {
            throw new DataValidationException("CSV file is empty: " + source);
        }
        List<String> header = List.copyOf(records.get(0));
        validateHeader(header, source);

        List<Map<String, String>> rows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> record = records.get(i);
            if (record.size() != header.size()) {
                throw new DataValidationException(
                        "Malformed CSV row " + (i + 1) + " in " + source
                                + ": expected " + header.size() + " fields but found " + record.size());
            }
            Map<String, String> row = new LinkedHashMap<>();
            for (int j = 0; j < header.size(); j++) {
                row.put(header.get(j), record.get(j));
            }
            rows.add(row);
        }
        return new CsvTable(header, List.copyOf(rows));
    }

    void requireColumns(List<String> requiredColumns, String source) {
        Set<String> present = new LinkedHashSet<>(header);
        List<String> missing = requiredColumns.stream()
                .filter(column -> !present.contains(column))
                .toList();
        if (!missing.isEmpty()) {
            throw new DataValidationException("Missing required CSV columns in " + source + ": " + missing);
        }
    }

    private static void validateHeader(List<String> header, String source) {
        Set<String> seen = new LinkedHashSet<>();
        for (String column : header) {
            if (column == null || column.isBlank()) {
                throw new DataValidationException("Blank CSV header column in " + source);
            }
            if (!seen.add(column)) {
                throw new DataValidationException("Duplicate CSV header column in " + source + ": " + column);
            }
        }
    }

    private static List<List<String>> parseRecords(Reader input, String source) {
        try {
            PushbackReader reader = new PushbackReader(input, 1);
            List<List<String>> records = new ArrayList<>();
            List<String> record = new ArrayList<>();
            StringBuilder field = new StringBuilder();
            boolean inQuotes = false;
            boolean atStartOfField = true;
            boolean afterClosingQuote = false;
            boolean sawAnyCharacter = false;
            int line = 1;

            int raw;
            while ((raw = reader.read()) != -1) {
                char ch = (char) raw;
                sawAnyCharacter = true;

                if (inQuotes) {
                    if (ch == '"') {
                        int next = reader.read();
                        if (next == '"') {
                            field.append('"');
                        } else {
                            inQuotes = false;
                            afterClosingQuote = true;
                            if (next != -1) {
                                reader.unread(next);
                            }
                        }
                    } else {
                        if (ch == '\n') {
                            line++;
                        }
                        field.append(ch);
                    }
                    continue;
                }

                if (afterClosingQuote && ch != ',' && ch != '\n' && ch != '\r') {
                    throw new DataValidationException(
                            "Unexpected character after closing quote in " + source + " near line " + line);
                }

                if (ch == '"') {
                    if (!atStartOfField) {
                        throw new DataValidationException("Unexpected quote in " + source + " near line " + line);
                    }
                    inQuotes = true;
                    atStartOfField = false;
                    continue;
                }

                if (ch == ',') {
                    record.add(field.toString());
                    field.setLength(0);
                    atStartOfField = true;
                    afterClosingQuote = false;
                    continue;
                }

                if (ch == '\n' || ch == '\r') {
                    if (ch == '\r') {
                        int next = reader.read();
                        if (next != '\n' && next != -1) {
                            reader.unread(next);
                        }
                    }
                    record.add(field.toString());
                    records.add(List.copyOf(record));
                    record.clear();
                    field.setLength(0);
                    atStartOfField = true;
                    afterClosingQuote = false;
                    line++;
                    continue;
                }

                field.append(ch);
                atStartOfField = false;
            }

            if (inQuotes) {
                throw new DataValidationException("Unclosed quoted field in " + source);
            }
            if (!sawAnyCharacter) {
                return records;
            }
            if (field.length() > 0 || !record.isEmpty() || !atStartOfField) {
                record.add(field.toString());
                records.add(List.copyOf(record));
            }
            return records;
        } catch (IOException e) {
            throw new DataValidationException("Unable to parse CSV file: " + source, e);
        }
    }

    static String escape(String value) {
        String safe = value == null ? "" : value;
        boolean quote = safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r");
        if (!quote) {
            return safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
