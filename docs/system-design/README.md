# Expense Tracker — System Design

This folder describes **what the Expense Tracker does today and how it is built**, based on the code in this repository (backend `src/`, frontend `frontend/`, and the Docker / Prometheus config at the repo root).

> These docs describe the code as it is. Where the code and the top-level `README.md` disagree, these docs follow the code, and the difference is listed in [10-known-gaps.md](10-known-gaps.md).

---

## What the project is

A full-stack, multi-user **personal expense tracker**:

- A user registers (username + password) or signs in with Google.
- The user creates **categories** (e.g. Food, Rent), each with a **monthly budget limit**.
- The user records **expenses** (amount, date, description) against a category.
- For any category and month, the system calculates the **monthly total** and flags whether the budget was **exceeded**.
- A **dashboard** shows the current month's spend vs. budget, a 12-month spending bar chart, the budget status of each category, and a few expenses.

Each user sees only their own categories and expenses: every query is scoped to the logged-in user.

## Tech at a glance

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS 4, React Router 7, Axios, Recharts |
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, Cache, Actuator), Lombok |
| Auth | JWT (jjwt 0.12.6, HMAC) + Google OAuth2 login (Spring Security OAuth2 Client), BCrypt passwords |
| Database | PostgreSQL hosted on **Supabase** (via Spring Data JPA / Hibernate, schema auto-managed with `ddl-auto=update`) |
| Cache | Redis (Spring Cache, 10-minute TTL, JSON serialization) |
| Messaging | Apache Kafka 4.1 (KRaft mode, no ZooKeeper), Spring Kafka |
| Scheduling | Spring `@Scheduled` (daily cron) |
| API docs | springdoc-openapi (Swagger UI) |
| Observability | Spring Boot Actuator + Micrometer Prometheus registry → Prometheus → Grafana |
| Packaging | Multi-stage Dockerfile (backend), Docker Compose (Kafka, Prometheus, Grafana) |

## High-level picture

```mermaid
flowchart LR
    User((User / Browser))

    subgraph FE["Frontend — React SPA (Vite, :5173)"]
        UI[Pages: Login, Register,<br/>Dashboard, Expenses, Categories]
    end

    subgraph BE["Backend — Spring Boot (:8080)"]
        API[REST Controllers<br/>/api/**]
        SVC[Services]
        SEC[Security<br/>JWT filter + OAuth2]
    end

    PG[(Supabase PostgreSQL)]
    RD[(Redis<br/>cache)]
    KF[[Kafka<br/>topic: expense-events]]
    GG[Google OAuth2]
    PR[Prometheus :9090]
    GF[Grafana :3000]

    User --> UI
    UI -- "HTTPS/JSON + Bearer JWT" --> API
    User -. "Google sign-in redirect" .-> SEC
    SEC <--> GG
    API --> SVC
    SVC --> PG
    SVC <--> RD
    SVC -- "outbox publish" --> KF
    KF -- consume --> SVC
    PR -- "scrape /actuator/prometheus" --> BE
    GF --> PR
```

## Documents in this folder

| # | File | What it covers |
|---|---|---|
| 01 | [01-architecture.md](01-architecture.md) | Components, runtime topology, ports, layered backend architecture |
| 02 | [02-tech-stack.md](02-tech-stack.md) | Each technology/library, its version, and what it is used for here |
| 03 | [03-backend.md](03-backend.md) | Backend package-by-package and class-by-class |
| 04 | [04-frontend.md](04-frontend.md) | Frontend routes, pages, components, state, API services |
| 05 | [05-data-model.md](05-data-model.md) | Entities, tables, relationships, constraints, ER diagram |
| 06 | [06-api-reference.md](06-api-reference.md) | Every REST endpoint with request/response shapes and errors |
| 07 | [07-security-and-auth.md](07-security-and-auth.md) | JWT login, Google OAuth2 flow, filter chain, CORS, data isolation |
| 08 | [08-caching-events-messaging.md](08-caching-events-messaging.md) | Redis cache, Spring transactional events, Kafka, scheduler |
| 09 | [09-infrastructure-and-ops.md](09-infrastructure-and-ops.md) | Configuration and env vars, Docker, Compose, monitoring, how to run |
| 10 | [10-known-gaps.md](10-known-gaps.md) | Mismatches, bugs, and limitations found in the code (read before adding features) |

## Repository layout

```text
Expense_Tracker/
├── src/main/java/com/saurabh/ExpenseTracker/   # Spring Boot backend
│   ├── config/          # Security, Redis, Kafka, OpenAPI configuration
│   ├── controller/      # REST controllers (/api/auth, /api/categories, /api/expenses)
│   ├── dto/             # Request/response objects + validation rules
│   ├── entity/          # JPA entities: User, Category, Expense
│   ├── event/           # In-process events + cache-invalidation listeners
│   ├── exception/       # Global exception handler, custom exceptions
│   ├── messaging/       # Kafka outbox publisher, consumers, topics
│   ├── repository/      # Spring Data JPA repositories
│   ├── scheduler/       # Daily summary cron job
│   ├── security/        # JWT filter, UserDetailsService, OAuth2 success handler
│   ├── service/         # Business logic, JWT, cached monthly summary
│   └── specification/   # JPA Specifications for expense filtering
├── src/main/resources/application.properties
├── src/test/            # Tests (see known gaps)
├── frontend/            # React + TypeScript + Vite SPA
│   └── src/{pages,components,context,services,types}
├── Dockerfile           # Backend image (multi-stage, JDK 21 → JRE 21)
├── compose.yaml         # Kafka, Prometheus, Grafana
├── prometheus.yml       # Prometheus scrape config
└── docs/system-design/  # ← you are here
```
