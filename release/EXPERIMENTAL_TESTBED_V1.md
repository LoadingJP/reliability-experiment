# Experimental Testbed V1

## Release Purpose

Experimental Testbed V1 freezes the repository as a reproducible local runtime
for reliability experiments in cloud-native financial microservices. The release
documents how to build, start, verify, and clean the testbed without generating
or inventing experiment measurements.

This release is documentation-only relative to the verified code baseline.

## Component Inventory

| Component | Module or service | Purpose |
|---|---|---|
| Shared event contract | `event-contract` | Defines `PaymentCompletedEvent` version `1`. |
| Fraud Service | `fraud-service` / `reliability-fraud-service` | Independent HTTP downstream with configurable fault modes. |
| Payment Service | `payment-service` / `reliability-payment-service` | Accepts payment requests, calls Fraud Service, persists local state, and publishes payment events. |
| Event Consumer | `event-consumer` / `reliability-event-consumer` | Consumes payment events and records ledger effects. |
| Kafka | `kafka` / `reliability-kafka` | Local single-node KRaft broker. |
| Kafka init | `kafka-init` / `reliability-kafka-init` | Creates and describes the `payment-events` topic. |
| Experiment Runner | `experiment-runner` | Java 21 command-line scenario orchestrator and raw-output writer. |
| Runtime scripts | `scripts/*.ps1` | Build, startup, health, log, cleanup, and smoke-verification helpers. |

## Supported Reliability Modes

Fraud Service fault modes:

- `NORMAL`
- `SLOW`
- `VARIABLE_LATENCY`
- `INTERMITTENT_FAILURE`
- `HTTP_ERROR`
- `TIMEOUT`

Payment Service resilience modes:

- `BASELINE`
- `NAIVE_RETRY`
- `CONTROLLED`
- `COORDINATED`

Payment Service idempotency modes:

- `NONE`
- `NON_ATOMIC`
- `ATOMIC`

Event Consumer modes:

- `NON_IDEMPOTENT`
- `IDEMPOTENT`

Event Consumer fault modes:

- `NORMAL`
- `PROCESSING_DELAY`
- `INTERMITTENT_FAILURE`
- `FAIL_BEFORE_PROCESSING`
- `FAIL_AFTER_LEDGER_WRITE_BEFORE_OFFSET_COMMIT`

## Verified Runtime Capabilities

Verified on `2026-07-24` against code commit
`f8b432c38cd9101da3f439d7d60636498c697800`:

- Full Maven reactor build and tests completed successfully.
- Docker Compose configuration rendered successfully.
- Docker service images built successfully on retry after an initial transient
  Maven Central SSL handshake failure.
- Compose startup from `docker compose down -v` completed successfully.
- Kafka, Fraud Service, Payment Service, and Event Consumer reached healthy
  state.
- `payment-events` existed in Kafka.
- Runtime admin controls for Fraud, Payment, and Event Consumer responded.
- A smoke payment was accepted.
- On warmed retry, Event Consumer receipt and ledger-effect metrics increased
  from `0` to `1`.
- The Experiment Runner jar was built by Maven as part of the reactor.

No Experiment Runner scenarios were executed for this freeze, and no experiment
results were generated.

## Verification Commands And Results

Baseline:

| Command | Result |
|---|---|
| `Get-Location` | Repository root was `C:\Users\13462\EB2 NIW MICROSERVICES\reliability-freeze`. |
| `git status --short --branch` | Clean branch `feature/research-freeze...origin/feature/full-experiment-platform`. |
| `git log -3 --oneline --decorate` | Head was `f8b432c` with `origin/feature/full-experiment-platform` at the same commit. |
| `git remote -v` | `origin` was `https://github.com/LoadingJP/reliability-experiment.git`. |
| `git fetch origin feature/full-experiment-platform` | Fetched successfully; `HEAD`, `origin/feature/full-experiment-platform`, and `FETCH_HEAD` all resolved to `f8b432c38cd9101da3f439d7d60636498c697800`. |

Toolchain:

| Command | Result |
|---|---|
| `java -version` | OpenJDK `21.0.1`. |
| `mvn -version` | Apache Maven `3.9.16`; Java `21.0.1`; Windows 11 `10.0` `amd64`. |
| `docker --version` | Initially failed because `docker` was not on `PATH`; passed after prepending Docker CLI path, reporting Docker `29.2.0`. |
| `docker compose version` | Initially failed because `docker` was not on `PATH`; passed after prepending Docker CLI path, reporting Compose `v5.0.2`. |

Build and runtime:

| Command | Result |
|---|---|
| `mvn clean verify` | First attempt timed out after about 10 minutes; rerun passed. Surefire totals: `96` tests, `0` failures, `0` errors, `1` skipped. |
| `docker compose config` | Passed. |
| `docker compose --progress plain build` | First attempt failed during Maven Central dependency resolution inside Docker; retry passed and built all three service images. |
| `docker compose down -v` | Passed; removed runtime containers, network, and named volumes. |
| `docker compose up -d` | Passed. |
| `docker compose ps` | First snapshot showed Kafka and Fraud healthy while Payment and Event Consumer were still `health: starting`; final snapshot showed all four long-running services healthy. |
| `.\scripts\verify-runtime.ps1` | First attempt passed health/admin/payment acceptance but timed out waiting for Event Consumer metrics because the first Kafka send missed producer topic metadata. Warmed retry passed fully. |

Final validation after documentation:

```powershell
git diff --check
git grep <the three standard Git conflict-marker patterns> -- .
mvn clean verify
```

Observed result:

- `git diff --check`: passed with only Git line-ending conversion warnings on
  this Windows checkout.
- Conflict-marker grep: no matches.
- Final `mvn clean verify`: passed; Surefire totals remained `96` tests,
  `0` failures, `0` errors, and `1` skipped Testcontainers test.

## Known Limitations

- The testbed uses local H2 for Payment Service and Event Consumer persistence.
- H2 concurrency, isolation, file locking, and storage behavior are not evidence
  for production database behavior.
- Kafka is a single local KRaft broker with one topic, one partition, and
  replication factor `1`.
- Payment database writes, idempotency writes, and Kafka publication are not
  atomic together.
- Cold Docker startup can need additional warm-up before the first Payment
  Service Kafka producer send has usable topic metadata.
- Testcontainers Kafka validation is opt-in and was skipped in normal Maven
  verification.
- Kafka redelivery scenarios depend on a real Docker Kafka runtime.
- Restart-replay idempotency scenarios require external restart orchestration and
  are skipped by the runner unless that orchestration is supplied.
- Generated results must never be fabricated or manually edited.

## Commit Hash

Verified code baseline:

```text
f8b432c38cd9101da3f439d7d60636498c697800
```

The final release tag should be created only after this branch and the protocol
branch are merged.
