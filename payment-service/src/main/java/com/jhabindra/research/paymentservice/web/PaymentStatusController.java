package com.jhabindra.research.paymentservice.web;

import com.jhabindra.research.paymentservice.persistence.IdempotencyRepository;
import com.jhabindra.research.paymentservice.persistence.PaymentRepository;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin")
public class PaymentStatusController {

    private final PaymentRepository paymentRepository;
    private final IdempotencyRepository idempotencyRepository;

    public PaymentStatusController(PaymentRepository paymentRepository, IdempotencyRepository idempotencyRepository) {
        this.paymentRepository = paymentRepository;
        this.idempotencyRepository = idempotencyRepository;
    }

    @GetMapping("/status")
    public Map<String, Object> status(
            @RequestParam(value = "runId", required = false) String runId,
            @RequestParam(value = "idempotencyKey", required = false) String idempotencyKey) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("paymentRows", paymentRepository.count());
        status.put("idempotencyRows", idempotencyRepository.count());
        if (StringUtils.hasText(runId)) {
            status.put("paymentRowsForRunId", paymentRepository.countByRunId(runId.trim()));
        }
        if (StringUtils.hasText(idempotencyKey)) {
            status.put("paymentRowsForIdempotencyKey", paymentRepository.countByIdempotencyKey(idempotencyKey.trim()));
            status.put("idempotencyRowsForKey", idempotencyRepository.countByIdempotencyKey(idempotencyKey.trim()));
        }
        return status;
    }
}
