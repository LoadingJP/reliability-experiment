package com.jhabindra.research.fraudservice.web;

import com.jhabindra.research.fraudservice.config.FraudRuntimeConfig;
import com.jhabindra.research.fraudservice.config.FraudRuntimeConfig.Snapshot;
import com.jhabindra.research.fraudservice.model.FraudMode;
import com.jhabindra.research.fraudservice.service.FraudEvaluationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Administrative control surface for the experiment runner and scripts:
 * fault-mode selection and runtime fault-parameter updates. Process
 * termination ({@code /admin/kill}) is intentionally NOT here -- see {@link
 * ExperimentControlController} -- so that this always-available controller
 * cannot terminate the process under any profile.
 */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final FraudEvaluationService evaluationService;
    private final FraudRuntimeConfig runtimeConfig;

    public AdminController(FraudEvaluationService evaluationService, FraudRuntimeConfig runtimeConfig) {
        this.evaluationService = evaluationService;
        this.runtimeConfig = runtimeConfig;
    }

    @PostMapping("/mode")
    public Map<String, String> setMode(@RequestParam("mode") String mode) {
        FraudMode previous = evaluationService.setMode(FraudMode.from(mode));
        return Map.of("previousMode", previous.name(), "currentMode", evaluationService.currentMode().name());
    }

    @GetMapping("/mode")
    public Map<String, String> getMode() {
        return Map.of("currentMode", evaluationService.currentMode().name());
    }

    @PostMapping("/config")
    public Snapshot updateConfig(@RequestBody FraudConfigUpdateRequest update) {
        Snapshot current = runtimeConfig.current();
        Snapshot merged = new Snapshot(
                orDefault(update.normalLatencyMs(), current.normalLatencyMs()),
                orDefault(update.slowLatencyMs(), current.slowLatencyMs()),
                orDefault(update.variableLatencyMinMs(), current.variableLatencyMinMs()),
                orDefault(update.variableLatencyMaxMs(), current.variableLatencyMaxMs()),
                orDefault(update.intermittentFailurePercent(), current.intermittentFailurePercent()),
                orDefault(update.timeoutModeLatencyMs(), current.timeoutModeLatencyMs()),
                orDefault(update.httpErrorStatusCode(), current.httpErrorStatusCode()),
                orDefault(update.businessRuleEnabled(), current.businessRuleEnabled()),
                orDefault(update.businessRuleAmountThreshold(), current.businessRuleAmountThreshold()),
                orDefault(update.randomSeed(), current.randomSeed()),
                orDefault(update.runId(), current.runId()));
        // Validation happens inside runtimeConfig.update(); invalid input throws
        // IllegalArgumentException, mapped to a deterministic 400 by
        // GlobalExceptionHandler.
        runtimeConfig.update(merged);
        return runtimeConfig.current();
    }

    @GetMapping("/config")
    public Snapshot getConfig() {
        return runtimeConfig.current();
    }

    private static <T> T orDefault(T value, T fallback) {
        return value != null ? value : fallback;
    }
}
