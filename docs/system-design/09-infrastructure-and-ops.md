# 09 — Infrastructure, Configuration & Operations

## 1. Configuration (`src/main/resources/application.properties`)

| Key | Value | Notes |
|---|---|---|
| `spring.application.name` | `ExpenseTracker` | |
| `spring.datasource.url` / `username` / `password` | `${DB_URL}` / `${DB_USERNAME}` / `${DB_PASSWORD}` | Supabase session pooler JDBC URL, e.g. `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require` |
| `spring.datasource.driver-class-name` | `org.postgresql.Driver` | Uncommitted local change at the time of writing |
| `spring.jpa.hibernate.ddl-auto` | `update` | Hibernate manages the schema |
| `spring.jpa.show-sql`, `hibernate.format_sql` | `true` | SQL is logged |
| `spring.security.oauth2.client.registration.google.*` | `${GOOGLE_CLIENT_ID}`, `${GOOGLE_CLIENT_SECRET}`, scope `openid,profile,email` | |
| `jwt.secret` | `${JWT_SECRET}` | |
| `jwt.expiration` | `3600000` | 1 hour, in ms |
| `spring.data.redis.host` / `port` | `localhost` / `6379` | |
| `spring.kafka.*` | bootstrap `${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}`, String (de)serializers, `acks=all`, idempotent producer, manual (per-record) offset commit | Used by Boot auto-configuration (`spring-boot-starter-kafka`) |
| `app.outbox.publish-interval-ms` / `batch-size` | `1000` / `100` | Outbox publisher schedule and batch |
| `management.endpoints.web.exposure.include` | `health,metrics,prometheus` | |

### Required environment variables

```bash
DB_URL=jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require   # Supabase session pooler
DB_USERNAME=postgres.<project-ref>
DB_PASSWORD=...
JWT_SECRET=...            # at least 32 bytes for HMAC-SHA256
GOOGLE_CLIENT_ID=...      # needed for the app context to start with the google registration
GOOGLE_CLIENT_SECRET=...
KAFKA_BOOTSTRAP_SERVERS=localhost:9092   # optional, this is the default
```

Google OAuth redirect URI to register in Google Cloud Console: `http://localhost:8080/login/oauth2/code/google`.

## 2. Containers

### Backend `Dockerfile` (multi-stage)
```mermaid
flowchart LR
    A["Stage 'build'<br/>eclipse-temurin:21-jdk"] -->|"mvnw dependency:go-offline<br/>mvnw clean package -DskipTests"| JAR[(target/*.jar)]
    JAR --> B["Runtime<br/>eclipse-temurin:21-jre<br/>COPY app.jar<br/>EXPOSE 8080<br/>java -jar app.jar"]
```
`.dockerignore` excludes `frontend/`, `target/`, `.git`, `.env*`, and IDE folders.

### `compose.yaml`
| Service | Container | Image | Ports | Notes |
|---|---|---|---|---|
| kafka | `expense-kafka` | `apache/kafka:4.1.0` | 9092 | KRaft single node, advertised `localhost:9092` |
| prometheus | `expense-prometheus` | `prom/prometheus:latest` | 9090 | Mounts `./prometheus.yml`; `host.docker.internal` → host gateway |
| grafana | `expense-grafana` | `grafana/grafana:latest` | 3000 | No provisioned datasources or dashboards |

**Not in compose:** the backend itself, the frontend, PostgreSQL (hosted on Supabase), and Redis (started with `docker run -d --name expense-redis -p 6379:6379 redis:latest`).

## 3. Monitoring

```mermaid
flowchart LR
    App["Spring Boot<br/>Actuator + Micrometer"] -- "/actuator/prometheus" --> Prom[Prometheus<br/>scrape every 15s<br/>job: expense-tracker]
    Prom --> Graf[Grafana :3000]
    App -- "/actuator/health" --> LB[(health checks)]
```

- Prometheus target: `host.docker.internal:8080`, so the backend is expected to run **on the host**, not in a container.
- No custom business metrics in the code; only the default JVM, HTTP, datasource, cache and Kafka metrics that Spring Boot/Micrometer provide.
- Logging: default Spring Boot (Logback) to the console. Application log lines come from the Kafka consumer, the daily scheduler, and the global exception handler.

## 4. How to run locally (current state)

```mermaid
flowchart TB
    S1["1. Supabase project ready<br/>(copy session pooler details)"] --> S2["2. docker run redis:latest on :6379"]
    S2 --> S3["3. docker compose up -d<br/>(Kafka, Prometheus, Grafana)"]
    S3 --> S4["4. Export env vars<br/>DB_*, JWT_SECRET, GOOGLE_*"]
    S4 --> S5["5. ./mvnw spring-boot:run → :8080"]
    S5 --> S6["6. cd frontend && npm install && npm run dev → :5173"]
```

Useful URLs:
- App: http://localhost:5173
- API: http://localhost:8080/api
- Swagger UI: http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health
- Prometheus: http://localhost:9090
- Grafana: http://localhost:3000

## 5. Build & test

```bash
./mvnw clean package          # build backend jar
./mvnw test                   # runs tests (contextLoads needs DB/Redis/Kafka + env vars)
docker build -t expense-tracker .   # backend image
cd frontend && npm run build  # frontend static bundle in frontend/dist
```

## 6. Environment-specific hard-coded values

These must change before you deploy anywhere other than localhost:

| Value | Location |
|---|---|
| `http://localhost:8080/api` | `frontend/src/services/api.ts` |
| CORS origin `http://localhost:5173` | `config/SecurityConfig.corsConfigurationSource` |
| OAuth redirect `http://localhost:5173/oauth2/success` | `security/OAuth2SuccessHandler` |
| Redis `localhost:6379` | `application.properties` |
| Prometheus target `host.docker.internal:8080` | `prometheus.yml` |
