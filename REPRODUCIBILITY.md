# Reproducibility Record

This repository is frozen as a reproducible local experimental testbed for
reliability scenarios across independent JVM services. This document records the
verified environment and operating protocol. It is not a results report.

## Verified Repository State

- Branch: `feature/research-freeze`
- Base branch checked: `origin/feature/full-experiment-platform`
- Verified code commit: `f8b432c38cd9101da3f439d7d60636498c697800`
- Short commit: `f8b432c`
- Commit subject: `fix: stabilize Kafka healthcheck for local runtime`
- Verification date: `2026-07-24`

The freeze documentation may be committed after this verification commit. That
commit must remain documentation-only and must not change service behavior,
scenario definitions, reliability semantics, or generated measurements.

## Host Environment

- Operating system reported by Maven: `Windows 11`, version `10.0`, `amd64`
- Operating system reported by .NET runtime: `Microsoft Windows 10.0.26200`,
  `X64`
- CPU: `Intel(R) Core(TM) i5-8250U CPU @ 1.60GHz`
- Logical processors reported: `8`
- Total physical memory at sampling time: `8490553344` bytes
  (`7.91 GiB`)
- Available physical memory at sampling time: `494014464` bytes
  (`0.46 GiB`)

Available memory is a point-in-time host reading and can change during Maven,
Docker, IDE, or browser activity.

## Toolchain

- Java:

```text
openjdk version "21.0.1" 2023-10-17
OpenJDK Runtime Environment (build 21.0.1+12-29)
OpenJDK 64-Bit Server VM (build 21.0.1+12-29, mixed mode, sharing)
```

- Maven:

```text
Apache Maven 3.9.16
Maven home: C:\Program Files\apache-maven-3.9.16
Java version: 21.0.1, vendor: Oracle Corporation, runtime: C:\Program Files\jdk-21.0.1
Default locale: en_US, platform encoding: UTF-8
OS name: "windows 11", version: "10.0", arch: "amd64", family: "windows"
```

- Docker:

```text
Docker version 29.2.0, build 0b9d198
```

- Docker Compose:

```text
Docker Compose version v5.0.2
```

Note: the initial `docker --version` and `docker compose version` commands
failed because `docker` was not on the PowerShell `PATH`. The installed CLI was
available at `C:\Program Files\Docker\Docker\resources\bin\docker.exe`; Docker
checks were rerun with that directory prepended to `PATH`.

## Maven Reactor

The Maven reactor order is:

1. `reliability-experiment`
2. `event-contract`
3. `event-consumer`
4. `experiment-runner`
5. `fraud-service`
6. `payment-service`

Full validation command:

```powershell
mvn clean verify
```

Observed validation result on `2026-07-24`: build success after an earlier
10-minute command timeout. Surefire totals were `96` tests, `0` failures,
`0` errors, and `1` skipped test. The skipped test was the opt-in
Testcontainers Kafka test.

## Docker Runtime

Docker Compose project name: `reliability-runtime`

| Service | Container | Image | Host port | Internal port |
|---|---|---|---:|---:|
| `kafka` | `reliability-kafka` | `confluentinc/cp-kafka:7.6.1` | `9092` | `29092` |
| `kafka-init` | `reliability-kafka-init` | `confluentinc/cp-kafka:7.6.1` | none | none |
| `fraud-service` | `reliability-fraud-service` | `reliability-runtime/fraud-service:local` | `8081` | `8081` |
| `payment-service` | `reliability-payment-service` | `reliability-runtime/payment-service:local` | `8080` | `8080` |
| `event-consumer` | `reliability-event-consumer` | `reliability-runtime/event-consumer:local` | `8082` | `8082` |

Kafka topic:

- Topic: `payment-events`
- Partitions: `1`
- Replication factor: `1`
- Cleanup policy: `delete`
- Retention: `604800000` ms

Compose startup creates named volumes:

- `reliability-runtime_kafka-data`
- `reliability-runtime_payment-service-data`
- `reliability-runtime_event-consumer-data`

## Startup Commands

From the repository root:

```powershell
docker compose config
docker compose --progress plain build
docker compose down -v
docker compose up -d
docker compose ps
```

Equivalent script entry point:

```powershell
.\scripts\start-all.ps1
```

If Docker is installed but not on `PATH` in PowerShell, use a shell with Docker
available or temporarily prepend the Docker CLI directory:

```powershell
$env:Path = "C:\Program Files\Docker\Docker\resources\bin;" + $env:Path
```

## Health Verification Commands

Runtime health and smoke verification:

```powershell
.\scripts\verify-runtime.ps1
```

Infrastructure-only health:

```powershell
.\scripts\wait-for-health.ps1 -InfrastructureOnly
```

Manual health checks:

```powershell
Invoke-RestMethod http://localhost:8081/actuator/health
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8082/actuator/health
docker compose exec -T kafka kafka-topics --bootstrap-server localhost:9092 --list
```

Observed runtime verification on `2026-07-24`:

- `docker compose config`: passed.
- First `docker compose --progress plain build`: failed during Maven Central
  dependency resolution inside the container with an SSL handshake termination
  while resolving the Spring Boot BOM.
- Retried `docker compose --progress plain build`: passed.
- `docker compose down -v`: passed and removed containers, network, and named
  volumes.
- `docker compose up -d`: passed.
- First post-start `docker compose ps`: Kafka and Fraud Service were healthy;
  Payment Service and Event Consumer were still `health: starting`.
- First `.\scripts\verify-runtime.ps1`: health checks and admin controls passed,
  a payment was accepted, but event receipt stayed at `0` through polling before
  the command timeout. Payment logs showed the first Kafka send failed because
  `payment-events` was not present in producer metadata after `1000 ms`.
- Warmed retry of `.\scripts\verify-runtime.ps1`: passed. Event receipt and
  ledger metrics both increased from `0` to `1`.
- Final `docker compose ps`: all runtime containers were healthy.

## Cleanup Commands

Stop without deleting named volumes:

```powershell
docker compose down
.\scripts\stop-all.ps1
```

Remove containers, network, and named Docker volumes:

```powershell
docker compose down -v
.\scripts\clean-runtime.ps1 -RemoveVolumes
```

Remove local non-Compose data only when the run is disposable:

```powershell
.\scripts\clean-runtime.ps1 -RemoveLocalData
```

Generated database files, logs, build outputs, and result directories must not be
committed.

## Experiment Runner Command

Build the runner:

```powershell
mvn -pl experiment-runner -am package
```

Run a named scenario with an explicit run id:

```powershell
java -jar experiment-runner/target/experiment-runner.jar `
  --config experiment-runner/src/main/resources/experiment-runner.yml `
  --scenario baseline `
  --run-id local-baseline-001 `
  --output-dir results
```

Use a unique, meaningful `--run-id` for every real run. Do not run the
Experiment Runner as part of repository freeze verification unless the task is
explicitly to generate measurements.

## Result Directory Policy

- The Experiment Runner writes to `results/<run-id>/`.
- Existing run directories are never overwritten by the runner.
- `results/` and `experiment-runner/results/` are excluded by `.gitignore`.
- Raw runner outputs are the source of truth for later analysis.
- `scenario-summary.*` files are descriptive convenience outputs, not a place to
  invent missing data.
- Generated measurements must never be fabricated, manually edited, backfilled,
  rounded into preferred values, or replaced with assumptions.
- Missing measurements must remain missing or be represented exactly as the
  runner emitted them.

## Known Limitations

### H2 Persistence

Payment Service and Event Consumer use H2 for local persistence. H2 is suitable
for local repeatability and tests, but its concurrency, isolation, file locking,
and storage behavior must not be generalized to a production database. Claims
about PostgreSQL or another database require running the same scenarios against
that database.

### Single-Node Kafka

The local Kafka runtime is one KRaft broker/controller process with a
one-partition `payment-events` topic and replication factor `1`. It does not
exercise broker failover, multi-partition ordering, cross-broker replication, or
production-grade durability.

### Direct Database/Kafka Publication

Payment persistence, idempotency persistence, and Kafka publication are not
committed atomically together. This is a direct database/Kafka dual-write
limitation. Kafka producer settings do not close that atomicity window.

### Docker Warm-Up

A cold Compose startup can report HTTP health before the first Payment Service
Kafka producer send has refreshed topic metadata. On `2026-07-24`, the first
runtime smoke attempt accepted a payment but did not publish its event because
the producer timed out waiting for `payment-events` metadata after `1000 ms`.
A warmed retry succeeded and verified event consumption plus ledger observation.
Use health polling and preserve the full first-attempt outcome in verification
notes.

### Testcontainers

The Testcontainers Kafka test is opt-in through
`-Ddocker.tests.enabled=true`. In the normal `mvn clean verify` run on
`2026-07-24`, it was skipped. Testcontainers also logged that it could not find a
valid Docker environment from the Java test process because Docker was not
available on the process `PATH`. Count this test as executed only when the
property is enabled and the test report shows it was not skipped.
