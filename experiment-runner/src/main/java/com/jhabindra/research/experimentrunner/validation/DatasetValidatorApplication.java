package com.jhabindra.research.experimentrunner.validation;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class DatasetValidatorApplication {

    private DatasetValidatorApplication() {
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> options = parse(args);
        Path datasetPath = requiredPath(options, "dataset");
        Path configPath = requiredPath(options, "config");
        Path outputPath = requiredPath(options, "output-dir");

        PilotDatasetValidator.ValidationSummary summary =
                new PilotDatasetValidator().validate(datasetPath, configPath, outputPath);

        System.out.println("Dataset validation complete");
        System.out.println("runId=" + summary.runId());
        System.out.println("checksumResult=" + summary.checksumResult());
        System.out.println("requestCount=" + summary.requestCount());
        System.out.println("scenarioCount=" + summary.scenarioCount());
        System.out.println("textualNanCount=" + summary.textualNanCount());
        System.out.println("criticalIssues=" + summary.criticalIssueCount());
        System.out.println("warnings=" + summary.warningCount());
        System.out.println("recommendation=" + summary.recommendation());

        if (summary.rawChecksumFailure()) {
            System.exit(2);
        }
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + arg);
            }
            String key;
            String value;
            int equals = arg.indexOf('=');
            if (equals > 2) {
                key = arg.substring(2, equals);
                value = arg.substring(equals + 1);
            } else {
                key = arg.substring(2);
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for --" + key);
                }
                value = args[++i];
            }
            options.put(key, value);
        }
        return options;
    }

    private static Path requiredPath(Map<String, String> options, String key) {
        String value = options.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required option --" + key);
        }
        return Path.of(value);
    }
}
