# Reliability Experiment Services

This worktree contains the Maven reactor for the Fraud Service, Payment Service,
shared event contract, and standalone Event Consumer used in reliability
experiments.

## Modules

- `fraud-service`: independent Fraud Service JVM on port `8081`.
- `payment-service`: independent Payment Service JVM on port `8080`.
- `event-contract`: shared `PaymentCompletedEvent` schema used by the producer
  and consumer to avoid incompatible event classes.
- `event-consumer`: independent Kafka consumer JVM on port `8082`.
- `experiment-runner`: Java 21 command-line orchestrator that configures
  service modes, runs reproducible scenarios, and writes raw observations under
  `results/<run-id>/`.

## Local Kafka

`docker-compose.yml` starts a single-node Kafka broker in KRaft mode, without
ZooKeeper. The broker listens on host port `9092`, uses a named Docker volume
called `kafka-data`, and creates the `payment-events` topic through the
`kafka-init` service.

PowerShell commands:

```powershell
docker compose up -d kafka kafka-init
docker compose ps
docker compose exec kafka kafka-topics --bootstrap-server localhost:9092 --list
docker compose exec kafka kafka-topics --bootstrap-server localhost:9092 --describe --topic payment-events
docker compose logs -f kafka
docker compose down
docker compose down --volumes --remove-orphans
```

The last command is safe cleanup for a disposable local run, but it deletes the
Kafka `kafka-data` volume and all topic data.

## Running Services

Use separate PowerShell terminals:

```powershell
mvn -pl fraud-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl event-consumer spring-boot:run
```

Health endpoints:

```powershell
Invoke-RestMethod http://localhost:8081/actuator/health
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8082/actuator/health
```

Experiment Runner:

```powershell
mvn -pl experiment-runner -am package
java -jar experiment-runner/target/experiment-runner.jar --scenario baseline --run-id local-baseline-001
```

The runner writes raw request logs, metric snapshots, summaries, failures, and
environment metadata. It does not generate research conclusions.

## Verification

```powershell
mvn -pl event-consumer -am clean verify
mvn -pl experiment-runner -am clean verify
mvn clean verify
```

Docker/Testcontainers Kafka tests are opt-in:

```powershell
mvn -pl event-consumer -am verify "-Ddocker.tests.enabled=true"
```

Only count those Docker tests as executed when Docker is installed and the test
report shows they were not skipped.
