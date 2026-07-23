package com.jhabindra.research.eventconsumer.web;

import com.jhabindra.research.eventconsumer.config.EventConsumerProperties;
import com.jhabindra.research.eventconsumer.model.ConsumerMode;
import com.jhabindra.research.eventconsumer.model.FaultMode;
import com.jhabindra.research.eventconsumer.repository.LedgerRepository;
import com.jhabindra.research.eventconsumer.repository.ProcessedEventRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final EventConsumerProperties properties;
    private final LedgerRepository ledgerRepository;
    private final ProcessedEventRepository processedEventRepository;

    public AdminController(
            EventConsumerProperties properties,
            LedgerRepository ledgerRepository,
            ProcessedEventRepository processedEventRepository) {
        this.properties = properties;
        this.ledgerRepository = ledgerRepository;
        this.processedEventRepository = processedEventRepository;
    }

    @GetMapping("/mode")
    public Map<String, Object> getMode() {
        return snapshot();
    }

    @PostMapping("/mode")
    public ResponseEntity<Map<String, Object>> setMode(@RequestParam("mode") String mode) {
        try {
            ConsumerMode previous = properties.getMode();
            properties.setMode(ConsumerMode.valueOf(mode.trim().toUpperCase()));
            Map<String, Object> response = snapshot();
            response.put("previousMode", previous.name());
            return ResponseEntity.ok(response);
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Unsupported consumer mode: " + mode));
        }
    }

    @GetMapping("/fault-mode")
    public Map<String, Object> getFaultMode() {
        return snapshot();
    }

    @PostMapping("/fault-mode")
    public ResponseEntity<Map<String, Object>> setFaultMode(@RequestParam("mode") String mode) {
        try {
            FaultMode previous = properties.getFaultMode();
            properties.setFaultMode(FaultMode.valueOf(mode.trim().toUpperCase()));
            Map<String, Object> response = snapshot();
            response.put("previousFaultMode", previous.name());
            return ResponseEntity.ok(response);
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Unsupported consumer fault mode: " + mode));
        }
    }

    @GetMapping("/status")
    public Map<String, Object> status(@RequestParam(value = "eventId", required = false) String eventId) {
        Map<String, Object> status = snapshot();
        status.put("ledgerRows", ledgerRepository.count());
        status.put("processedEventRows", processedEventRepository.count());
        if (StringUtils.hasText(eventId)) {
            String normalizedEventId = eventId.trim();
            status.put("ledgerRowsForEventId", ledgerRepository.countByEventId(normalizedEventId));
            status.put("processedRowsForEventId", processedEventRepository.countByEventId(normalizedEventId));
        }
        return status;
    }

    private Map<String, Object> snapshot() {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("currentMode", properties.getMode().name());
        snapshot.put("currentFaultMode", properties.getFaultMode().name());
        snapshot.put("topic", properties.getTopic());
        snapshot.put("processingDelayMs", properties.getProcessingDelayMs());
        snapshot.put("intermittentFailureRate", properties.getIntermittentFailureRate());
        snapshot.put("failAfterLedgerWriteOnce", properties.isFailAfterLedgerWriteOnce());
        snapshot.put("retryBackoffMs", properties.getRetryBackoffMs());
        return snapshot;
    }
}
