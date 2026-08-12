# Job Portal — Microservices Backend

A job portal backend re-architected from a monolith into six independently
deployable Spring Boot services, communicating over REST and Kafka, fronted
by a JWT-secured API Gateway, backed by Redis caching, and observed with
Prometheus + Grafana.

## Architecture

```
                                   ┌─────────────────┐
                                   │  Eureka Server   │  (service registry)
                                   │     :8761        │
                                   └────────▲─────────┘
                                            │ register / discover
                    ┌───────────────────────┼───────────────────────┐
                    │                       │                       │
        ┌───────────▼──────────┐  ┌─────────▼─────────┐  ┌──────────▼─────────┐
Client ─▶│     API Gateway      │  │   Auth Service     │  │    Job Service      │
        │        :8080          │  │      :8081          │  │       :8082          │
        │ JWT validation         │  │ register / login    │  │ CRUD + Redis cache   │
        │ role-based routing     │  │ issues JWTs          │  │ publishes job-events │
        └───────────┬───────────┘  └──────────────────────┘  └──────────┬───────────┘
                    │                                                     │ REST (Feign)
                    │              ┌──────────────────────┐               │
                    ├─────────────▶│ Application Service   │◀──────────────┘
                    │              │        :8083            │
                    │              │ validates job via Feign  │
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

Infra: PostgreSQL (one DB per service) · Kafka/Zookeeper · Redis · Prometheus · Grafana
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
| `eureka-server` | 8761 | Service discovery registry |
| `api-gateway` | 8080 | Single entry point, JWT auth, RBAC, dynamic routing |
| `auth-service` | 8081 | Registration, login, JWT issuance |
| `job-service` | 8082 | Job CRUD, Redis-cached listings, publishes job events |
| `application-service` | 8083 | Job applications, Feign call to job-service, publishes application events |
| `notification-service` | 8084 | Kafka consumer, persists & serves notifications |

## Tech stack

Java 17 · Spring Boot 3.2 · Spring Cloud 2023.0 (Gateway, Eureka, OpenFeign,
LoadBalancer) · Spring Security · Spring Data JPA · PostgreSQL · Redis ·
Apache Kafka · JJWT · Micrometer + Prometheus · Grafana · Docker Compose ·
Maven (multi-module reactor)

## Running locally

Requires Docker + Docker Compose. The first build downloads Maven
dependencies inside the containers, so it needs internet access and will
take a few minutes.

```bash
docker compose up --build
```

This starts, in order: Postgres (with 4 databases auto-created), Zookeeper,
Kafka, Redis, Eureka, the API Gateway, all four business services, and
Prometheus + Grafana.

Once healthy:
- API Gateway: http://localhost:8080
- Eureka dashboard: http://localhost:8761
- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000 (`admin` / `admin`) — a "Job Portal - Services Overview" dashboard is pre-provisioned.

To run a single service locally (outside Docker) for development, start
Postgres/Kafka/Redis/Eureka via `docker compose up postgres kafka zookeeper redis eureka-server`,
then run the service's `main()` from your IDE — every service reads its
infra hosts from environment variables with `localhost` defaults.

## API reference (via the gateway, `http://localhost:8080`)

### Auth (public)
```
POST /api/auth/register   { fullName, email, password, role: JOB_SEEKER|EMPLOYER|ADMIN }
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
  parses the token; downstream services trust `X-User-*` headers. This
  keeps services simple but means the gateway is a hard trust boundary — in
  production the internal network between gateway and services should be
  locked down (e.g. a service mesh or network policy) so those headers can't
  be spoofed by calling a service directly.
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
- **Not included, worth adding for production:** a shared `common-events`
  library instead of duplicated DTOs, Resilience4j circuit breakers around
  the Feign call, a dead-letter topic for poison Kafka messages, refresh
  tokens / token revocation, and centralized log aggregation (ELK) alongside
  the existing Prometheus/Grafana metrics.

## Project layout

```
job-portal-microservices/
├── pom.xml                      # parent Maven reactor
├── docker-compose.yml
├── eureka-server/
├── api-gateway/
├── auth-service/
├── job-service/
├── application-service/
├── notification-service/
└── infra/
    ├── postgres/init.sql
    ├── prometheus/prometheus.yml
    └── grafana/provisioning/
```
