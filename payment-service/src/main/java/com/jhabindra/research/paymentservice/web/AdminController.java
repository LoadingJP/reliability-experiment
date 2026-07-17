package com.jhabindra.research.paymentservice.web;

import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import com.jhabindra.research.paymentservice.resilience.PaymentRuntimeConfig;
import com.jhabindra.research.paymentservice.resilience.ResiliencePlan;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final PaymentRuntimeConfig runtimeConfig;

    public AdminController(PaymentRuntimeConfig runtimeConfig) {
        this.runtimeConfig = runtimeConfig;
    }

    @GetMapping("/resilience-mode")
    public Map<String, Object> getMode() {
        return runtimeSnapshot();
    }

    @PostMapping("/resilience-mode")
    public Map<String, Object> setMode(@RequestParam("mode") String mode) {
        ResilienceMode previous = runtimeConfig.setMode(ResilienceMode.from(mode));
        Map<String, Object> snapshot = runtimeSnapshot();
        snapshot.put("previousMode", previous.name());
        return snapshot;
    }

    @GetMapping("/ablation-cell")
    public Map<String, Object> getAblationCell() {
        return runtimeSnapshot();
    }

    @PostMapping("/ablation-cell")
    public Map<String, Object> setAblationCell(@RequestParam("cell") String cell) {
        AblationCell previous = runtimeConfig.setAblationCell(AblationCell.from(cell));
        Map<String, Object> snapshot = runtimeSnapshot();
        snapshot.put("previousAblationCell", previous.name());
        return snapshot;
    }

    private Map<String, Object> runtimeSnapshot() {
        ResiliencePlan plan = runtimeConfig.currentPlan();
        return new java.util.LinkedHashMap<>(Map.of(
                "currentMode", plan.mode().name(),
                "currentAblationCell", plan.ablationCell().name(),
                "timeoutEnabled", plan.timeoutEnabled(),
                "retryStrategy", plan.retryStrategy().name(),
                "circuitBreakerEnabled", plan.circuitBreakerEnabled(),
                "bulkheadEnabled", plan.bulkheadEnabled(),
                "coordinatedPlaceholder", plan.coordinatedPlaceholder()));
    }
}
