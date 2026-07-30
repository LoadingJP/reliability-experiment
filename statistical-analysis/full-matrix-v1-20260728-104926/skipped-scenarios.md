# Skipped Scenarios

| scenario_id | family | comparison_group | reason |
| --- | --- | --- | --- |
| idempotency-atomic-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-non-atomic-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | Scenario requires external process restart orchestration; no restart command is configured. |
| idempotency-none-restart-replay | HTTP_IDEMPOTENCY_RESTART_REPLAY | http-idempotency-restart-replay | Scenario requires external process restart orchestration; no restart command is configured. |

Skipped scenarios retain zero request rows and are excluded from measured-effect calculations.
