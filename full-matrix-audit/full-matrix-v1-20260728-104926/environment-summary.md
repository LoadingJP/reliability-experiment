# Environment Summary

Run ID: full-matrix-v1-20260728-104926
Pre-run capture timestamp: 2026-07-28T11:05:41.3413679-05:00
Starting commit: 7d932044113170a6cc86ecbe507f2a2db2fe9956
Branch: feature/full-matrix-execution

## Exact Runner Command

``text
java -jar experiment-runner/target/experiment-runner.jar --config experiment-runner/config/full-matrix-v1.yml --run-id full-matrix-v1-20260728-104926 --output-dir results
``

## Java

``text
java.exe : openjdk version "21.0.1" 2023-10-17
At line:14 char:17
+ $javaVersion = (& java -version 2>&1) | Out-String
+                 ~~~~~~~~~~~~~~~~~~~~
    + CategoryInfo          : NotSpecified: (openjdk version "21.0.1" 2023-10-17:String) [], RemoteException
    + FullyQualifiedErrorId : NativeCommandError

OpenJDK Runtime Environment (build 21.0.1+12-29)
OpenJDK 64-Bit Server VM (build 21.0.1+12-29, mixed mode, sharing)

``

## Maven

``text
Apache Maven 3.9.16 (2bdd9fddda4b155ebf8000e807eb73fd829a51d5)
Maven home: C:\Program Files\apache-maven-3.9.16
Java version: 21.0.1, vendor: Oracle Corporation, runtime: C:\Program Files\jdk-21.0.1
Default locale: en_US, platform encoding: UTF-8
OS name: "windows 11", version: "10.0", arch: "amd64", family: "windows"

``

## Docker

``text
Docker version 29.2.0, build 0b9d198
Docker Compose version v5.0.2

``

Docker CLI path note: plain docker was initially unavailable on PATH; commands in this execution prepended C:\Program Files\Docker\Docker\resources\bin.

## Host OS and Resources

OS: Microsoft Windows 11 Home 10.0.26200 64-bit
Logical processors: 8
Physical processors: 1
Total physical memory bytes: 8490553344
Available physical memory at pre-run capture KB: 1104428
Docker available memory from docker info: see raw docker info below.

## Scenario Configuration Summary

Configuration file: experiment-runner/config/full-matrix-v1.yml
Configured scenarios: 42
Scenario families: BASELINE, COMBINED, FRAUD_FAULT, HTTP_IDEMPOTENCY, HTTP_IDEMPOTENCY_RESTART_REPLAY, KAFKA_REDELIVERY, RETRY_AMPLIFICATION
Configured iterations: 5
Default request count: 100
Request count values in configuration: 1, 2, 60, 100
Default concurrency: 10
Concurrency values in configuration: 1, 10, 30
Warm-up count: 10 per scenario before measured iterations
Docker-dependent scenarios: kafka-redelivery-non-idempotent; kafka-redelivery-idempotent; kafka-intermittent-redelivery-non-idempotent; kafka-intermittent-redelivery-idempotent
Expected raw files: run-metadata.json; environment.json; requests.csv; requests.json; metrics-before.json; metrics-after.json; scenario-summary.csv; scenario-summary.json; failures.json

Configured measured request rows if every scenario executes all iterations, including external-restart markers: 13595.
Configured measured request rows excluding restart-replay scenarios that the protocol says are skipped without external orchestration: 13580.
Configured warm-up requests for non-skipped scenarios if all non-restart scenarios reach warm-up: 390.
Configured inter-scenario delay floor: 41 seconds across 42 scenarios at 1000 ms after each scenario except no assumed scheduler/runtime overhead.
Runtime estimate from configuration only: minimum is bounded by 13,580 measured HTTP attempts plus up to 390 warm-up attempts, 42 health/configure/metric snapshot phases, Kafka ledger waits where applicable, and configured 1-second inter-scenario delays. No measured duration is inferred before execution.

## Docker Images

``text
CONTAINER                     REPOSITORY                            TAG                 PLATFORM            IMAGE ID            SIZE                CREATED
reliability-event-consumer    reliability-runtime/event-consumer    local               linux/amd64         d0910d19bef2        166MB               3 days ago
reliability-fraud-service     reliability-runtime/fraud-service     local               linux/amd64         2655ddc5c3ac        123MB               3 days ago
reliability-kafka             confluentinc/cp-kafka                 7.6.1               linux/amd64         620734d9fc0b        453MB               2 years ago
reliability-kafka-init        confluentinc/cp-kafka                 7.6.1               linux/amd64         620734d9fc0b        453MB               2 years ago
reliability-payment-service   reliability-runtime/payment-service   local               linux/amd64         cdaea247e260        168MB               3 days ago

``

## Docker Containers

``text
/reliability-event-consumer ce50f789700d0716aa102330aeb317bb8afdc27f5d51a05c8bbd72a8a137d8c2 sha256:d0910d19bef27b1e29afc2e83fec1d4b32f21b34316186fbba6ddac3ced1f76b
/reliability-fraud-service cedea307aa6838f22a29305cf7c0c75c4d922b1af1637af7de2d213fc9ef265c sha256:2655ddc5c3ac13278a08e8887bfdc52c82093d2f6b1f693bcb3b355e92573d04
/reliability-kafka 2f386203b59aab2c9513e51af5d451f8a68a733fa876a933b4d5d12b697f0bf6 sha256:620734d9fc0bb1f9886932e5baf33806074469f40e3fe246a3fdbb59309535fa
/reliability-payment-service 15635a59abd752e59adf48f92330e5319c6a2f39f28c304f5204fb5d9b82a8e2 sha256:cdaea247e260e1ad68d6892f783fccc3c32ce6dc426091b36cbaff75af40dfbf

``

## Docker Info

``text
Client:
 Version:    29.2.0
 Context:    desktop-linux
 Debug Mode: true
 Plugins:
  ai: Docker AI Agent - Ask Gordon (Docker Inc.)
    Version:  v1.17.2
    Path:     C:\Program Files\Docker\cli-plugins\docker-ai.exe
  buildx: Docker Buildx (Docker Inc.)
    Version:  v0.31.1-desktop.1
    Path:     C:\Program Files\Docker\cli-plugins\docker-buildx.exe
  compose: Docker Compose (Docker Inc.)
    Version:  v5.0.2
    Path:     C:\Program Files\Docker\cli-plugins\docker-compose.exe
  debug: Get a shell into any image or container (Docker Inc.)
    Version:  0.0.47
    Path:     C:\Program Files\Docker\cli-plugins\docker-debug.exe
  desktop: Docker Desktop commands (Docker Inc.)
    Version:  v0.2.0
    Path:     C:\Program Files\Docker\cli-plugins\docker-desktop.exe
  extension: Manages Docker extensions (Docker Inc.)
    Version:  v0.2.31
    Path:     C:\Program Files\Docker\cli-plugins\docker-extension.exe
  init: Creates Docker-related starter files for your project (Docker Inc.)
    Version:  v1.4.0
    Path:     C:\Program Files\Docker\cli-plugins\docker-init.exe
  mcp: Docker MCP Plugin (Docker Inc.)
    Version:  v0.37.0
    Path:     C:\Program Files\Docker\cli-plugins\docker-mcp.exe
  model: Docker Model Runner (Docker Inc.)
    Version:  v1.0.8
    Path:     C:\Program Files\Docker\cli-plugins\docker-model.exe
  offload: Docker Offload (Docker Inc.)
    Version:  v0.5.41
    Path:     C:\Program Files\Docker\cli-plugins\docker-offload.exe
  pass: Docker Pass Secrets Manager Plugin (beta) (Docker Inc.)
    Version:  v0.0.24
    Path:     C:\Program Files\Docker\cli-plugins\docker-pass.exe
  sandbox: Docker Sandbox (Docker Inc.)
    Version:  v0.11.0
    Path:     C:\Users\13462\.docker\cli-plugins\docker-sandbox.exe
  sbom: View the packaged-based Software Bill Of Materials (SBOM) for an image (Anchore Inc.)
    Version:  0.6.0
    Path:     C:\Program Files\Docker\cli-plugins\docker-sbom.exe
  scout: Docker Scout (Docker Inc.)
    Version:  v1.19.0
    Path:     C:\Program Files\Docker\cli-plugins\docker-scout.exe

Server:
 Containers: 10
  Running: 4
  Paused: 0
  Stopped: 6
 Images: 12
 Server Version: 29.2.0
 Storage Driver: overlayfs
  driver-type: io.containerd.snapshotter.v1
 Logging Driver: json-file
 Cgroup Driver: cgroupfs
 Cgroup Version: 2
 Plugins:
  Volume: local
  Network: bridge host ipvlan macvlan null overlay
  Log: awslogs fluentd gcplogs gelf journald json-file local splunk syslog
 CDI spec directories:
  /etc/cdi
  /var/run/cdi
 Discovered Devices:
  cdi: docker.com/gpu=webgpu
 Swarm: inactive
 Runtimes: io.containerd.runc.v2 nvidia runc
 Default Runtime: runc
 Init Binary: docker-init
 containerd version: dea7da592f5d1d2b7755e3a161be07f43fad8f75
 runc version: v1.3.4-0-gd6d73eb8
 init version: de40ad0
 Security Options:
  seccomp
   Profile: builtin
  cgroupns
 Kernel Version: 6.6.87.2-microsoft-standard-WSL2
 Operating System: Docker Desktop
 OSType: linux
 Architecture: x86_64
 CPUs: 8
 Total Memory: 3.778GiB
 Name: docker-desktop
 ID: 4e63a4fe-7aaa-4125-bd46-5c260fd86254
 Docker Root Dir: /var/lib/docker
 Debug Mode: false
  File Descriptors: 84
  Goroutines: 121
  System Time: 2026-07-28T16:05:33.585266066Z
  EventsListeners: 14
 HTTP Proxy: http.docker.internal:3128
 HTTPS Proxy: http.docker.internal:3128
 No Proxy: hubproxy.docker.internal
 Labels:
  com.docker.desktop.address=npipe://\\.\pipe\docker_cli
 Experimental: false
 Insecure Registries:
  hubproxy.docker.internal:5555
  ::1/128
  127.0.0.0/8
 Live Restore Enabled: false
 Firewall Backend: iptables


``
