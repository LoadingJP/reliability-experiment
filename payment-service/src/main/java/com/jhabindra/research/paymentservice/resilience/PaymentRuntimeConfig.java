package com.jhabindra.research.paymentservice.resilience;

import com.jhabindra.research.paymentservice.config.PaymentServiceProperties;
import com.jhabindra.research.paymentservice.model.AblationCell;
import com.jhabindra.research.paymentservice.model.ResilienceMode;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

@Component
public class PaymentRuntimeConfig {

    private final AtomicReference<ResilienceMode> mode;
    private final AtomicReference<AblationCell> ablationCell;
    private final ResilienceComponents resilienceComponents;

    public PaymentRuntimeConfig(PaymentServiceProperties properties, ResilienceComponents resilienceComponents) {
        this.mode = new AtomicReference<>(properties.getResilienceMode());
        this.ablationCell = new AtomicReference<>(properties.getAblationCell());
        this.resilienceComponents = resilienceComponents;
    }

    public ResilienceMode currentMode() {
        return mode.get();
    }

    public AblationCell currentAblationCell() {
        return ablationCell.get();
    }

    public ResiliencePlan currentPlan() {
        return ResiliencePlan.forSelection(currentMode(), currentAblationCell());
    }

    public ResilienceMode setMode(ResilienceMode newMode) {
        ResilienceMode previous = mode.getAndSet(newMode);
        resilienceComponents.resetState();
        return previous;
    }

    public AblationCell setAblationCell(AblationCell newCell) {
        AblationCell previous = ablationCell.getAndSet(newCell);
        resilienceComponents.resetState();
        return previous;
    }
}
