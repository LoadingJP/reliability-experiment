# Reliability Experiment Services

This repository contains the Maven reactor for the local reliability testbed:
Fraud Service, Payment Service, shared event contract, Event Consumer, and the
Experiment Runner.

It is an experimental runtime for local research. It is not a production-grade
deployment template.

## Modules

- `fraud-service`: independent Fraud Service JVM on port `8081`.
- `payment-service`: independent Payment Service JVM on port `8080`.
- `event-contract`: shared `PaymentCompletedEvent` schema used by the producer
  and consumer to avoid incompatible event classes.
- `event-consumer`: independent Kafka consumer JVM on port `8082`.
- `experiment-runner`: Java 21 command-line orchestrator that configures
  service modes, runs reproducible scenarios, and writes raw observations under
  `results/<run-id>/`.

## Prerequisites

- Java 21.
- Apache Maven 3.9 or newer.
- PowerShell 5.1 or newer.
- Docker Desktop on Windows for Docker Compose modes.
- Docker Compose v2 for `docker compose ...` commands.

Docker is required only for Compose mode and for Kafka in hybrid mode. The
repository does not install Docker, Java, or Maven.

## Ports And Addresses

| Component | Host address | Compose network address |
|---|---|---|
| Payment Service | `http://localhost:8080` | `http://payment-service:8080` |
| Fraud Service | `http://localhost:8081` | `http://fraud-service:8081` |
| Event Consumer | `http://localhost:8082` | `http://event-consumer:8082` |
| Kafka broker | `localhost:9092` | `kafka:29092` |

Health endpoints:

```powershell
Invoke-RestMethod http://localhost:8081/actuator/health
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8082/actuator/health
```

## Complete Compose Mode

The full local runtime is defined in `docker-compose.yml`.

It starts:

- Kafka in KRaft mode, no ZooKeeper.
- `kafka-init`, which creates the `payment-events` topic.
- Fraud Service on `8081`.
- Payment Service on `8080`.
- Event Consumer on `8082`.
- Named volumes for Kafka, Payment Service H2 state, and Event Consumer H2
  state.

One-command startup:

```powershell
.\scripts\start-all.ps1
```

Runtime smoke verification:

```powershell
.\scripts\verify-runtime.ps1
```

Logs and shutdown:

```powershell
.\scripts\show-logs.ps1
.\scripts\show-logs.ps1 -Service payment-service -Tail 100
.\scripts\stop-all.ps1
```

Safe cleanup:

```powershell
.\scripts\clean-runtime.ps1
.\scripts\clean-runtime.ps1 -RemoveVolumes
.\scripts\clean-runtime.ps1 -RemoveVolumes -RemoveLocalData
```

`stop-all.ps1` and `clean-runtime.ps1` preserve named volumes by default.
Use `-RemoveVolumes` only for disposable local runs where Kafka and service H2
state may be deleted.

Equivalent direct Docker commands:

```powershell
docker compose config
docker compose build
docker compose up -d
.\scripts\verify-runtime.ps1
docker compose down
```

## Hybrid Mode

Hybrid mode runs Kafka in Docker and the Java services locally through Maven.
This is useful while developing service code.

Start Kafka and create the topic:

```powershell
.\scripts\start-infrastructure.ps1
```

Start each service in a separate terminal from the repository root:

```powershell
mvn -pl fraud-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl event-consumer spring-boot:run
```

Local defaults use:

- `payment.fraud.base-url=http://localhost:8081`
- `spring.kafka.bootstrap-servers=localhost:9092`
- Payment H2 path `./data/payment-service-db`
- Event Consumer H2 path `./data/event-consumer`

Then verify:

```powershell
.\scripts\verify-runtime.ps1
```

## Experiment Runner

Build and run the command-line orchestrator from the repository root:

```powershell
mvn -pl experiment-runner -am package
java -jar experiment-runner/target/experiment-runner.jar --scenario baseline --run-id local-baseline-001
```

The runner configures service modes, runs reproducible scenarios, and writes raw
request logs, metric snapshots, summaries, failures, and environment metadata to
`results/<run-id>/`. It does not generate research conclusions or fabricate
missing results.

## Build And Test

Run the full Maven validation without skipping tests:

```powershell
mvn clean verify
```

The script equivalent is:

```powershell
.\scripts\build-all.ps1
```

To also build Docker images after Maven validation:

```powershell
.\scripts\build-all.ps1 -BuildDockerImages
```

Testcontainers-based Docker tests remain opt-in:

```powershell
mvn -pl event-consumer -am verify "-Ddocker.tests.enabled=true"
```

Only count those Docker tests as executed when Docker is installed and the test
report shows they were not skipped.

## Runtime Profiles And Overrides

Local Maven execution uses the default application configuration and localhost
addresses.

Compose mode sets `SPRING_PROFILES_ACTIVE=docker` and uses Docker DNS names:

- Payment calls Fraud Service at `http://fraud-service:8081`.
- Payment publishes to Kafka at `kafka:29092`.
- Event Consumer reads from Kafka at `kafka:29092`.
- Payment data is stored under `/var/lib/reliability/payment-service`.
- Event Consumer data is stored under `/var/lib/reliability/event-consumer`.

Test profile files use in-memory or test-scoped H2 settings where applicable.
Generated database files, Kafka data, logs, and build outputs are excluded from
Git.

Useful runtime controls:

```powershell
Invoke-RestMethod -Method Post "http://localhost:8081/admin/mode?mode=NORMAL"
Invoke-RestMethod -Method Post "http://localhost:8080/admin/resilience-mode?mode=BASELINE"
Invoke-RestMethod -Method Post "http://localhost:8080/admin/idempotency-mode?mode=ATOMIC"
Invoke-RestMethod -Method Post "http://localhost:8082/admin/mode?mode=IDEMPOTENT"
Invoke-RestMethod -Method Post "http://localhost:8082/admin/fault-mode?mode=NORMAL"
```

Event Consumer mode and fault mode can also be set as startup configuration
values:

```powershell
mvn -pl event-consumer spring-boot:run "-Dspring-boot.run.arguments=--event.consumer.mode=IDEMPOTENT --event.consumer.fault-mode=NORMAL"
```

Audit status endpoints:

```powershell
Invoke-RestMethod "http://localhost:8080/admin/status?runId=runtime-smoke"
Invoke-RestMethod "http://localhost:8082/admin/status"
```

## Runtime Verification

`scripts/verify-runtime.ps1` checks:

- Kafka is reachable.
- `payment-events` exists.
- Fraud, Payment, and Event Consumer health endpoints report `UP`.
- Fraud mode can be set through its admin endpoint.
- Payment resilience and idempotency modes can be set through admin endpoints.
- Event Consumer mode and fault mode can be set through admin endpoints.
- A payment is accepted by Payment Service.
- Event Consumer metrics show the event was received.
- Event Consumer metrics show a ledger effect was created.

## Persistent State

Compose named volumes:

- `kafka-data`: Kafka KRaft log data and topics.
- `payment-service-data`: Payment Service H2 files.
- `event-consumer-data`: Event Consumer H2 files.

Hybrid/local Maven state:

- `./data/payment-service-db*`
- `./data/event-consumer*`

These files are intentionally ignored by Git.

## Known Limitations

- The testbed uses local H2 for service persistence.
- Kafka is a single-node local broker with one local topic.
- No unnecessary monitoring stack is included yet.
- Payment database writes, idempotency writes, and Kafka publication are not
  committed atomically together. This is a direct database/Kafka dual-write
  limitation.
- Event Consumer has no dead-letter topic; poison records can block the
  partition.
- The Docker Compose setup is for reproducible local experiments, not
  production deployment.

## Experiment Runner Integration Notes

The Experiment Runner branch can treat these scripts as the runtime boundary:

- Use `start-all.ps1` or `start-infrastructure.ps1` before running scenarios.
- Use `wait-for-health.ps1` before sending traffic.
- Use Fraud and Payment admin endpoints to set modes.
- Configure Event Consumer mode and fault mode before process startup.
- Use unique `requestId` and `Idempotency-Key` values per scenario.
- Collect Payment and Event Consumer metrics from `/actuator/metrics` or
  `/actuator/prometheus`.
- Use `show-logs.ps1` on failure and `stop-all.ps1` at the end of a run.

The `experiment-runner` module implements the Java orchestration boundary. Any
future Python analysis should consume the generated raw CSV/JSON outputs rather
than replacing them with inferred or fabricated observations.
