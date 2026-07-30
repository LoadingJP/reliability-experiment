package com.jhabindra.research.analysis;

import java.nio.file.Path;

public final class AnalysisApplication {
    private AnalysisApplication() {
    }

    public static void main(String[] args) {
        try {
            CliOptions options = CliOptions.parse(args);
            if (options.help()) {
                printUsage();
                return;
            }
            AnalysisConfig config = AnalysisConfig.load(options.config());
            AnalysisResult result = new AnalysisPipeline(config).run(
                    options.dataset(),
                    options.output(),
                    options.statisticalOutput());
            System.out.println("Analysis complete");
            System.out.println("Run ID: " + result.dataset().metadata().runId());
            System.out.println("Tables: " + result.tableFiles().size());
            System.out.println("Figures: " + result.figureFiles().size());
            System.out.println("Reports: " + result.reportFiles().size());
            System.out.println("Statistical package files: " + result.statisticalFiles().size());
            System.out.println("Warnings: " + result.dataset().warnings().size());
        } catch (DataValidationException e) {
            System.err.println("Analysis failed: " + e.getMessage());
            System.exit(1);
        } catch (RuntimeException e) {
            System.err.println("Analysis failed: " + e.getMessage());
            e.printStackTrace(System.err);
            System.exit(1);
        }
    }

    private static void printUsage() {
        System.out.println("""
                Usage:
                  java -jar analysis-pipeline.jar --dataset <path> [--output <path>] [--config <path>]

                Required:
                  --dataset   Raw experiment runner output directory.

                Optional:
                  --output    Analysis output root. Defaults to current directory.
                  --statistical-output
                              Optional statistical-results package root.
                  --config    Analysis config JSON. Defaults to config/analysis-config.json.
                  --help      Print this help message.
                """);
    }

    private record CliOptions(Path dataset, Path output, Path statisticalOutput, Path config, boolean help) {
        static CliOptions parse(String[] args) {
            Path dataset = null;
            Path output = Path.of(".");
            Path statisticalOutput = null;
            Path config = Path.of("config", "analysis-config.json");
            boolean help = false;

            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--help", "-h" -> help = true;
                    case "--dataset" -> dataset = Path.of(nextValue(args, ++i, arg));
                    case "--output" -> output = Path.of(nextValue(args, ++i, arg));
                    case "--statistical-output" -> statisticalOutput = Path.of(nextValue(args, ++i, arg));
                    case "--config" -> config = Path.of(nextValue(args, ++i, arg));
                    default -> throw new DataValidationException("Unknown argument: " + arg);
                }
            }

            if (!help && dataset == null) {
                throw new DataValidationException("--dataset is required");
            }
            return new CliOptions(dataset, output, statisticalOutput, config, help);
        }

        private static String nextValue(String[] args, int index, String option) {
            if (index >= args.length || args[index].startsWith("--")) {
                throw new DataValidationException("Missing value for " + option);
            }
            return args[index];
        }
    }
}
