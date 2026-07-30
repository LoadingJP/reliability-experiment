# Limitations And Threats

## Internal Validity

Service warm-up, container scheduling, shared host resources, Kafka startup behavior, instrumentation overhead, runner timing, and known transient runtime verification behavior may affect measured latency and throughput.

## Construct Validity

Metrics are interpreted according to the data dictionary. Retry amplification is limited to documented client request and Fraud call fields. Duplicate-prevention claims are limited to duplicate response, payment ID, prevented duplicate, conflict, and ledger metrics. Scenario PASS means the runner completed the configured scenario; it does not mean every request succeeded.

## External Validity

The dataset comes from a local Docker/single-host environment with synthetic workloads, local persistence, a limited service topology, one Kafka topic, no production traffic, and five configured iterations.

## Statistical Conclusion Validity

There are only five independent configured iterations. Request rows inside a scenario are correlated. Latency distributions are skewed, multiple protocol comparisons exist, outliers may be real system behavior, and formal population inference is limited.

## Reproducibility

The analysis is tied to fixed code, protocol, environment captures, checksum validation, deterministic analysis code, and explicit generated-output checksums. Portability to different hosts is limited by runtime and local resource differences.
