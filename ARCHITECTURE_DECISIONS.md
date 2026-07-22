# Architecture Decisions

## Payment Idempotency Subsystem

Status: accepted for the idempotency research checkpoint.

Scope: Payment Service HTTP idempotency, payment persistence, request
fingerprinting, duplicate handling, idempotency metrics, tests, and local H2
documentation. Fraud Service behavior, Kafka, Event Consumer, experiment
runner, Python analysis, and paper content remain outside this checkpoint.

## Modes

Payment Service supports three runtime idempotency modes:

- `NONE`: every valid payment request executes independently and creates a new
  payment record. `Idempotency-Key` is ignored.
- `NON_ATOMIC`: intentionally unsafe research baseline. The service looks up
  the key, executes the payment, then stores the result. Sequential duplicates
  replay the stored result, but concurrent duplicates can race and create
  multiple payment records.
- `ATOMIC`: production-style research treatment. The service reserves the
  idempotency key before payment execution. Only the reservation owner executes
  the payment.

`NON_ATOMIC` must remain unsafe because it is the baseline used to demonstrate
why lookup-then-execute idempotency is insufficient under concurrency.

## Atomic State Machine

Atomic idempotency records use:

```text
IN_PROGRESS
COMPLETED
FAILED
```

The normal transition is `IN_PROGRESS -> COMPLETED`. A downstream or internal
payment failure moves the record to `FAILED` with a stored failure reason.
Failed records for the same fingerprint are retryable: the next same-payload
request can re-reserve the key and execute again, so a transient failure does
not permanently block the key. A different fingerprint always returns HTTP 409.

The reservation protocol is:

1. Compute the deterministic request fingerprint.
2. Reserve `idempotency_key` with a unique database constraint, status
   `IN_PROGRESS`, owner token, and stale deadline.
3. Execute payment only after ownership is established.
4. Re-lock the row, verify owner token and `IN_PROGRESS`, store the response,
   and move to `COMPLETED` or `FAILED`.
5. Replay `COMPLETED` rows for the same fingerprint with `duplicate=true`.

Same-JVM same-key requests first use a bounded stripe lock to avoid local H2
write-lock starvation. This does not replace the persisted reservation. It
only keeps local contenders from repeatedly polling the same H2 row while the
owner is finishing. Cross-process correctness still depends on the database
unique key, owner token, and stale recovery.

`IN_PROGRESS` handling is bounded by
`payment.idempotency.in-progress-wait-timeout` and polls with
`payment.idempotency.in-progress-poll-interval`. Stale reservations are
identified by `expires_at`; a stale row is marked failed for audit and then
re-reserved by the current request.

## Fingerprint Contract

The fingerprint is SHA-256 over a canonical string containing:

- trimmed account ID;
- trimmed merchant ID;
- normalized amount;
- uppercase trimmed currency.

It excludes request ID, run ID, timestamps, generated payment ID, retry count,
and resilience mode. Event Consumer work must preserve this contract when it
adds asynchronous processing; adding experiment metadata to the fingerprint
would break HTTP/Event equivalence.

## Persistence

Payment records and idempotency records are stored through Spring Data JPA.
`idempotency_records.idempotency_key` has a unique constraint. The idempotency
row stores status, fingerprint, owner token, created/updated/completed/stale
timestamps, failure reason, and the response fields needed for replay.

Local execution and tests use H2. H2 is acceptable for this checkpoint because
the implementation is being tested as a local single-process research service.
H2 concurrency and file-locking behavior are not PostgreSQL behavior. Do not
claim PostgreSQL results unless the same scenarios are executed against
PostgreSQL.

## API Outcomes

- Missing `Idempotency-Key` in `NON_ATOMIC` or `ATOMIC`: HTTP 400.
- First valid request: normal payment response.
- Same key and same fingerprint after completion: original response with
  `duplicate=true`.
- Same key and different fingerprint: HTTP 409 with
  `conflictReason=PAYLOAD_MISMATCH`.
- Same key while another owner remains in progress beyond the wait bound: HTTP
  409 with `conflictReason=IN_PROGRESS`.
- `NONE`: repeated requests execute independently.

## Metrics

The exact idempotency metric names are:

- `payment.idempotency.lookups.total`
- `payment.idempotency.lookup.hits.total`
- `payment.idempotency.reservations.new.total`
- `payment.idempotency.reservations.conflicts.total`
- `payment.idempotency.reservations.failures.total`
- `payment.idempotency.responses.completed_replays.total`
- `payment.idempotency.fingerprints.conflicts.total`
- `payment.idempotency.in_progress.encounters.total`
- `payment.idempotency.failed.reservations.total`
- `payment.idempotency.stale.reservations.total`
- `payment.idempotency.duplicate.executions.total`
- `payment.idempotency.prevented.duplicate.executions.total`
- `payment.idempotency.lookup.latency`
- `payment.idempotency.reservation.latency`
- `payment.idempotency.concurrent.wait.duration`
- `payment.records.created.total`

## Event Consumer Contract

Future Event Consumer work must:

- preserve the fingerprint fields above;
- reserve idempotency ownership before side effects in any asynchronous atomic
  path;
- honor `COMPLETED` replay and fingerprint-conflict semantics;
- avoid converting `NON_ATOMIC` into a safe path, because it is the experimental
  baseline;
- keep HTTP response and event-result enum names compatible with the current
  `PaymentResponse` fields.
