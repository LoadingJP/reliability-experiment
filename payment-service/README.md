# Payment Service

Independent Spring Boot 3.3 / Java 21 process for the reliability experiment
testbed. It accepts payment requests on port 8080 and calls the Fraud Service
over a real HTTP boundary at `http://localhost:8081/fraud/check`.

This is an experimental testbed. It does not use confidential banking data.

## Prerequisites

- Java 21. Verified locally with `openjdk version "21.0.1"`.
- Apache Maven. Verified locally with `Apache Maven 3.9.16`.
- Fraud Service available on port 8081 for runtime smoke tests.
- PowerShell for the examples below.

The repository currently has no Maven wrapper, so use the installed `mvn`
command from the repository root.

## Build

```powershell
mvn -pl payment-service -am clean verify
mvn clean verify
```

## Run

Start Fraud Service:

```powershell
mvn -pl fraud-service spring-boot:run
```

Start Payment Service in another terminal:

```powershell
mvn -pl payment-service spring-boot:run
```

Payment Service listens on `8080`; Fraud Service listens on `8081`.

## Endpoint Example

```powershell
$payment = @{
  requestId = "request-001"
  runId = "run-001"
  accountId = "account-123"
  merchantId = "merchant-456"
  amount = 100.00
  currency = "usd"
} | ConvertTo-Json

Invoke-RestMethod -Method Post "http://localhost:8080/payments" `
  -ContentType "application/json" -Body $payment
```

The response includes `paymentId`, `requestId`, `runId`, `paymentStatus`,
`fraudDecision`, `resilienceMode`, `ablationCell`, `finalOutcome`,
`totalLatencyMs`, `fraudServiceCallCount`, `retryCount`, and `errorCategory`.

## Admin Controls

```powershell
Invoke-RestMethod "http://localhost:8080/admin/resilience-mode"
Invoke-RestMethod -Method Post "http://localhost:8080/admin/resilience-mode?mode=CONTROLLED"
Invoke-RestMethod "http://localhost:8080/admin/ablation-cell"
Invoke-RestMethod -Method Post "http://localhost:8080/admin/ablation-cell?cell=FULL_RESILIENCE_STACK"
```

Mode and ablation changes are validated and reset circuit-breaker state.

## Resilience Modes

| Mode | Mechanisms |
|---|---|
| `BASELINE` | No retry, no circuit breaker, no bulkhead, relaxed response timeout. |
| `NAIVE_RETRY` | Fixed-delay retry only. |
| `CONTROLLED` | Response timeout, bounded retry with exponential backoff and jitter, circuit breaker, and semaphore bulkhead. |
| `COORDINATED` | Currently behaves like `CONTROLLED`; it is a placeholder for later idempotency integration and does not provide idempotency yet. |

## Ablation Cells

| Cell | Enabled mechanism |
|---|---|
| `NONE` | Use the selected resilience mode. |
| `TIMEOUT_ONLY` | Response timeout only. |
| `FIXED_RETRY_ONLY` | Fixed-delay retry only. |
| `BACKOFF_ONLY` | Exponential backoff retry only. |
| `BACKOFF_JITTER_ONLY` | Exponential backoff retry with jitter only. |
| `CIRCUIT_BREAKER_ONLY` | Circuit breaker only. |
| `BULKHEAD_ONLY` | Bulkhead only. |
| `TIMEOUT_BACKOFF_JITTER` | Timeout plus backoff-with-jitter retry. |
| `TIMEOUT_CIRCUIT_BREAKER` | Timeout plus circuit breaker. |
| `TIMEOUT_BULKHEAD` | Timeout plus bulkhead. |
| `CIRCUIT_BREAKER_BULKHEAD` | Circuit breaker plus bulkhead. |
| `TIMEOUT_BACKOFF_JITTER_CIRCUIT_BREAKER` | Timeout, backoff-with-jitter retry, and circuit breaker. |
| `FULL_RESILIENCE_STACK` | Timeout, backoff-with-jitter retry, circuit breaker, and bulkhead. |

## Configuration

Key settings live under `payment.*` in `application.yml`.

HTTP client pool:

- `payment.client.max-total-connections`
- `payment.client.max-connections-per-route`
- `payment.client.connection-request-timeout`
- `payment.client.connect-timeout`
- `payment.client.response-timeout`
- `payment.client.relaxed-response-timeout`

Retry:

- `payment.retry.max-attempts`
- `payment.retry.fixed-delay`
- `payment.retry.initial-delay`
- `payment.retry.multiplier`
- `payment.retry.jitter-factor`
- `payment.retry.retryable-http-statuses`

Circuit breaker:

- `payment.circuit-breaker.sliding-window-type`
- `payment.circuit-breaker.sliding-window-size`
- `payment.circuit-breaker.minimum-number-of-calls`
- `payment.circuit-breaker.failure-rate-threshold`
- `payment.circuit-breaker.slow-call-rate-threshold`
- `payment.circuit-breaker.slow-call-duration-threshold`
- `payment.circuit-breaker.wait-duration-in-open-state`
- `payment.circuit-breaker.permitted-number-of-calls-in-half-open-state`

Bulkhead:

- `payment.bulkhead.max-concurrent-calls`
- `payment.bulkhead.max-wait-duration`

The bulkhead is a semaphore bulkhead for blocking HTTP calls. It has no queue,
so `payment.bulkhead.queue.depth` is always `0`.

## Metrics

Stable Micrometer metric names include:

- `payment.requests.total`
- `payment.requests.success.total`
- `payment.requests.fraud_rejected.total`
- `payment.downstream.http_5xx.total`
- `payment.downstream.connection_refused.total`
- `payment.downstream.connection_acquisition_timeout.total`
- `payment.downstream.timeouts.total`
- `payment.resilience.circuit_open.rejections.total`
- `payment.resilience.bulkhead.rejections.total`
- `payment.latency`
- `payment.fraud.client.latency`
- `payment.fraud.calls.per_payment`
- `payment.retries.per_payment`
- `payment.retry.amplification.factor`
- `payment.requests.active`
- `payment.httpclient.pool.leased`
- `payment.httpclient.pool.available`
- `payment.httpclient.pool.pending`
- `payment.httpclient.pool.max`
- `payment.circuitbreaker.state`
- `payment.circuitbreaker.failure.rate`
- `payment.circuitbreaker.slow.call.rate`
- `payment.circuitbreaker.successful.calls`
- `payment.circuitbreaker.failed.calls`
- `payment.circuitbreaker.slow.calls`
- `payment.circuitbreaker.rejected.calls`
- `payment.bulkhead.available.capacity`
- `payment.bulkhead.active.calls`
- `payment.bulkhead.queue.depth`

Spring Boot also exposes Tomcat metrics such as `tomcat.threads.busy`,
`tomcat.threads.current`, and `tomcat.threads.config.max`.

## Smoke Test

```powershell
$fraud = "http://localhost:8081"
$paymentBase = "http://localhost:8080"

Invoke-RestMethod "$fraud/actuator/health"
Invoke-RestMethod "$paymentBase/actuator/health"
Invoke-RestMethod -Method Post "$fraud/admin/mode?mode=normal"
Invoke-RestMethod -Method Post "$paymentBase/admin/resilience-mode?mode=BASELINE"

$body = @{
  requestId = "smoke-001"
  runId = "smoke-run"
  accountId = "account-1"
  merchantId = "merchant-1"
  amount = 25.00
  currency = "USD"
} | ConvertTo-Json

Invoke-RestMethod -Method Post "$paymentBase/payments" -ContentType "application/json" -Body $body
Invoke-RestMethod -Method Post "$fraud/admin/mode?mode=http_error"
Invoke-RestMethod -Method Post "$paymentBase/payments" -ContentType "application/json" -Body $body
Invoke-RestMethod -Method Post "$fraud/admin/mode?mode=slow"
Invoke-RestMethod -Method Post "$paymentBase/admin/resilience-mode?mode=CONTROLLED"
Invoke-RestMethod -Method Post "$paymentBase/payments" -ContentType "application/json" -Body $body
```

To verify connection refusal, stop the Fraud Service process and submit another
payment. The response should include `errorCategory=CONNECTION_REFUSED`.

## Known Limitations

- `COORDINATED` does not provide idempotency yet. It preserves the future
  integration point and currently behaves like `CONTROLLED`.
- Kafka, Event Consumer, experiment runner, Python analysis, and paper text
  are intentionally outside this checkpoint.
- The Payment Service returns a deterministic payment response body for
  downstream failures rather than surfacing all failures as non-2xx HTTP
  responses. Experiments should read `finalOutcome` and `errorCategory`.
- Connection-pool metrics are real Apache HttpClient pool values; no pool
  values are estimated.

## Future Integration Contracts

Later idempotency, Kafka, and experiment-runner work should preserve:

- `POST /payments` request fields: `requestId`, `runId`, `accountId`,
  `merchantId`, `amount`, `currency`.
- `PaymentResponse` fields and enum names, especially `finalOutcome`,
  `errorCategory`, `fraudServiceCallCount`, and `retryCount`.
- Fraud boundary payload propagation of `requestId`, `runId`, `paymentId`,
  `accountId`, `merchantId`, `amount`, and normalized `currency`.
- Admin controls for `resilience-mode` and `ablation-cell`.
- Metric names listed above.
