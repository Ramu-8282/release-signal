# Release Signal

Release Signal is a Java dashboard for verifying a deployment. It reads version, Git commit, and build number from the packaged artifact and shows the health response from the running service. The release identity travels inside the JAR, so the same artifact can be checked before and after it is placed in a container.

## Run locally

Prerequisites are Java 21 JDK, Maven, Bash, and curl.

```bash
mvn -B clean package
bash scripts/smoke-test.sh
java -jar target/release-signal.jar
```

Open <http://localhost:8081>. Use **Refresh checks** to fetch the current responses. The smoke script launches temporary processes on loopback and stops them on exit.

| Endpoint | Expected result |
|---|---|
| `/` | Dashboard showing the health status and running artifact |
| `/health` | HTTP 200 with `UP`, or HTTP 503 during a controlled lab failure |
| `/version` | JSON containing the artifact version, source commit, and build number |

## Build a traceable release

After making a Git commit, pass its SHA and a build number into Maven. The smoke test compares the SHA from the running JAR with the expected value.

```bash
commit="$(git rev-parse HEAD)"
mvn -B clean package "-Drelease.commit=$commit" -Drelease.build=local-1
bash scripts/smoke-test.sh target/release-signal.jar "$commit"
```

The initial source files target Java 21. On Amazon Linux 2023, the tool packages are `java-21-amazon-corretto-devel` and `maven-amazon-corretto21`.

### Run the packaged artifact in Docker

Build the JAR first. The Dockerfile copies that exact JAR into the image.

```bash
docker build -t release-signal:local .
docker run --rm -p 127.0.0.1:8081:8081 release-signal:local
```

The Java server listens on loopback by default. The image binds the app inside the container to `0.0.0.0`, and the Docker command above publishes it only on the host's loopback interface. Stop a running local instance before using the same host port.

### Rehearse a failed health check

With the regular instance stopped, start a process with the lab failure flag and verify its response from another terminal.

```bash
APP_FORCE_UNHEALTHY=true java -jar target/release-signal.jar
```

```bash
curl -i http://127.0.0.1:8081/health
curl -fsS http://127.0.0.1:8081/version
```

During this drill, health returns HTTP 503 and version information remains available. Use the same check on the EC2 lab release later and record the actual recovery time after restoring a healthy image.

## Delivery roadmap

The diagram shows the planned AWS workflow. Add real build and deployment evidence as each checkpoint passes.

```mermaid
flowchart LR
    source["GitHub commit"] --> build["Jenkins build and smoke test"]
    build --> gate["SonarQube quality gate"]
    gate --> registry["Versioned Docker image in ECR"]
    registry --> deploy["EC2 health and version checks"]
```

| Checkpoint | Evidence to capture |
|---|---|
| Git and application | A commit on `main`, the dashboard, and passing smoke test output |
| Jenkins CI | Build number, matching commit, and checkout, package, and smoke-test results |
| Quality gate and Docker | SonarQube gate result and the image built from the tested JAR |
| ECR and EC2 | Image tag and digest, followed by the running release's `/version` and `/health` responses |
| Rollback drill | Failed candidate check, restored digest and commit, and measured recovery time |

## Troubleshooting

- **Port already in use.** Run the app with `PORT=8082 java -jar target/release-signal.jar` and update the port in your browser and curl commands.
- **Commit shows local.** Pass `-Drelease.commit` before packaging and restart from the rebuilt JAR.
- **Java compiler missing.** Install the Java 21 JDK and check the Java version reported by `mvn -version`.

Documentation structure reference · [Israr Ahemad Khan’s deployment walkthrough](https://github.com/israrakhan/End-to-End-DevOps-Deployment-Pipeline)
