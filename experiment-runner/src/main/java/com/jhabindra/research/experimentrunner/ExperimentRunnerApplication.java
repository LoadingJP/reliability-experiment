package com.jhabindra.research.experimentrunner;

import com.jhabindra.research.experimentrunner.config.CommandLineParser;
import com.jhabindra.research.experimentrunner.config.ExperimentConfig;
import com.jhabindra.research.experimentrunner.config.ExperimentConfigLoader;
import com.jhabindra.research.experimentrunner.config.RunnerOptions;
import com.jhabindra.research.experimentrunner.core.ExperimentRunner;

public class ExperimentRunnerApplication {

    public static void main(String[] args) {
        int exitCode = run(args);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    static int run(String[] args) {
        try {
            RunnerOptions options = CommandLineParser.parse(args);
            ExperimentConfig config = ExperimentConfigLoader.load(options.configPath());
            config.applyOverrides(options);
            new ExperimentRunner(config).run();
            return 0;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            System.err.println("Experiment runner interrupted: " + ex.getMessage());
            return 130;
        } catch (RuntimeException ex) {
            System.err.println("Experiment runner failed: " + ex.getMessage());
            return 1;
        }
    }
}
