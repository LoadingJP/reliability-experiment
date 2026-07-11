# Fraud Service

Independent Spring Boot 3.3 / Java 21 process. Simulates a downstream
fraud-scoring dependency with six configurable fault modes. Runs as its own
JVM on its own port (default 8081) so that Payment Service experiments
exercise a real HTTP boundary -- real connection behavior, real timeouts,
real process-level failure -- rather than an in-process simulation.

## Prerequisites

- Java 21. Verified locally with `openjdk version "21.0.1"`.
- Apache Maven. Verified locally with `Apache Maven 3.9.16`.
- PowerShell for the example commands below.
- The repository currently has no Maven wrapper, so use the installed `mvn`
  command from the repository root.

## What latency injection represents (read this before interpreting results)

`SLOW`, `VARIABLE_LATENCY`, and `TIMEOUT` modes inject delay via
`Thread.sleep`. This models a **waiting / I/O-bound gray failure**: the
request-handling thread is occupied and unavailable for other work, but
consumes negligible CPU while sleeping. This is why infrastructure CPU
metrics fail to reveal this class of degradation -- which is the specific
phenomenon this testbed studies.

**This does NOT model:** CPU saturation, garbage-collection pressure,
database lock contention, disk I/O contention, or any other latency source
that keeps the CPU busy while a request is in flight. Any paper or report
built on this testbed should scope its claims to the waiting/I/O-bound case
unless a separate fault mechanism is added and independently evaluated.

## Fault modes

| Mode | Behavior |
|---|---|
| `NORMAL` | Fixed low latency (`normalLatencyMs`). No fault injected. |
| `SLOW` | Fixed elevated latency (`slowLatencyMs`), applied to every request. |
| `VARIABLE_LATENCY` | Latency sampled per-request from `[variableLatencyMinMs, variableLatencyMaxMs)`, deterministically derived from (seed, runId, requestId) -- not from shared mutable RNG state, so results are reproducible regardless of concurrency or arrival order. |
| `INTERMITTENT_FAILURE` | A deterministically-sampled `intermittentFailurePercent`% of requests receive an injected error; the rest behave as `NORMAL`. |
| `HTTP_ERROR` | The service is alive and reachable; every request receives a configurable 5xx (`httpErrorStatusCode`) after `NORMAL`-latency processing. This is an in-process error, distinct from process unavailability. |
| `TIMEOUT` | Fixed latency (`timeoutModeLatencyMs`) intended by the experiment operator to exceed the caller's configured timeout. **The Fraud Service does not read or derive the Payment Service's timeout setting in any way** -- whether a request actually times out is determined entirely by the caller. |

**There is no `UNAVAILABLE` FraudMode.** Genuine process-level unavailability
(connection refused / connection reset) cannot be produced by a live service
returning an error -- that's a live service answering "no". It is produced
externally, by stopping or killing the Fraud Service JVM via the experiment
scripts (`scripts/`), so the Payment Service's HTTP client experiences a real
connection failure. `HTTP_ERROR` is the in-process analogue ("alive, but
answering with an error").

## Business decision vs. fault injection

Every response distinguishes the business fraud decision from injected fault
behavior:

```json
{
  "requestId": "req-123",
  "fraudDecision": "APPROVE",
  "faultMode": "SLOW",
  "faultInjected": true,
  "processingLatencyMs": 4012,
  "configuredDelayMs": 4000
}
```

`fraudDecision` is **always `APPROVE`** unless `businessRuleEnabled=true` is
explicitly set (disabled by default in every standard experimental profile).
This is deliberate: reliability success/failure must never be confused with
a legitimate fraud rejection. If you enable the business rule for a
fraud-logic-specific test, do not mix its results with reliability
experiments.

## Endpoints

| Method | Path | Notes |
|---|---|---|
| POST | `/fraud/check` | The fraud-check call itself. |
| GET / POST | `/admin/mode` | Read / switch the active `FraudMode`. |
| GET / POST | `/admin/config` | Read / partially update runtime fault parameters. Validated; invalid input returns `400`. |
| POST | `/admin/kill` | **Only registered under the `experiment` Spring profile.** Returns `404` on the default profile. Simulates a hard process failure for restart-recovery experiments. Must never be enabled in a normal deployment. |

## Build and test

From the repository root:

```powershell
mvn -pl fraud-service -am clean verify
```

This compiles the root reactor plus `fraud-service`, runs all unit and
integration tests, and builds `fraud-service/target/fraud-service.jar`.

## Reproducibility of stochastic modes

`VARIABLE_LATENCY` and `INTERMITTENT_FAILURE` derive their per-request
decision from `DeterministicSampler.forRequest(seed, runId, requestId)` --
a fresh `Random` computed independently for each request from stable inputs,
never from a shared mutable RNG. This means the same (seed, runId,
requestId) always produces the same delay or failure decision, regardless of
thread scheduling or arrival order, which a single shared `Random` instance
cannot guarantee under concurrent load. See
`DeterministicSamplerTest.resultsAreIdenticalUnderConcurrentExecutionRegardlessOfOrder`.

## Configuration validation

`/admin/config` rejects, with a deterministic `400` and message:

- negative latency values
- `intermittentFailurePercent` outside 0-100
- `variableLatencyMinMs > variableLatencyMaxMs`
- `httpErrorStatusCode` outside 400-599
- negative `businessRuleAmountThreshold`

## Running standalone

From the repository root:

```powershell
mvn -pl fraud-service -am spring-boot:run
```

Or run the packaged JAR after `clean verify`:

```powershell
java -jar .\fraud-service\target\fraud-service.jar
```

The default application port is `8081`.

## PowerShell smoke requests

```powershell
$base = "http://localhost:8081"
$body = @{
  paymentId = "p-1"
  accountId = "a-1"
  amount = 25.00
  currency = "USD"
  merchantId = "m-1"
  requestId = "r-1"
  runId = "manual-test"
} | ConvertTo-Json

Invoke-RestMethod "$base/actuator/health"
Invoke-RestMethod -Method Post "$base/admin/mode?mode=normal"
Invoke-RestMethod -Method Post "$base/fraud/check" -ContentType "application/json" -Body $body
Invoke-RestMethod -Method Post "$base/admin/mode?mode=slow"
Measure-Command {
  Invoke-RestMethod -Method Post "$base/fraud/check" -ContentType "application/json" -Body $body
}
Invoke-RestMethod "$base/actuator/health"
Invoke-RestMethod -Method Post "$base/admin/mode?mode=http_error"
try {
  Invoke-RestMethod -Method Post "$base/fraud/check" -ContentType "application/json" -Body $body -ErrorAction Stop
} catch {
  $_.Exception.Response.StatusCode.value__
}
Invoke-RestMethod -Method Post "$base/admin/mode?mode=normal"
try {
  Invoke-RestMethod -Method Post "$base/admin/kill" -ErrorAction Stop
} catch {
  $_.Exception.Response.StatusCode.value__
}
```

Available modes are `NORMAL`, `SLOW`, `VARIABLE_LATENCY`,
`INTERMITTENT_FAILURE`, `HTTP_ERROR`, and `TIMEOUT`. Switch modes with
`POST /admin/mode?mode=<mode>`. Mode names are case-insensitive.

## Tests

- `DeterministicSamplerTest` -- reproducibility and order-independence of stochastic sampling
- `FraudRuntimeConfigTest` -- config validation (unit, no Spring context)
- `FraudEvaluationServiceUnitTest` -- all fault modes, business-decision separation, reproducibility (unit, no Spring context)
- `FraudServiceIntegrationTest` -- real HTTP over a random port: mode switching, HTTP_ERROR status, health during SLOW, Micrometer counters, confirms `/admin/kill` is absent on the default profile, confirms invalid config is rejected with 400

Process-level unavailability (killing the JVM) is intentionally **not**
tested inside `@SpringBootTest` -- `System.exit` would kill the test JVM
itself. That is verified at the script/integration level once the Payment
Service exists to observe the resulting connection failure.

## Known limitations

- `Thread.sleep` models waiting or I/O-bound latency. It does not model CPU
  saturation, garbage-collection pressure, database lock contention, disk I/O
  contention, or any other latency source that keeps CPU busy.
- `HTTP_ERROR` is an application-level injected 5xx from a live service.
  True process-level unavailability must be created externally by stopping
  the Fraud Service process.
- `POST /admin/kill` is unavailable on the default profile and is only
  registered when the `experiment` Spring profile is active.
- This checkpoint verifies the standalone Fraud Service only; Payment Service
  and Event Consumer are intentionally not part of this Maven reactor yet.
