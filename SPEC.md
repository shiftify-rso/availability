# `availability` — Service Spec

## Purpose
- **Tier:** scheduling-generic (general SPEC §10)
- **Responsibility:** Employee availability and time-off requests (general SPEC §5). Phase 2, first slice: **recurring weekly availability**. Date ranges and time-off requests come next.

## Resolved open decisions
| ID | Choice | Why |
|---|---|---|
| O-db (weekly availability) | Database `availability` on `services-db` from infra's `charts/service-db`. `employee_availability` (one row per employee: version, updated_at; also the lock for concurrent saves) and `weekly_slots` (day 1–7, start and end as minutes after midnight, kind). RLS on both by `app.org_id` | Minutes make overlap checks and sorting trivial; the per-employee row serializes saves without table locks |
| O-api (weekly availability) | `GET`/`PUT /v1/availability/me` for the caller (any role whose token has `employee_id`), `GET /v1/availability/employees/{id}` and `GET /v1/availability/employees?ids=…` (up to 100, for `rules`) for admins and managers. `PUT` replaces the whole week. ETag = version, optional `If-Match` | The week is edited as a whole in the UI, so one replace is simpler than per-entry edits and needs no partial-update rules. `If-Match` keeps two tabs from overwriting each other (general SPEC §12) |
| O-events (weekly availability) | Topic `availability.availability.v1`, **compacted**, key = employee id. `availability.changed` carries the employee's complete week and its `version` | Full-state events: a replica (planned: `autoscheduler`) overwrites instead of applying changes in order, and compaction lets a new replica rebuild everyone from the topic. `rules` keeps no replica; it reads the weeks it needs with the batch read |
| Times | Local wall-clock "HH:MM", `end` exclusive, "24:00" = end of day. No time zone yet: an organization's time zone is not modeled | Matches how people state availability ("Mondays 8 to 4") |

## Owned data
- `employee_availability`: `(org_id, employee_id)` primary key, `version` (≥ 0), `updated_at`.
- `weekly_slots`: `(org_id, employee_id, day_of_week, start_minute)` primary key, `end_minute`, `kind` in `unavailable`/`prefer_not`/`prefer`; checks keep times in 0–1440 and `start < end`.
- `outbox`: as in the template (no RLS).

A week is stored normalized: sorted by day and start, touching slots of the same kind merged, and no overlaps within a day. So saving the same week twice changes nothing and emits no event. availability doesn't check that the employee exists in `staff`; it keys everything by the token's `employee_id`.

## API
- Contract: [`contracts/openapi.yaml`](contracts/openapi.yaml), with every error code.

| Method | Path | Roles | Purpose |
|---|---|---|---|
| `GET` | `/v1/availability/me` | admin, manager, employee (token needs `employee_id`) | The caller's week; version 0 and no slots if never set |
| `PUT` | `/v1/availability/me` | same | Replace the caller's week; optional `If-Match: "<version>"`, 412 `STALE_VERSION` if it's old |
| `GET` | `/v1/availability/employees/{id}` | admin, manager | An employee's week in the caller's organization |
| `GET` | `/v1/availability/employees?ids=…` | admin, manager | Up to 100 employees' weeks in one call, in the given order (used by `rules` to validate a schedule) |

## Events
| Direction | Event | Schema (Apicurio ID) | Notes |
|---|---|---|---|
| produces | `availability.changed` | `default/availability.availability.changed.v1`. [JSON Schema](contracts/events/availability.changed.v1.schema.json) | The complete week after the change. At least once, in order per employee (one partition, keyed by employee). Consumers deduplicate by `event_id` and ignore a `version` not above theirs. [AsyncAPI](contracts/asyncapi.yaml) |

## Dependencies
| Needs | From | Mechanism (sync call / replica) | Protocol |
|---|---|---|---|
| Token signature and issuer | Keycloak | Cached signing keys (JWKS) | OIDC / JWT |
| The caller's employee id | `auth` (claim mapping) | `employee_id` claim in the token | JWT |
| Storage | `services-db`, database `availability` | Transaction | JDBC |
| Publishing events | Kafka Connect (Debezium) | Reads the outbox through logical replication | Kafka |

## Failure behaviour
- **Database down:** requests fail fast with 503 and readiness turns false. A retried `PUT` is safe: it replaces the whole week.
- **Kafka or Connect down:** saves still succeed; events wait in the outbox and are published in order once Connect is back (infra README → Lost replication slot).
- **Keycloak down:** tokens keep validating with the cached keys.
- **Concurrent saves** for one employee take turns on the employee's row lock; with `If-Match` the second gets 412 instead of overwriting.

## Config & secrets
Listed in the [README](README.md#configuration). Secret: `availability-db-app` (generated in the cluster by the chart's password Job). Dev and prod differ in the image, the issuer and the replicas.

## Acceptance tests
- General SPEC §15, Availability & time off: this slice provides the weekly availability that `rules` enforces when it validates a schedule (`unavailable` hard, `prefer_not` soft), and `autoscheduler` will.
- `./gradlew test` starts PostgreSQL with Testcontainers and calls the service over HTTP as the non-superuser owner: empty week at version 0, normalization, the event in the same transaction, no-op saves, `If-Match`, concurrent saves, validation codes with the slot's field, manager access and tenant isolation, roles and claims, the batch read (order, duplicates, other organizations, roles, invalid ids), RLS and Debezium grants. Unit tests cover the week's rules.
- [`scripts/smoke-kind.sh`](scripts/smoke-kind.sh) on kind: as the dev user `test`, save a week through Envoy, check the merge and the version, a stale `If-Match`, an admin's read, and the `availability.changed` record on Kafka.

## TODO
- Date-range availability, time-off requests with manager approval (`timeoff.approved|rejected`).
- An organization time zone.
- Metrics and tracing, ConfigMap live reload.
