package com.jhabindra.research.analysis;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

record AnalysisResult(
        ExperimentDataset dataset,
        List<String> tableFiles,
        List<String> figureFiles,
        List<String> reportFiles,
        List<String> statisticalFiles) {
}

final class AnalysisPipeline {
    private static final Set<String> GENERATED_REPORTS = Set.of(
            "analysis-summary.md",
            "validation-report.md",
            "input-manifest.json",
            "pipeline-warnings.log");

    private final AnalysisConfig config;

    AnalysisPipeline(AnalysisConfig config) {
        this.config = config;
    }

    AnalysisResult run(Path datasetPath, Path outputRoot) {
        return run(datasetPath, outputRoot, null);
    }

    AnalysisResult run(Path datasetPath, Path outputRoot, Path statisticalOutputRoot) {
        Path output = outputRoot.toAbsolutePath().normalize();
        ExperimentDataset data = new DatasetReader(config).read(datasetPath);
        prepareOutput(output);

        List<GeneratedTable> tables = new TableBuilder().buildTables(data);
        Path tablesDir = output.resolve("tables");
        for (GeneratedTable table : tables) {
            table.writeCsv(tablesDir.resolve(table.slug() + ".csv"));
            table.writeMarkdown(tablesDir.resolve(table.slug() + ".md"));
        }
        List<String> tableFiles = tables.stream()
                .flatMap(table -> List.of(table.slug() + ".csv", table.slug() + ".md").stream())
                .toList();

        List<String> figures = new FigureWriter().writeFigures(data, config, output.resolve("figures"));
        List<String> reports = new ReportWriter().writeReports(data, config, tables, figures, output.resolve("reports"));
        List<String> statisticalFiles = statisticalOutputRoot == null
                ? List.of()
                : new StatisticalPackageWriter().write(data, output, statisticalOutputRoot, tables, figures);
        return new AnalysisResult(data, tableFiles, figures, reports, statisticalFiles);
    }

    private void prepareOutput(Path outputRoot) {
        try {
            Files.createDirectories(outputRoot.resolve("tables"));
            Files.createDirectories(outputRoot.resolve("figures"));
            Files.createDirectories(outputRoot.resolve("reports"));
            cleanByExtension(outputRoot.resolve("tables"), Set.of(".csv", ".md"));
            cleanByExtension(outputRoot.resolve("figures"), Set.of(".svg"));
            cleanGeneratedReports(outputRoot.resolve("reports"));
        } catch (IOException e) {
            throw new DataValidationException("Unable to prepare output directory: " + outputRoot, e);
        }
    }

    private void cleanByExtension(Path directory, Set<String> extensions) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
            for (Path path : stream) {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                String fileName = path.getFileName().toString();
                for (String extension : extensions) {
                    if (fileName.endsWith(extension)) {
                        Files.delete(path);
                        break;
                    }
                }
            }
        }
    }

    private void cleanGeneratedReports(Path directory) throws IOException {
        for (String fileName : GENERATED_REPORTS) {
            Files.deleteIfExists(directory.resolve(fileName));
        }
    }
}
