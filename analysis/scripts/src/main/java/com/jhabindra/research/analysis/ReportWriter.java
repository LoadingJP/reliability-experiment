package com.jhabindra.research.analysis;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ReportWriter {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);

    List<String> writeReports(
            ExperimentDataset data,
            AnalysisConfig config,
            List<GeneratedTable> tables,
            List<String> figures,
            Path reportsDir) {
        try {
            Files.createDirectories(reportsDir);
        } catch (IOException e) {
            throw new DataValidationException("Unable to create reports directory: " + reportsDir, e);
        }

        List<String> names = new ArrayList<>();
        names.add(writeAnalysisSummary(data, tables, figures, reportsDir.resolve("analysis-summary.md")));
        names.add(writeValidationReport(data, config, reportsDir.resolve("validation-report.md")));
        names.add(writeInputManifest(data, config, reportsDir.resolve("input-manifest.json")));
        names.add(writeWarnings(data, reportsDir.resolve("pipeline-warnings.log")));
        return List.copyOf(names);
    }

    private String writeAnalysisSummary(
            ExperimentDataset data,
            List<GeneratedTable> tables,
            List<String> figures,
            Path path) {
        StringBuilder builder = new StringBuilder();
        builder.append("# Analysis Summary\n\n");
        builder.append("| Field | Value |\n");
        builder.append("| --- | --- |\n");
        builder.append("| run_id | ").append(data.metadata().runId()).append(" |\n");
        builder.append("| dataset_directory | ").append(data.datasetPath().getFileName()).append(" |\n");
        builder.append("| source_branch | ").append(data.metadata().branch()).append(" |\n");
        builder.append("| source_commit | ").append(data.metadata().startingCommit()).append(" |\n");
        builder.append("| request_rows | ").append(data.requests().size()).append(" |\n");
        builder.append("| scenario_rows | ").append(data.scenarios().size()).append(" |\n");
        builder.append("| failure_records | ").append(data.failures().size()).append(" |\n");
        builder.append("| metrics_before_records | ").append(data.metricsBeforeCount()).append(" |\n");
        builder.append("| metrics_after_records | ").append(data.metricsAfterCount()).append(" |\n");
        builder.append("| warnings | ").append(data.warnings().size()).append(" |\n\n");

        builder.append("## Generated Tables\n\n");
        for (GeneratedTable table : tables) {
            builder.append("- `tables/").append(table.slug()).append(".csv`\n");
            builder.append("- `tables/").append(table.slug()).append(".md`\n");
        }

        builder.append("\n## Generated Figures\n\n");
        for (String figure : figures) {
            builder.append("- `figures/").append(figure).append("`\n");
        }
        write(path, builder.toString());
        return path.getFileName().toString();
    }

    private String writeValidationReport(ExperimentDataset data, AnalysisConfig config, Path path) {
        StringBuilder builder = new StringBuilder();
        builder.append("# Validation Report\n\n");
        builder.append("| Check | Result |\n");
        builder.append("| --- | --- |\n");
        builder.append("| schema_version | ").append(config.schemaVersion()).append(" |\n");
        builder.append("| required_files | passed |\n");
        builder.append("| csv_schema | passed |\n");
        builder.append("| json_schema | passed |\n");
        builder.append("| request_id_coverage | passed |\n");
        builder.append("| scenario_coverage | passed |\n");
        builder.append("| run_id_consistency | passed |\n");
        builder.append("| request_rows | ").append(data.requests().size()).append(" |\n");
        builder.append("| scenario_rows | ").append(data.scenarios().size()).append(" |\n");
        builder.append("| failure_records | ").append(data.failures().size()).append(" |\n\n");

        builder.append("## Warnings\n\n");
        if (data.warnings().isEmpty()) {
            builder.append("No warnings.\n");
        } else {
            for (String warning : data.warnings()) {
                builder.append("- ").append(warning).append('\n');
            }
        }
        write(path, builder.toString());
        return path.getFileName().toString();
    }

    private String writeInputManifest(ExperimentDataset data, AnalysisConfig config, Path path) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schemaVersion", config.schemaVersion());
        root.put("runId", data.metadata().runId());
        root.put("datasetDirectory", data.datasetPath().getFileName().toString());
        List<Map<String, Object>> files = new ArrayList<>();
        data.inputFiles().values().forEach(file -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fileName", file.fileName());
            item.put("sizeBytes", file.sizeBytes());
            item.put("sha256", file.sha256());
            files.add(item);
        });
        root.put("files", files);
        try {
            Files.writeString(path, MAPPER.writeValueAsString(root) + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataValidationException("Unable to write input manifest: " + path, e);
        }
        return path.getFileName().toString();
    }

    private String writeWarnings(ExperimentDataset data, Path path) {
        StringBuilder builder = new StringBuilder();
        if (data.warnings().isEmpty()) {
            builder.append("No warnings.\n");
        } else {
            for (String warning : data.warnings()) {
                builder.append(warning).append('\n');
            }
        }
        write(path, builder.toString());
        return path.getFileName().toString();
    }

    private static void write(Path path, String content) {
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DataValidationException("Unable to write report: " + path, e);
        }
    }
}
