package com.jhabindra.research.fraudservice;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests exercising the Fraud Service over a real HTTP port (no
 * mocked servlet layer), on the default profile -- so /admin/kill must be
 * absent. Process-level unavailability (killing the JVM) is NOT tested here;
 * that is a script-level concern exercised outside a single-JVM test, per
 * the reliability testbed's fault-injection design.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class FraudServiceIntegrationTest {

    @LocalServerPort
    private int port;

    private final TestRestTemplate rest = new TestRestTemplate();

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    @Test
    void normalModeReturnsApproveWithFaultInjectedFalse() {
        setMode("normal");
        JsonNode response = check("req-int-1", "run-int-1");

        assertThat(response.path("fraudDecision").asText()).isEqualTo("APPROVE");
        assertThat(response.path("faultInjected").asBoolean()).isFalse();
        assertThat(response.path("faultMode").asText()).isEqualTo("NORMAL");
    }

    @Test
    void modeChangeThroughAdminEndpointTakesEffect() {
        setMode("slow");
        assertThat(getMode()).isEqualTo("SLOW");
        setMode("normal");
        assertThat(getMode()).isEqualTo("NORMAL");
    }

    @Test
    void httpErrorModeReturnsConfiguredStatus() {
        setMode("http_error");
        ResponseEntity<JsonNode> response = rest.postForEntity(
                url("/fraud/check"), requestEntity("req-int-2", "run-int-2"), JsonNode.class);

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        setMode("normal");
    }

    @Test
    void actuatorHealthRemainsUpDuringSlowMode() {
        setMode("slow");
        ResponseEntity<JsonNode> health = rest.getForEntity(url("/actuator/health"), JsonNode.class);

        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(health.getBody().path("status").asText()).isEqualTo("UP");
        setMode("normal");
    }

    @Test
    void micrometerCountersIncrementAfterRequest() {
        setMode("normal");
        ResponseEntity<JsonNode> before = rest.getForEntity(
                url("/actuator/metrics/fraud.requests.total"), JsonNode.class);

        check("req-int-3", "run-int-3");

        ResponseEntity<JsonNode> after = rest.getForEntity(
                url("/actuator/metrics/fraud.requests.total"), JsonNode.class);

        double beforeTotal = sumMeasurements(before.getBody());
        double afterTotal = sumMeasurements(after.getBody());
        assertThat(afterTotal).isGreaterThan(beforeTotal);
    }

    @Test
    void adminKillEndpointIsAbsentOnDefaultProfile() {
        ResponseEntity<String> response = rest.postForEntity(url("/admin/kill"), null, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void invalidConfigUpdateReturnsBadRequest() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String badPayload = "{\"intermittentFailurePercent\": 150}";
        ResponseEntity<JsonNode> response = rest.exchange(
                url("/admin/config"), HttpMethod.POST, new HttpEntity<>(badPayload, headers), JsonNode.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private double sumMeasurements(JsonNode metricsResponse) {
        double sum = 0.0;
        for (JsonNode measurement : metricsResponse.path("measurements")) {
            sum += measurement.path("value").asDouble();
        }
        return sum;
    }

    private String getMode() {
        ResponseEntity<JsonNode> response = rest.getForEntity(url("/admin/mode"), JsonNode.class);
        return response.getBody().path("currentMode").asText();
    }

    private void setMode(String mode) {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                url("/admin/mode?mode=" + mode), null, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private JsonNode check(String requestId, String runId) {
        ResponseEntity<JsonNode> response = rest.postForEntity(
                url("/fraud/check"), requestEntity(requestId, runId), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return response.getBody();
    }

    private HttpEntity<String> requestEntity(String requestId, String runId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"paymentId":"p-1","accountId":"a-1","amount":25.00,"currency":"USD","merchantId":"m-1",
                 "requestId":"%s","runId":"%s"}
                """.formatted(requestId, runId);
        return new HttpEntity<>(body, headers);
    }
}
