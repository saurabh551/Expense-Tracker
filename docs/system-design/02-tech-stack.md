# 02 — Tech Stack

Versions are taken from `pom.xml`, `frontend/package.json`, `Dockerfile`, and `compose.yaml`. If no version is pinned, the Spring Boot parent manages it.

## Backend (`pom.xml`)

| Technology | Version | Used for in this project |
|---|---|---|
| Java | 21 | Language/runtime (`java.version`, `eclipse-temurin:21`) |
| Spring Boot (parent) | 4.1.0 | Application framework, auto-configuration |
| spring-boot-starter-webmvc | managed | REST controllers (servlet stack) |
| spring-boot-starter-data-jpa | managed | Hibernate ORM, repositories, Specifications |
| spring-boot-starter-validation | managed | `@NotNull`, `@Size`, `@Pattern`, `@DecimalMin` on DTOs |
| spring-boot-starter-security | managed | Filter chain, BCrypt, authorization rules |
| spring-boot-starter-oauth2-client | managed | "Sign in with Google" (OpenID Connect) |
| jjwt-api / jjwt-impl / jjwt-jackson | 0.12.6 | Create and verify HMAC-signed JWTs |
| spring-boot-starter-data-redis | managed | Redis connection |
| spring-boot-starter-cache | managed | `@Cacheable` / `@CacheEvict` abstraction backed by Redis |
| spring-kafka | managed | `KafkaTemplate` producer, `@KafkaListener` consumer |
| postgresql (JDBC driver) | managed, runtime | Database driver |
| spring-boot-starter-actuator | managed | `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus` |
| micrometer-registry-prometheus | managed | Exposes metrics in Prometheus format |
| springdoc-openapi-starter-webmvc-ui | 3.0.0 | OpenAPI spec at `/v3/api-docs`, Swagger UI at `/swagger-ui.html` |
| Lombok | managed | `@Getter/@Setter/@Data` on some DTOs/entities |
| spring-boot-starter-test (+ data-jpa-test, validation-test, webmvc-test) | managed | Test support |
| Maven (wrapper `mvnw`) | — | Build tool |

## Frontend (`frontend/package.json`)

| Technology | Version | Used for in this project |
|---|---|---|
| React / React DOM | ^19.2 | UI library |
| TypeScript | ~6.0 | Static typing |
| Vite | ^8.2 | Dev server (port 5173) and production bundler |
| @vitejs/plugin-react | ^6.0 | React support (JSX, fast refresh) in Vite |
| Tailwind CSS + @tailwindcss/vite | ^4.3 | Utility-first styling (all styling is Tailwind classes) |
| react-router-dom | ^7.18 | Client-side routing, protected routes |
| axios | ^1.19 | HTTP client with a request interceptor that attaches the JWT |
| recharts | ^3.10 | Monthly spending bar chart on the dashboard |
| ESLint (+ typescript-eslint, react-hooks, react-refresh plugins) | ^10 | Linting (`npm run lint`) |

## Infrastructure (`compose.yaml`, `Dockerfile`, `prometheus.yml`)

| Technology | Image / version | Used for |
|---|---|---|
| Apache Kafka | `apache/kafka:4.1.0` | Event broker, single node, KRaft mode (broker + controller in one process) |
| Prometheus | `prom/prometheus:latest` | Scrapes backend metrics every 15 s |
| Grafana | `grafana/grafana:latest` | Dashboards on top of Prometheus |
| Eclipse Temurin | `21-jdk` (build), `21-jre` (runtime) | Backend container base images |
| PostgreSQL | hosted on Supabase | Primary database |
| Redis | `redis:latest` via `docker run` (not in compose) | Cache |

## Patterns and techniques in use

- Layered architecture: Controller → Service → Repository
- DTO pattern with Bean Validation, kept separate from JPA entities
- Repository pattern + Specification pattern for dynamic queries
- Stateless JWT authentication + OAuth2 social login
- Cache-aside with targeted, event-driven invalidation
- Transactional events (`@TransactionalEventListener(AFTER_COMMIT)`)
- Event publishing to a message broker after commit (a simple "publish after commit" approach; this is **not** a transactional outbox)
- Centralized error handling (`@RestControllerAdvice`)
- Server-side pagination (Spring Data `Pageable` → `Page<T>` JSON)
- Scheduled jobs (`@EnableScheduling`, cron)
- Metrics with Micrometer + Prometheus
