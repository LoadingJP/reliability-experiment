# Environment Summary

Run ID: pilot-v1-20260728-093751
Branch: feature/pilot-execution
Commit: 3cd2a9ac40a40612e78bab944f0d959b6910392b
OS: Microsoft Windows 11 Home 10.0.26200 64-bit
CPU: Intel(R) Core(TM) i5-8250U CPU @ 1.60GHz
Logical processors: 8
Total visible memory bytes: 8490553344
Free physical memory bytes at audit capture: 985456640

Java version:
``text
openjdk version "21.0.1" 2023-10-17
OpenJDK Runtime Environment (build 21.0.1+12-29)
OpenJDK 64-Bit Server VM (build 21.0.1+12-29, mixed mode, sharing)
``

Maven version:
``text
Apache Maven 3.9.16 (2bdd9fddda4b155ebf8000e807eb73fd829a51d5)
Maven home: C:\Program Files\apache-maven-3.9.16
Java version: 21.0.1, vendor: Oracle Corporation, runtime: C:\Program Files\jdk-21.0.1
Default locale: en_US, platform encoding: UTF-8
OS name: "windows 11", version: "10.0", arch: "amd64", family: "windows"
``

Docker version: Docker version 29.2.0, build 0b9d198
Docker Compose version: Docker Compose version v5.0.2
Docker CLI PATH note: plain docker was not initially found; PATH was prepended with C:\Program Files\Docker\Docker\resources\bin for Docker commands.

Docker image IDs:
``text
[reliability-runtime/fraud-service:local] sha256:fea9c4fbf174dd1f7f5e373664f589b2e69712ee2fdf8bcc7e91bf048b336630
[reliability-runtime/payment-service:local] sha256:865dec4548e472006c03339702dc1685957f221b51461c035a72bd8cfdf3b1c0
[reliability-runtime/event-consumer:local] sha256:5fac394bbe84de959ce005c34788fd809b08dbf9dc9bf7f5ed884e9e4a881de0
[confluentinc/cp-kafka:7.6.1] sha256:620734d9fc0bb1f9886932e5baf33806074469f40e3fe246a3fdbb59309535fa
``

Docker container IDs after pilot:
``text
NAMES                         CONTAINER ID   IMAGE                                       STATUS
reliability-event-consumer    9e6f56b92e97   reliability-runtime/event-consumer:local    Up 16 minutes (healthy)
reliability-payment-service   a3c1bfe941d0   reliability-runtime/payment-service:local   Up 16 minutes (healthy)
reliability-kafka             69957c031b71   confluentinc/cp-kafka:7.6.1                 Up 17 minutes (healthy)
reliability-fraud-service     ba90bcad12c2   reliability-runtime/fraud-service:local     Up 17 minutes (healthy)
``
