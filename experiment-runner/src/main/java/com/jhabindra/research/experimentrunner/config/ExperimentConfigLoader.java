package com.jhabindra.research.experimentrunner.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ExperimentConfigLoader {

    private static final String DEFAULT_RESOURCE = "/experiment-runner.yml";

    private ExperimentConfigLoader() {
    }

    public static ExperimentConfig load(Path configPath) {
        ObjectMapper mapper = yamlMapper();
        try {
            ExperimentConfig config;
            if (configPath == null) {
                try (InputStream input = ExperimentConfigLoader.class.getResourceAsStream(DEFAULT_RESOURCE)) {
                    if (input == null) {
                        throw new IllegalStateException("Default configuration resource not found: " + DEFAULT_RESOURCE);
                    }
                    config = mapper.readValue(input, ExperimentConfig.class);
                }
            } else {
                try (InputStream input = Files.newInputStream(configPath)) {
                    config = mapper.readValue(input, ExperimentConfig.class);
                }
            }
            config.applyDefaults();
            return config;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Unable to read experiment configuration", ex);
        }
    }

    public static ObjectMapper yamlMapper() {
        return new ObjectMapper(new YAMLFactory())
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .setPropertyNamingStrategy(PropertyNamingStrategies.LOWER_CAMEL_CASE);
    }
}
