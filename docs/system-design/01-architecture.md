# 01 — Architecture

## 1. Architectural style

- **Client–server, single-page application + monolithic REST backend.**
- The backend is **one Spring Boot application** (a modular monolith). It is both the Kafka **producer** (via a transactional outbox) and the Kafka **consumer** (two consumer groups).
- The backend is **stateless for API calls** (JWT in the `Authorization` header). An HTTP session is only created during the Google OAuth2 handshake.
- PostgreSQL is the **system of record**. Redis is a **read-through cache** for one computation (the monthly summary). Kafka carries **domain events** (`expense-events`: expense CREATED / UPDATED / DELETED).

## 2. Runtime components and ports

| Component | Runs as | Port | Defined in |
|---|---|---|---|
| React SPA (dev server) | `npm run dev` (Vite) | 5173 | `frontend/` |
| Spring Boot backend | `./mvnw spring-boot:run` or Docker image | 8080 | `Dockerfile`, `pom.xml` |
| PostgreSQL | Hosted on **Supabase** (session pooler connection) | from `DB_URL` | `application.properties` |
| Redis | **not in compose**; started with `docker run ... redis:latest` | 6379 (`localhost`) | `application.properties` |
| Kafka (KRaft, single node) | Docker Compose `kafka` | 9092 (client), 9093 (controller) | `compose.yaml` |
| Prometheus | Docker Compose `prometheus` | 9090 | `compose.yaml`, `prometheus.yml` |
| Grafana | Docker Compose `grafana` | 3000 | `compose.yaml` |
| Google OAuth2 | External SaaS | — | `application.properties` |

```mermaid
flowchart TB
    subgraph Host["Developer machine (localhost)"]
        direction TB
        Vite["Vite dev server :5173<br/>React SPA"]
        Boot["Spring Boot :8080"]
        Redis[("Redis :6379<br/>(docker run, outside compose)")]

        subgraph Compose["docker compose (compose.yaml)"]
            Kafka["expense-kafka :9092"]
            Prom["expense-prometheus :9090"]
            Graf["expense-grafana :3000"]
        end
    end
    Google["accounts.google.com"]
    PG[("Supabase PostgreSQL<br/>(cloud, session pooler)")]

    Vite -- "REST /api/**" --> Boot
    Boot -- JDBC --> PG
    Boot -- RESP --> Redis
    Boot -- "produce/consume" --> Kafka
    Prom -- "scrape host.docker.internal:8080<br/>/actuator/prometheus every 15s" --> Boot
    Graf -- query --> Prom
    Boot <-- OAuth2 --> Google
```

## 3. Backend layered architecture

```mermaid
flowchart TB
    F["Security Filter Chain<br/>JwtAuthenticationFilter / OAuth2 login"]
    C["Controllers<br/>AuthController · CategoryController · ExpenseController"]
    D["DTOs + Bean Validation<br/>(@Valid on request bodies)"]
    S["Services<br/>AuthService · CategoryService · ExpenseService<br/>JwtService · MonthlySummaryCacheService"]
    R["Repositories (Spring Data JPA)<br/>UserRepository · CategoryRepository · ExpenseRepository<br/>+ ExpenseSpecification"]
    E["Entities<br/>User · Category · Expense"]
    DB[(PostgreSQL)]
    EV["Spring ApplicationEvents<br/>(@TransactionalEventListener AFTER_COMMIT)"]
    CACHE[(Redis cache 'monthlySummary')]
    K[[Kafka 'expense-events' + '.DLT']]
    OB[(outbox_events table)]
    X["GlobalExceptionHandler<br/>(@RestControllerAdvice)"]

    F --> C --> S --> R --> E --> DB
    C -.uses.-> D
    S -- publishEvent --> EV
    EV -- evict --> CACHE
    S -- "same transaction" --> OB
    OB -- "OutboxPublisher" --> K
    K -- "budget-alert-service" --> S
    S <--> CACHE
    C -. exceptions .-> X
```

**Responsibilities by layer**

| Layer | Responsibility | Notes |
|---|---|---|
| Filter | Authenticate each request from a Bearer JWT; run Google OAuth2 login | `config/SecurityConfig`, `security/*` |
| Controller | HTTP mapping, status codes, `@Valid` | No business logic |
| Service | Business rules, ownership checks, transactions, event publishing | Reads the current user from `SecurityContextHolder` |
| Repository | Data access, derived queries, JPQL aggregates, Specifications | |
| Event listeners | Cache eviction **after the DB transaction commits** | Prevents evicting for rolled-back data |
| Exception handler | Maps exceptions to a uniform JSON error body | 400 / 404 / 409 / 500 |

## 4. Key design decisions found in the code

| Decision | Where | Why it matters |
|---|---|---|
| Ownership via `Expense → Category → User` (expense has no direct `user_id`) | `entity/*`, `ExpenseSpecification.belongsToUser` | All expense queries join through category to filter by user |
| Ownership checked **before** the cache lookup | `CategoryService.getMonthlySummary` | Cache key has no user in it; the check stops user A from reading user B's cached summary |
| Cached logic lives in a **separate bean** (`MonthlySummaryCacheService`) | `service/` | Spring's `@Cacheable` proxy is not applied to self-calls, so it has to be a separate bean |
| Cache eviction runs `AFTER_COMMIT` | `event/*Listener` | Cache is not evicted if the transaction rolls back |
| Kafka events go through a **transactional outbox** | `service/OutboxService`, `messaging/outbox/OutboxPublisher` | The event row commits with the business row, so a crash can never lose an event |
| Kafka message key = `categoryId`, one topic for CREATED/UPDATED/DELETED | `OutboxService`, `messaging/KafkaTopics` | All events for a category go to the same partition, so they are consumed in order |
| Idempotent consumer + dead-letter topic | `service/BudgetAlertService`, `config/KafkaConfig` | Duplicates are skipped; failing messages are retried, then parked in `expense-events.DLT` |
| Dynamic filtering with JPA Specifications | `specification/ExpenseSpecification` | Optional filters can be combined without writing one query per combination |
| Monetary values as `BigDecimal` | DTOs/entities | Avoids floating-point rounding in money arithmetic |

## 5. Main request flow (authenticated API call)

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser (React)
    participant AX as Axios (api.ts)
    participant JF as JwtAuthenticationFilter
    participant CT as Controller
    participant SV as Service
    participant DB as PostgreSQL

    B->>AX: call service fn (e.g. getCategories)
    AX->>AX: read token from localStorage<br/>add "Authorization: Bearer <jwt>"
    AX->>JF: GET http://localhost:8080/api/categories
    JF->>JF: verify signature, extract subject (username)
    JF->>DB: load user by username
    JF->>JF: set SecurityContext
    JF->>CT: continue chain
    CT->>SV: getAllCategories()
    SV->>DB: find user by username (from SecurityContext)
    SV->>DB: SELECT categories WHERE user_id = ?
    SV-->>CT: List<CategoryResponse>
    CT-->>B: 200 JSON
```
