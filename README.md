# availability

Employee availability and time-off requests.

Part of [Shiftify](https://github.com/shiftify-rso/shiftify). See the [general spec](https://github.com/shiftify-rso/shiftify/blob/main/docs/SPEC.md).

| | |
|---|---|
| Tier | scheduling-generic |
| Owns | Availability, TimeOffRequest |
| Spec | [SPEC.md](SPEC.md) |

## What it does
Phase 2, first slice: **weekly availability**. Each employee keeps one recurring week of slots like "Monday 08:00–16:00, prefer" or "Sunday 00:00–24:00, unavailable" (`unavailable`, `prefer_not`, `prefer`). `PUT /v1/availability/me` replaces the caller's whole week and stores its `availability.changed` event in the same transaction; Debezium publishes it to the compacted Kafka topic `availability.availability.v1`. `GET /v1/availability/me` reads it back, and admins and managers read anyone's with `GET /v1/availability/employees/{id}`, or up to 100 at once with `GET /v1/availability/employees?ids=…` (what `rules` uses). The organization and the employee come from the token's `org_id` and `employee_id` claims, and row-level security limits every query to the organization. Contracts: [OpenAPI](contracts/openapi.yaml), [AsyncAPI](contracts/asyncapi.yaml), [event schema](contracts/events/availability.changed.v1.schema.json).

Stack: Java 25, Spring Boot 4, Spring MVC, JDBC (`JdbcClient`), Flyway, Spring Security (resource server). Same layout as `staff`, per feature (`weekly/`):

| Package | Holds | May use |
|---|---|---|
| `api` | controller, request/response DTOs, problem+json mapping, the token's organization and employee | `application`, `domain` |
| `application` | use cases (`AvailabilityService`), transactions, ports for storage and the outbox | `domain` |
| `domain` | `WeeklyAvailability`, `Slot` and their rules (normalizing, overlaps), domain errors | nothing else |
| `persistence` | JDBC adapters for the ports, row-level security per transaction | `application`, `domain` |

## Run and test
Needs Docker for the tests. Gradle downloads JDK 25 if it isn't installed.

```sh
./gradlew test       # PostgreSQL in a container (Testcontainers); the service over HTTP
./gradlew bootRun    # http://localhost:8080; needs a PostgreSQL database, see Configuration
```

For `bootRun`, the database user must own the `availability` database and must not be a superuser (or RLS is skipped). A role `availability_debezium` must exist, because the migration grants it access.

## Local Kubernetes
From `infra`: `make up PROFILE=all SERVICES="availability bff web"` (add `staff auth` for the full app). Tilt builds the JAR, packages it into an image and deploys [the chart](chart), which includes infra's [service database template](https://github.com/shiftify-rso/infra#service-database): the password Job, the users and database on `services-db`, the Debezium connector with the outbox event router, and the daily outbox cleanup. Tilt also registers the event schema in Apicurio.

The gateway routes `http://localhost/api/availability/v1/…` to the service and checks the JWT. In the dev realm the user `test` has an `employee_id`, so it can save a week; `admin` has none. Smoke test on a running cluster:

```sh
bash scripts/smoke-kind.sh
```

It saves a week for `test`, checks the merged result and the version, a stale `If-Match`, an admin's read, and the `availability.changed` record on Kafka.

## Configuration
| Parameter | Purpose | Default | Source |
|---|---|---|---|
| `AVAILABILITY_DB_URL` | JDBC URL of the database | `jdbc:postgresql://localhost:5432/availability` | env (chart: `services-db-rw`) |
| `AVAILABILITY_DB_USER` | Database owner user; not a superuser | `availability` | env (chart: Secret `availability-db-app`) |
| `AVAILABILITY_DB_PASSWORD` | Its password | empty | env (chart: Secret `availability-db-app`) |
| `AVAILABILITY_JWT_ISSUER_URI` | Expected `iss` of tokens | `http://localhost/auth/realms/shiftify-dev` | env (chart: `oidc.issuer`) |
| `AVAILABILITY_JWT_JWK_SET_URI` | Where to fetch the signing keys | `http://localhost/auth/realms/shiftify-dev/protocol/openid-connect/certs` | env (chart: `oidc.jwkSetUri`) |
| `spring.datasource.hikari.maximum-pool-size` | Connections per pod; the owner user has 20 over all pods (infra README → Service database) | `5` | `application.yaml` |
| `spring.datasource.hikari.connection-timeout` | How long a request waits for a connection before failing with 503 (ms) | `5000` | `application.yaml` |

Chart values: `image.repository`/`tag`/`digest`, `replicas`, `oidc.*`, `route.*`, `kafka.*` (topic and its config), `resources`, and the template's `service`, `server`, `connections`, `events`, `outboxRetention`, `images`. The JVM uses at most 75% of the container's memory limit.

## TODO
Date ranges, time-off requests, an organization time zone, metrics and tracing, ConfigMap live reload. See [SPEC.md → TODO](SPEC.md#todo).

## CI
[`.github/workflows/ci.yml`](.github/workflows/ci.yml): every PR runs `./gradlew test bootJar` (the tests start PostgreSQL with Testcontainers). On `main` and `vX.Y.Z` tags it then builds the image, stops if Trivy finds a critical vulnerability with a fix available, pushes `ghcr.io/shiftify-rso/availability:<commit sha>` (plus the version on tags), and attaches an SPDX SBOM (Syft); image and SBOM are signed with cosign (keyless, GitHub OIDC). Dependabot opens weekly grouped update PRs. Nothing deploys from CI: Argo CD will pull new `main` images (AGENTS.md → CI).

## License
[Apache-2.0](LICENSE)
