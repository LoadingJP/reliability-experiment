package com.jhabindra.research.experimentrunner.config;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ExperimentConfig {

    private ServiceEndpoints services = new ServiceEndpoints();
    private RunnerSettings runner = new RunnerSettings();
    private PayloadSettings payload = new PayloadSettings();
    private List<ScenarioDefinition> scenarios = new ArrayList<>();

    public void applyDefaults() {
        if (services == null) {
            services = new ServiceEndpoints();
        }
        if (runner == null) {
            runner = new RunnerSettings();
        }
        if (payload == null) {
            payload = new PayloadSettings();
        }
        if (scenarios == null) {
            scenarios = new ArrayList<>();
        }
        scenarios.forEach(scenario -> scenario.applyDefaults(runner));
    }

    public void applyOverrides(RunnerOptions options) {
        if (options == null) {
            return;
        }
        if (options.runId() != null) {
            runner.setRunId(options.runId());
        }
        if (options.outputDirectory() != null) {
            runner.setOutputDirectory(options.outputDirectory().toString());
        }
        if (options.selectedScenario() != null) {
            String selected = options.selectedScenario();
            scenarios = scenarios.stream()
                    .filter(scenario -> scenario.getScenarioId().equals(selected))
                    .toList();
            if (scenarios.isEmpty()) {
                throw new IllegalArgumentException("Selected scenario not found: " + selected);
            }
        }
    }

    public ServiceEndpoints getServices() {
        return services;
    }

    public void setServices(ServiceEndpoints services) {
        this.services = services;
    }

    public RunnerSettings getRunner() {
        return runner;
    }

    public void setRunner(RunnerSettings runner) {
        this.runner = runner;
    }

    public PayloadSettings getPayload() {
        return payload;
    }

    public void setPayload(PayloadSettings payload) {
        this.payload = payload;
    }

    public List<ScenarioDefinition> getScenarios() {
        return scenarios;
    }

    public void setScenarios(List<ScenarioDefinition> scenarios) {
        this.scenarios = scenarios;
    }

    public Path outputRoot() {
        return Path.of(runner.getOutputDirectory());
    }
}
