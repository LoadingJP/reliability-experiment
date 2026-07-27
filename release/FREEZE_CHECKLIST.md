# Freeze Checklist

Use this checklist immediately before creating a release tag. Keep generated
runtime state and measurements out of Git.

- [ ] Clean Git state confirmed with `git status --short --branch`.
- [ ] Full Maven build passed with `mvn clean verify`.
- [ ] Docker image build passed with `docker compose --progress plain build`.
- [ ] Clean Compose startup passed from a disposable state.
- [ ] All long-running containers report healthy in `docker compose ps`.
- [ ] Kafka topic `payment-events` exists.
- [ ] Payment flow verified through `POST /payments`.
- [ ] Event consumption verified through Event Consumer metrics.
- [ ] Ledger observation verified through Event Consumer ledger metrics or
  status endpoint.
- [ ] Experiment Runner availability verified by building
  `experiment-runner/target/experiment-runner.jar`.
- [ ] Generated results are excluded by Git.
- [ ] No database files are committed.
- [ ] No logs are committed.
- [ ] No credentials are committed.
- [ ] No conflict markers are present.

Suggested verification commands:

```powershell
git status --short --branch
mvn clean verify
docker compose config
docker compose --progress plain build
docker compose down -v
docker compose up -d
docker compose ps
.\scripts\verify-runtime.ps1
git diff --check
git grep <the three standard Git conflict-marker patterns> -- .
```

Tagging must wait until this branch and the protocol branch are merged.
