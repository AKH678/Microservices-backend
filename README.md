# Job Portal — Microservices Backend

A job portal backend decomposed from a monolith into independently deployable
Spring Boot services (Auth, Job, Application, Notification) that talk over REST
and Kafka, sit behind a JWT-secured API Gateway with Eureka service discovery,
store data in MySQL (one database per service), cache in Redis, take their
configuration from a Spring Cloud Config Server, survive downstream failures
with Resilience4j circuit breakers, and are monitored with Prometheus + Grafana.
Every push is built and tested by GitHub Actions, which also publishes Docker
images to GitHub Container Registry.

## Architecture

```
   ┌──────────────────┐            ┌─────────────────┐
   │  Config Server    │  config    │  Eureka Server   │  (service registry)
   │      :8888        │──────────▶ │     :8761        │
   │ config-repo/*.yml │ (all svcs) └────────▲─────────┘
   └──────────────────┘
                                            │ register / discover
                    ┌───────────────────────┼───────────────────────┐
                    │                       │                       │
        ┌───────────▼──────────┐  ┌─────────▼─────────┐  ┌──────────▼─────────┐
Client ─▶│     API Gateway      │  │   Auth Service     │  │    Job Service      │
        │        :8080          │  │      :8081          │  │       :8082          │
        │ JWT validation         │  │ register / login    │  │ CRUD + Redis cache   │
        │ RBAC + circuit breakers│  │ issues JWTs          │  │ publishes job-events │
        └───────────┬───────────┘  └──────────────────────┘  └──────────┬───────────┘
                    │                                                     │ REST (Feign)
                    │              ┌──────────────────────┐               │
                    ├─────────────▶│ Application Service   │◀──────────────┘
                    │              │        :8083            │
                    │              │ validates job via Feign  │
                    │              │ + Resilience4j breaker   │
                    │              │ publishes application-   │
                    │              │ events                    │
                    │              └───────────┬──────────────┘
                    │                          │ Kafka
                    │              ┌───────────▼──────────────┐
                    └─────────────▶│  Notification Service     │
                                   │        :8084                │
                                   │ consumes job-events &        │
                                   │ application-events, persists │
                                   │ per-user notifications        │
                                   └──────────────────────────────┘

Infra: MySQL 8 (one DB per service, Flyway migrations) · Kafka/Zookeeper · Redis · Prometheus · Grafana
```

**Request flow:** every client request enters through the API Gateway. The
gateway validates the caller's JWT once, enforces coarse role checks (e.g.
only `EMPLOYER`/`ADMIN` may `POST /api/jobs`), then forwards the request with
trusted `X-User-Id` / `X-User-Email` / `X-User-Role` headers (and no raw
token) to the target service, resolved dynamically through Eureka. Downstream
services never re-parse the JWT — they trust the gateway-injected headers and
turn them into a local Spring Security context for `@PreAuthorize` checks and
resource-ownership validation.

**Event flow:** posting a job or submitting/updating an application
publishes a domain event to Kafka (`job-events`, `application-events`). The
Notification Service consumes both topics asynchronously and writes
per-recipient notifications, fully decoupled from the services that
triggered them — job/application creation never blocks on notification
delivery.

## Services

| Service | Port | Responsibility |
|---|---|---|
| `config-server` | 8888 | Centralised configuration (Spring Cloud Config) |
| `eureka-server` | 8761 | Service discovery registry |
| `api-gateway` | 8080 | Single entry point, JWT auth, RBAC, dynamic routing, per-route circuit breakers, CORS |
| `auth-service` | 8081 | Registration, login, JWT issuance |
| `job-service` | 8082 | Job CRUD, Redis-cached listings, publishes job events |
| `application-service` | 8083 | Job applications, Feign call to job-service behind a circuit breaker + retry, publishes application events |
| `notification-service` | 8084 | Kafka consumer with retries and dead-letter topics, persists & serves notifications |

## Tech stack

Java 17 · Spring Boot 3.2 · Spring Cloud 2023.0 (Gateway, Eureka, Config Server,
OpenFeign, LoadBalancer, CircuitBreaker) · Resilience4j · Spring Security ·
Spring Data JPA · MySQL 8 · Flyway · Redis · Apache Kafka · JJWT ·
Micrometer + Prometheus · Grafana · Docker Compose · GitHub Actions ·
Maven (multi-module reactor) · JUnit 5 + Mockito

## Running locally

Requires Docker + Docker Compose. The first build downloads Maven
dependencies inside the containers, so it needs internet access and will
take a few minutes.

```bash
docker compose up --build
```

This starts, in order: MySQL (4 databases created by `infra/mysql/init.sql`),
Zookeeper, Kafka, Redis, the Config Server, Eureka, the API Gateway, all four
business services (each runs its Flyway migrations on startup), and
Prometheus + Grafana.

To start the React frontend too (it lives in the sibling `../frontend` folder):

```bash
docker compose --profile frontend up --build    # app on http://localhost:5173
```

Secrets have development defaults. To change them, copy `.env.example` to
`.env` and edit it; Docker Compose reads `.env` automatically.

Once healthy:
- API Gateway: http://localhost:8080
- Config Server: http://localhost:8888/job-service/default (shows the config a service receives)
- Eureka dashboard: http://localhost:8761
- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 (`admin` / `admin`) — a "Job Portal - Services Overview" dashboard is pre-provisioned.

To run a single service locally (outside Docker) for development, start the
infrastructure with `docker compose up mysql kafka zookeeper redis config-server eureka-server`,
then run the service's `main()` from your IDE. Every service fetches its
configuration from `http://localhost:8888` and its infra hosts default to `localhost`.

Run the unit tests with `mvn verify`.

## Centralised configuration (Spring Cloud Config)

Each service keeps only its name, port and the Config Server address in its own
`application.yml`. Everything else is served by `config-server` from the
top-level `config-repo/` folder:

| File | Applies to |
|---|---|
| `config-repo/application.yml` | every service (Eureka, actuator/metrics, JPA, Flyway, Kafka, MySQL defaults) |
| `config-repo/<service-name>.yml` | that service only (datasource, routes, Resilience4j, cache TTL, ...) |

Secrets are not stored in the config files: values such as `${JWT_SECRET}` are
resolved by each service from its environment variables. Services start with
`fail-fast` and retry until the Config Server is up.

To change configuration, edit a file in `config-repo/` and restart the service
(or `POST /actuator/refresh` on it for `@RefreshScope` beans). In production,
point the Config Server at a Git repository instead of a folder:
`CONFIG_PROFILE=git SPRING_CLOUD_CONFIG_SERVER_GIT_URI=https://github.com/<you>/<config-repo>.git`.

## Fault tolerance (Resilience4j)

**Service-to-service (application-service → job-service).** Applying for a job
needs a synchronous Feign call to check that the job exists and is open.
`JobServiceGateway` wraps that call:

```
Retry (3 attempts, exponential backoff 300 ms → 600 ms)
  └─ CircuitBreaker "jobService" (last 10 calls; opens at ≥ 50% failures or ≥ 80% slow calls > 2 s)
       └─ Feign GET /api/jobs/{id}   (connect timeout 2 s, read timeout 2 s)
```

- Timeouts, connection errors and 5xx responses are retried and counted as failures.
- 4xx responses (for example 404 "job not found") are passed straight back to the
  caller: they are not retried and do not count against job-service's health.
- When the circuit is **OPEN**, calls fail immediately with
  `503 Job service is temporarily unavailable` for 15 s, instead of tying up
  threads waiting on a sick service. Then 3 trial calls (**HALF_OPEN**) decide
  whether to close it again.
- State is visible at `GET :8083/actuator/circuitbreakers`, in `/actuator/health`,
  and on the Grafana dashboard.

**At the edge (API Gateway).** Every route has its own circuit breaker
(`authService`, `jobService`, `applicationService`, `notificationService`) and a
10 s time limit. If a service is down, slow or has no registered instance, the
client gets a fast, consistent `503` JSON body from `FallbackController` instead
of a hanging request or a raw gateway error.

**Kafka consumers.** notification-service retries a failed record twice, 1 s
apart, then publishes it to `<topic>.DLT` (`job-events.DLT`,
`application-events.DLT`) so a bad message never blocks the partition and is
never silently lost.

## Database (MySQL + Flyway)

Each service owns one MySQL database (`auth_db`, `job_db`, `application_db`,
`notification_db`); there are no cross-database joins or foreign keys. Schemas
are versioned SQL migrations in `<service>/src/main/resources/db/migration`,
applied by Flyway on startup (Hibernate `ddl-auto` is `none`). Indexes match
the query patterns, for example `(status, created_at)` on `jobs` for the open
jobs listing and a unique `(job_id, applicant_id)` key that enforces one
application per job per applicant.

To change a schema, add a new file such as `V2__add_job_category.sql`; never
edit a migration that has already run.

## CI/CD (GitHub Actions)

`.github/workflows/ci-cd.yml` runs on every push and pull request to `main`:

1. **Build and test**: `mvn verify` compiles every module and runs the unit
   tests; test reports are uploaded as a build artifact; `docker-compose.yml`
   is validated.
2. **Docker images**: each service's image is built in parallel. On pushes to
   `main` the images are published to GitHub Container Registry as
   `ghcr.io/<owner>/job-portal-<service>:latest` and `:<commit-sha>`. Pull
   requests only check that the images build.

Deployment to a server is not included because it depends on where you host
the services; a deploy job can pull these images on the target machine.

## API reference (via the gateway, `http://localhost:8080`)

### Auth (public)
```
POST /api/auth/register   { fullName, email, password, role: JOB_SEEKER|EMPLOYER }
                          (ADMIN cannot self-register; set ADMIN_EMAIL / ADMIN_PASSWORD to create one at startup)
POST /api/auth/login      { email, password }                 -> { token, userId, role, ... }
GET  /api/auth/me         (Bearer token)
```

### Jobs
```
GET    /api/jobs                 (public)  list open jobs (Redis-cached)
GET    /api/jobs/{id}            (public)
GET    /api/jobs/employer/{id}   (public)
POST   /api/jobs                 (EMPLOYER, ADMIN)
PUT    /api/jobs/{id}             (owner or ADMIN)
PATCH  /api/jobs/{id}/close       (owner or ADMIN)
DELETE /api/jobs/{id}             (owner or ADMIN)
```

### Applications
```
POST /api/applications             (JOB_SEEKER)   { jobId, resumeUrl, coverLetter }
GET  /api/applications/my          (authenticated)
GET  /api/applications/job/{jobId} (owning EMPLOYER or ADMIN)
PUT  /api/applications/{id}/status (owning EMPLOYER or ADMIN)  { status: UNDER_REVIEW|ACCEPTED|REJECTED }
```

### Notifications
```
GET /api/notifications          (authenticated) list caller's notifications
PUT /api/notifications/{id}/read (authenticated)
```

## Sample end-to-end flow

```bash
# 1. Register an employer
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' -d '{
  "fullName":"Priya Employer","email":"employer@acme.com","password":"secret123","role":"EMPLOYER"
}' | tee /tmp/employer.json

EMP_TOKEN=$(jq -r .token /tmp/employer.json)

# 2. Post a job
curl -s -X POST localhost:8080/api/jobs -H "Authorization: Bearer $EMP_TOKEN" -H 'Content-Type: application/json' -d '{
  "title":"Backend Engineer","company":"Acme","location":"Remote",
  "employmentType":"FULL_TIME","minSalary":90000,"maxSalary":120000,"skills":["Java","Spring Boot"]
}' | tee /tmp/job.json

JOB_ID=$(jq -r .id /tmp/job.json)

# 3. Register + login a job seeker
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' -d '{
  "fullName":"Amit Seeker","email":"seeker@example.com","password":"secret123","role":"JOB_SEEKER"
}' | tee /tmp/seeker.json

SEEKER_TOKEN=$(jq -r .token /tmp/seeker.json)

# 4. Apply
curl -s -X POST localhost:8080/api/applications -H "Authorization: Bearer $SEEKER_TOKEN" -H 'Content-Type: application/json' -d "{
  \"jobId\":$JOB_ID,\"resumeUrl\":\"https://example.com/resume.pdf\",\"coverLetter\":\"I'd love to join!\"
}"

# 5. A few seconds later, the employer sees an in-app notification
curl -s localhost:8080/api/notifications -H "Authorization: Bearer $EMP_TOKEN"
```

## Design notes & trade-offs

- **JWT validated once, at the edge.** The gateway is the only place that
  parses the token; downstream services trust `X-User-*` headers. The gateway
  strips any `X-User-*` headers a client sends before setting its own, so they
  cannot be spoofed through the gateway. The gateway is still a hard trust
  boundary: in production the internal network between gateway and services
  should be locked down (for example with network policies or a service mesh)
  so nobody can call a service directly with forged headers.
- **Database-per-service.** Each service owns its schema; there are no
  cross-service joins. `application-service` denormalizes `jobTitle` and
  `employerId` onto each application at submission time so it doesn't need a
  synchronous call to render most views.
- **REST vs. Kafka.** Application submission uses a synchronous Feign call
  to `job-service` for validation (the caller needs an immediate 404/400 if
  the job doesn't exist or is closed), then an asynchronous Kafka event for
  everything that isn't on the critical path (notifying the employer).
- **Cross-service event typing.** Producers tag Kafka messages with a short
  logical type id (`jobEvent`, `applicationEvent`) via
  `JsonSerializer.TYPE_MAPPINGS` instead of their own fully-qualified class
  name, so `notification-service` — which keeps its own local copy of the
  event DTOs rather than depending on a shared JAR — can deserialize both
  without coupling to producer-internal package names.
- **Events after commit.** job-service sends Kafka events only after the
  database transaction commits, so consumers never hear about a job that was
  rolled back. (A transactional outbox would also cover a crash between commit
  and send.)
- **Typed Redis cache.** Each cache has a serializer bound to its exact type
  (`JobResponse`, `List<JobResponse>`), so cached records deserialize correctly
  and no polymorphic type information is trusted from Redis.
- **Not included, worth adding for production:** a shared `common-events`
  library instead of duplicated DTOs, a transactional outbox, idempotent
  Kafka consumers (dedupe on an event id), refresh tokens / token revocation,
  pagination on list endpoints, integration tests with Testcontainers, and
  centralised log aggregation (ELK) alongside the Prometheus/Grafana metrics.

## Project layout

```
job-portal-microservices/
├── pom.xml                      # parent Maven reactor
├── docker-compose.yml
├── .github/workflows/ci-cd.yml  # CI/CD pipeline
├── config-repo/                 # centralised configuration served by config-server
├── config-server/
├── eureka-server/
├── api-gateway/
├── auth-service/
├── job-service/
├── application-service/
├── notification-service/
└── infra/
    ├── mysql/init.sql
    ├── prometheus/prometheus.yml
    └── grafana/provisioning/
```
