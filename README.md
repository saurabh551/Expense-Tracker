# Expense Tracker

A full-stack, multi-user expense tracker built with **Spring Boot** and **React**.

Users create spending categories with a monthly budget, record expenses against them, and see on a dashboard how much they have spent and which categories are over budget.

Repository: https://github.com/saurabh551/Expense-Tracker.git

---

## Features

- Register / login with username and password (JWT authentication)
- Google sign-in (OAuth2) on the backend
- Category CRUD with a monthly budget per category
- Expense CRUD with pagination and server-side filters (category, date range, amount range)
- Monthly summary per category with **budget exceeded** detection
- Dashboard: monthly total vs. budget, 12-month spending chart, category budget status, recent expenses
- Each user only sees their own data
- Request validation and centralized JSON error responses
- Redis caching of monthly summaries
- Kafka event-driven budget alerts: expense events go through a transactional outbox to Kafka; a consumer creates 80% / over-budget notifications shown in a bell in the UI
- Kafka reliability: retries with back-off, dead-letter topic, idempotent consumer
- Daily scheduled expense summary (logged)
- Swagger UI, Actuator health/metrics, Prometheus + Grafana

## Tech Stack

| Layer | Technology |
|---|---|
| Frontend | React 19, TypeScript, Vite, Tailwind CSS, React Router, Axios, Recharts |
| Backend | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, Cache, Actuator), Lombok, Maven |
| Auth | JWT (jjwt), BCrypt, Spring Security OAuth2 Client (Google) |
| Database | PostgreSQL hosted on **Supabase** |
| Cache | Redis |
| Messaging | Apache Kafka (KRaft) |
| API docs | springdoc-openapi (Swagger UI) |
| Monitoring | Micrometer, Prometheus, Grafana |
| Containers | Docker, Docker Compose |

## Architecture

```text
React (Vite :5173) ──REST + JWT──▶ Spring Boot (:8080) ──▶ Supabase PostgreSQL
                                        │  ├──▶ Redis (:6379)      monthly summary cache
                                        │  └──▶ Kafka (:9092)      topic: expense-events (via outbox)
                                        └── /actuator/prometheus ◀── Prometheus (:9090) ◀── Grafana (:3000)
```

Full system design (architecture, data model, API, security, caching, events, known gaps): **[docs/system-design/](docs/system-design/README.md)**

## Project Structure

```text
Expense-Tracker/
├── src/main/java/com/saurabh/ExpenseTracker/
│   ├── config/          # Security, Redis, Kafka, OpenAPI
│   ├── controller/      # REST controllers
│   ├── dto/             # Request/response objects + validation
│   ├── entity/          # User, Category, Expense
│   ├── event/           # Transactional events + cache invalidation
│   ├── exception/       # Global exception handler
│   ├── messaging/       # Kafka outbox publisher + consumers
│   ├── repository/      # Spring Data JPA repositories
│   ├── scheduler/       # Daily summary job
│   ├── security/        # JWT filter, OAuth2 success handler
│   ├── service/         # Business logic
│   └── specification/   # Dynamic expense filters
├── src/main/resources/application.properties
├── frontend/            # React + TypeScript + Vite app
├── docs/system-design/  # System design documentation
├── Dockerfile           # Backend image
├── compose.yaml         # Kafka, Prometheus, Grafana
└── prometheus.yml
```

## Prerequisites

- Java 21
- Node.js and npm
- Docker
- A Supabase project (PostgreSQL)
- Google OAuth client ID/secret (see [Environment Variables](#environment-variables))

## Setup

### 1. Database (Supabase)

1. Create a project on Supabase.
2. Open **Connect** in the project and copy the **Session pooler** connection details.
3. Use them for `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` (below).

Tables are created automatically by Hibernate on startup (`spring.jpa.hibernate.ddl-auto=update`).

### 2. Redis

Redis is not part of `compose.yaml`; start it with Docker:

```bash
docker run -d --name expense-redis -p 6379:6379 redis:latest
```

The backend connects to `localhost:6379`.

### 3. Kafka, Prometheus and Grafana

```bash
docker compose up -d
```

| Service | URL |
|---|---|
| Kafka | `localhost:9092` |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3000 |

### 4. Environment Variables

The backend reads all secrets from environment variables. **Never commit real values.**

| Variable | Description |
|---|---|
| `DB_URL` | Supabase session pooler JDBC URL |
| `DB_USERNAME` | Supabase session pooler user |
| `DB_PASSWORD` | Supabase database password |
| `JWT_SECRET` | Secret used to sign JWTs (at least 32 characters) |
| `GOOGLE_CLIENT_ID` | Google OAuth client ID |
| `GOOGLE_CLIENT_SECRET` | Google OAuth client secret |

Example (Linux/macOS):

```bash
export DB_URL="jdbc:postgresql://<pooler-host-from-supabase>:5432/postgres?sslmode=require"
export DB_USERNAME="postgres.<your-project-ref>"
export DB_PASSWORD="<your-db-password>"
export JWT_SECRET="<random-string-at-least-32-characters>"
export GOOGLE_CLIENT_ID="<google-client-id>"
export GOOGLE_CLIENT_SECRET="<google-client-secret>"
```

The `GOOGLE_*` variables are referenced in `application.properties`, so they must be set for the backend to start.

Google OAuth redirect URI (register it in Google Cloud Console):

```text
http://localhost:8080/login/oauth2/code/google
```

### 5. Run the Backend

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Backend: http://localhost:8080

### 6. Run the Frontend

```bash
cd frontend
npm install
npm run dev
```

Frontend: http://localhost:5173

## Useful URLs

| What | URL |
|---|---|
| App | http://localhost:5173 |
| API base | http://localhost:8080/api |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| Health | http://localhost:8080/actuator/health |
| Prometheus metrics | http://localhost:8080/actuator/prometheus |

## API Overview

All endpoints are under `/api`. Everything except `/api/auth/**` requires the header `Authorization: Bearer <token>`.

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/auth/register` | Register and receive a JWT |
| POST | `/api/auth/login` | Login and receive a JWT |
| GET / POST | `/api/categories` | List / create categories |
| GET / PUT / DELETE | `/api/categories/{id}` | Get / update / delete a category |
| GET | `/api/categories/{id}/expenses` | Expenses of a category |
| GET | `/api/categories/{id}/monthly-summary?month=YYYY-MM` | Monthly total vs. budget |
| GET / POST | `/api/expenses` | List (paginated, filterable) / create expenses |
| GET / PUT / DELETE | `/api/expenses/{id}` | Get / update / delete an expense |
| GET | `/api/notifications` | My budget alerts + unread count |
| PUT | `/api/notifications/{id}/read`, `/api/notifications/read-all` | Mark alerts as read |

`GET /api/expenses` supports `page`, `size`, `sort`, `categoryId`, `fromDate`, `toDate`, `minAmount`, `maxAmount`.

Example monthly summary response:

```json
{
  "categoryId": 1,
  "categoryName": "Food",
  "month": "2026-08",
  "monthlyTotal": 8000,
  "budgetLimit": 5000,
  "budgetExceeded": true
}
```

Request/response details, validation rules and error format: [docs/system-design/06-api-reference.md](docs/system-design/06-api-reference.md)

## Testing

```bash
./mvnw test
```

The current test (`contextLoads`) starts the full application, so the database, Redis, Kafka and the environment variables above must be available.

## Docker (Backend Image)

```bash
docker build -t expense-tracker .
```

## Documentation

| Document | Topic |
|---|---|
| [System design overview](docs/system-design/README.md) | Start here |
| [Architecture](docs/system-design/01-architecture.md) | Components, ports, layers |
| [Data model](docs/system-design/05-data-model.md) | Tables and relationships |
| [API reference](docs/system-design/06-api-reference.md) | All endpoints |
| [Security & auth](docs/system-design/07-security-and-auth.md) | JWT, Google OAuth2 |
| [Caching, events & messaging](docs/system-design/08-caching-events-messaging.md) | Redis, Kafka, scheduler |
| [Infrastructure & ops](docs/system-design/09-infrastructure-and-ops.md) | Config, Docker, monitoring |
| [Known gaps](docs/system-design/10-known-gaps.md) | Current issues and limitations |

## Author

Saurabh Soni
