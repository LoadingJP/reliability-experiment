package com.jhabindra.research.experimentrunner.config;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CommandLineParser {

    private CommandLineParser() {
    }

    public static RunnerOptions parse(String[] args) {
        Map<String, String> values = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if (!arg.startsWith("--")) {
                throw new IllegalArgumentException("Unexpected argument: " + arg);
            }
            String key;
            String value;
            int equals = arg.indexOf('=');
            if (equals > 0) {
                key = arg.substring(2, equals);
                value = arg.substring(equals + 1);
            } else {
                key = arg.substring(2);
                if (i + 1 >= args.length) {
                    throw new IllegalArgumentException("Missing value for --" + key);
                }
                value = args[++i];
            }
            values.put(normalize(key), value);
        }
        return new RunnerOptions(
                path(values.get("config")),
                blankToNull(values.get("scenario")),
                blankToNull(values.get("runid")),
                path(values.get("outputdir")));
    }

    private static String normalize(String key) {
        return key.replace("-", "").toLowerCase();
    }

    private static Path path(String value) {
        return value == null || value.isBlank() ? null : Path.of(value);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
