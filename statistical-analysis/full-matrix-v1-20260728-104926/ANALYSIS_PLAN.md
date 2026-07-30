# Analysis Plan

This plan was written before the final statistical report in the generated package. It limits analysis to the independently validated V1 full-matrix dataset and the protocol-defined variables.

## Research Questions

1. How observed Fraud Service degradation propagates into Payment Service latency and request outcomes.
2. How naive retry behavior compares with controlled and coordinated resilience modes.
3. How NONE, NON_ATOMIC, and ATOMIC HTTP idempotency modes affect duplicate payment execution.
4. How NON_IDEMPOTENT and IDEMPOTENT consumers behave under genuine Kafka redelivery scenarios.
5. How the combined controlled, atomic, idempotent configuration behaves under dependency pressure.

## Primary Descriptive Measures

Count, arithmetic mean, median, sample standard deviation, minimum, maximum, P50, P90, P95, P99, interquartile range, coefficient of variation where the mean is positive, success count, failure count, retry count, throughput, duplicate count, prevented duplicate count, Kafka ledger outcomes, and request outcome distributions are reported.

## Comparison Strategy

Comparisons are predefined by the protocol comparison groups. Baseline resilience rows are references for fault/resilience groups, NONE is the reference for HTTP idempotency groups, and NON_IDEMPOTENT is the reference for Kafka redelivery groups. Comparisons are reported in absolute and relative terms only when denominators are nonzero and semantically appropriate.

## Uncertainty

Confidence intervals are paired bootstrap intervals over matched iteration-level differences with seed 20260730 and 1000 resamples. The sampling unit is the configured iteration, not the individual request row.

## Statistical Testing Policy

No formal hypothesis tests are performed. The V1 protocol did not predeclare formal tests, the independent replication count is five iterations, request rows are correlated within scenario runs, and broad p-value screening would overstate evidence.

## Missing And Skipped Data

Skipped restart-replay scenarios are reported as skipped and are not treated as successful observations. Blank optional fields remain missing. Missing metric values are not converted to zero. Raw textual NaN values are retained only as raw Actuator/Kafka source values and are not used as finite numeric measurements.
