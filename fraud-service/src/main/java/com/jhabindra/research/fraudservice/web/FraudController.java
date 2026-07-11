package com.jhabindra.research.fraudservice.web;

import com.jhabindra.research.fraudservice.model.FraudCheckRequest;
import com.jhabindra.research.fraudservice.model.FraudCheckResponse;
import com.jhabindra.research.fraudservice.service.FraudEvaluationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/fraud")
public class FraudController {

    private final FraudEvaluationService evaluationService;

    public FraudController(FraudEvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping("/check")
    public ResponseEntity<FraudCheckResponse> check(@RequestBody FraudCheckRequest request) throws InterruptedException {
        FraudCheckResponse response = evaluationService.evaluate(request);
        return ResponseEntity.ok(response);
    }
}
