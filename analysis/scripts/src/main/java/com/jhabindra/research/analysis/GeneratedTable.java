package com.jhabindra.research.analysis;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

record GeneratedTable(String slug, List<String> headers, List<List<String>> rows) {
    void writeCsv(Path path) {
        StringBuilder builder = new StringBuilder();
        builder.append(headers.stream().map(CsvTable::escape).collect(Collectors.joining(","))).append('\n');
        for (List<String> row : rows) {
            builder.append(row.stream().map(CsvTable::escape).collect(Collectors.joining(","))).append('\n');
        }
        write(path, builder.toString());
    }

    void writeMarkdown(Path path) {
        StringBuilder builder = new StringBuilder();
        builder.append("| ").append(headers.stream().map(GeneratedTable::escapeMarkdown)
                .collect(Collectors.joining(" | "))).append(" |\n");
        builder.append("| ").append(headers.stream().map(ignored -> "---")
                .collect(Collectors.joining(" | "))).append(" |\n");
        for (List<String> row : rows) {
            builder.append("| ").append(row.stream().map(GeneratedTable::escapeMarkdown)
                    .collect(Collectors.joining(" | "))).append(" |\n");
        }
        write(path, builder.toString());
    }

    private static String escapeMarkdown(String value) {
        return Formatters.text(value).replace("|", "\\|");
    }

    private static void write(Path path, String content) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataValidationException("Unable to write table: " + path, e);
        }
    }
}
