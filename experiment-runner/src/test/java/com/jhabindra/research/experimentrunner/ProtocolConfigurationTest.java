package com.jhabindra.research.experimentrunner;

import com.fasterxml.jackson.databind.JsonNode;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ExperimentConfigLoader;
import com.jhabindra.research.experimentrunner.config.IdempotencyKeyStrategy;
import com.jhabindra.research.experimentrunner.config.ScenarioDefinition;
import com.jhabindra.research.experimentrunner.config.ScenarioFamily;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtocolConfigurationTest {

    private static final List<String> CONFIG_FILES = List.of(
            "smoke-v1.yml",
            "pilot-v1.yml",
            "full-matrix-v1.yml");

    private static final Set<String> FRAUD_MODES = Set.of(
            "NORMAL",
            "SLOW",
            "VARIABLE_LATENCY",
            "INTERMITTENT_FAILURE",
            "HTTP_ERROR",
            "TIMEOUT");

    private static final Set<String> RESILIENCE_MODES = Set.of(
            "BASELINE",
            "NAIVE_RETRY",
            "CONTROLLED",
            "COORDINATED");

    private static final Set<String> IDEMPOTENCY_MODES = Set.of(
            "NONE",
            "NON_ATOMIC",
            "ATOMIC");

    private static final Set<String> CONSUMER_MODES = Set.of(
            "NON_IDEMPOTENT",
            "IDEMPOTENT");

    private static final Set<String> CONSUMER_FAULT_MODES = Set.of(
            "NORMAL",
            "PROCESSING_DELAY",
            "INTERMITTENT_FAILURE",
            "FAIL_BEFORE_PROCESSING",
            "FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT");

    @Test
    void protocolConfigurationsParse() {
        for (String file : CONFIG_FILES) {
            ExperimentConfig config = load(file);

            assertFalse(config.getScenarios().isEmpty(), file + " should define scenarios");
        }
    }

    @Test
    void scenarioIdsAreUniqueWithinEachConfiguration() {
        for (String file : CONFIG_FILES) {
            Set<String> scenarioIds = new HashSet<>();

            for (ScenarioDefinition scenario : load(file).getScenarios()) {
                assertTrue(scenarioIds.add(scenario.getScenarioId()),
                        file + " repeats scenario ID " + scenario.getScenarioId());
            }
        }
    }

    @Test
    void referencedModesAreImplementedValues() {
        for (String file : CONFIG_FILES) {
            for (ScenarioDefinition scenario : load(file).getScenarios()) {
                assertContains(FRAUD_MODES, scenario.getFraudMode(), file, scenario);
                assertContains(RESILIENCE_MODES, scenario.getResilienceMode(), file, scenario);
                assertContains(IDEMPOTENCY_MODES, scenario.getIdempotencyMode(), file, scenario);
                assertContains(CONSUMER_MODES, scenario.getConsumerMode(), file, scenario);
                assertContains(CONSUMER_FAULT_MODES, scenario.getConsumerFaultMode(), file, scenario);
                assertTrue(EnumSet.allOf(ScenarioFamily.class).contains(scenario.getFamily()),
                        file + " has unsupported family for " + scenario.getScenarioId());
                assertTrue(EnumSet.allOf(IdempotencyKeyStrategy.class).contains(scenario.getIdempotencyKeyStrategy()),
                        file + " has unsupported idempotency key strategy for " + scenario.getScenarioId());
            }
        }
    }

    @Test
    void requestCountsAndConcurrencyArePositive() {
        for (String file : CONFIG_FILES) {
            ExperimentConfig config = load(file);

            assertTrue(config.getRunner().getRequestCount() > 0, file + " runner request count must be positive");
            assertTrue(config.getRunner().getConcurrency() > 0, file + " runner concurrency must be positive");
            assertTrue(config.getRunner().getIterations() > 0, file + " runner iterations must be positive");
            for (ScenarioDefinition scenario : config.getScenarios()) {
                assertTrue(scenario.getRequestCount() > 0,
                        file + " request count must be positive for " + scenario.getScenarioId());
                assertTrue(scenario.getConcurrency() > 0,
                        file + " concurrency must be positive for " + scenario.getScenarioId());
                assertTrue(scenario.getIterations() > 0,
                        file + " iterations must be positive for " + scenario.getScenarioId());
            }
        }
    }

    @Test
    void kafkaScenariosAreDockerDependent() {
        for (String file : CONFIG_FILES) {
            for (ScenarioDefinition scenario : load(file).getScenarios()) {
                if (scenario.getFamily() == ScenarioFamily.KAFKA_REDELIVERY
                        || scenario.getScenarioId().startsWith("kafka-")) {
                    assertTrue(scenario.isDockerOnly(),
                            file + " Kafka scenario must be Docker-dependent: " + scenario.getScenarioId());
                    assertTrue(scenario.isRequiresEventConsumer(),
                            file + " Kafka scenario must require Event Consumer: " + scenario.getScenarioId());
                }
            }
        }
    }

    @Test
    void outputDirectoriesRemainOverrideFriendly() {
        for (String file : CONFIG_FILES) {
            String outputDirectory = load(file).getRunner().getOutputDirectory();

            assertNotNull(outputDirectory, file + " output directory must be configured");
            assertFalse(outputDirectory.isBlank(), file + " output directory must not be blank");
            assertFalse(Path.of(outputDirectory).isAbsolute(),
                    file + " output directory should be relative so CLI overrides remain portable");
            assertFalse(outputDirectory.contains(":"),
                    file + " output directory must not contain a machine-specific drive prefix");
        }
    }

    @Test
    void everyScenarioDeclaresFamilyAndComparisonGroupInYaml() throws IOException {
        for (String file : CONFIG_FILES) {
            JsonNode root = readYaml(file);
            for (JsonNode scenario : root.path("scenarios")) {
                String scenarioId = scenario.path("scenarioId").asText("<missing>");

                assertTrue(hasText(scenario.path("family")),
                        file + " missing explicit family for " + scenarioId);
                assertTrue(hasText(scenario.path("comparisonGroup")),
                        file + " missing comparison group for " + scenarioId);
            }
        }
    }

    @Test
    void scenariosDoNotContainPlaceholderOutcomes() throws IOException {
        Set<String> forbiddenFields = Set.of(
                "expectedOutcome",
                "observedOutcome",
                "expectedResult",
                "actualResult",
                "measuredOutcome",
                "result");
        Set<String> forbiddenText = Set.of(
                "todo",
                "tbd",
                "placeholder",
                "winner",
                "loser",
                "better",
                "worse");

        for (String file : CONFIG_FILES) {
            JsonNode root = readYaml(file);
            for (JsonNode scenario : root.path("scenarios")) {
                String scenarioId = scenario.path("scenarioId").asText("<missing>");
                for (String field : forbiddenFields) {
                    assertFalse(scenario.has(field), file + " has placeholder outcome field " + field
                            + " for " + scenarioId);
                }
                assertNoForbiddenText(file, scenarioId, forbiddenText, scenario.path("scenarioId").asText());
                assertNoForbiddenText(file, scenarioId, forbiddenText, scenario.path("comparisonGroup").asText());
            }
        }
    }

    private static ExperimentConfig load(String file) {
        return ExperimentConfigLoader.load(configPath(file));
    }

    private static JsonNode readYaml(String file) throws IOException {
        return ExperimentConfigLoader.yamlMapper().readTree(Files.newInputStream(configPath(file)));
    }

    private static Path configPath(String file) {
        Path moduleRelative = Path.of("config", file);
        if (Files.exists(moduleRelative)) {
            return moduleRelative;
        }
        return Path.of("experiment-runner", "config", file);
    }

    private static void assertContains(
            Set<String> allowedValues,
            String actual,
            String file,
            ScenarioDefinition scenario) {
        assertTrue(allowedValues.contains(actual),
                file + " references unsupported mode " + actual + " for " + scenario.getScenarioId());
    }

    private static boolean hasText(JsonNode node) {
        return node != null && node.isTextual() && !node.asText().isBlank();
    }

    private static void assertNoForbiddenText(
            String file,
            String scenarioId,
            Set<String> forbiddenText,
            String value) {
        String normalized = value == null ? "" : value.toLowerCase();
        for (String forbidden : forbiddenText) {
            assertFalse(normalized.contains(forbidden),
                    file + " contains placeholder text " + forbidden + " for " + scenarioId);
        }
    }
}
