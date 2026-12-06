# 10 — Known Gaps, Mismatches & Limitations

Found by reading the code on 2026-12-06. **No code was changed.** Each item has a file reference so you can check it. Read this before you design new features, because several features will touch these areas.

Severity: 🔴 functional bug · 🟠 likely to bite when you extend or deploy · 🟡 minor / cleanup.

## A. Documentation vs. code mismatches

| # | README says | Code does | Where |
|---|---|---|---|
| A5 | "Recent expenses" | Shows the first 3 of an **unsorted** page (see C4) | `Dashboard.tsx` |
| A6 | `frontend/README.md` is the default Vite template | — | `frontend/README.md` |

## B. Backend

| # | Sev | Issue | Where |
|---|---|---|---|
| B1 | 🔴 | **Creating an expense does not evict the monthly summary cache.** The `MonthlySummaryInvalidationEvent` publish in `createExpense` is commented out, so dashboard totals and "budget exceeded" can be stale for up to 10 minutes after adding an expense. Update and delete do evict. | `ExpenseService.createExpense` |
| B2 | 🔴 | Duplicate username on register throws `RuntimeException`, which the generic handler maps to **500** "Something went wrong" instead of 400/409 with a useful message. | `AuthService.register` |
| B3 | 🟠 | `GET /monthly-summary` with a missing or invalid `month` → `MissingServletRequestParameterException` / `DateTimeParseException` → caught by the catch-all → **500** instead of 400. The same applies to type-mismatch errors on path/query params. | `CategoryController`, `GlobalExceptionHandler` |
| B4 | 🟠 | Kafka bootstrap server is hard-coded to `localhost:9092` in the Java config, which overrides `spring.kafka.bootstrap-servers`. In a container the backend cannot reach Kafka without a code change. | `KafkaConfig`, `KafkaConsumerConfig` |
| B5 | 🟠 | Kafka publish is "after commit, best effort": no outbox, no retry handling, no send-failure callback, no dead-letter topic. Events can be lost. | `ExpenseCreatedEventListener` |
| B6 | 🟠 | The Kafka consumer only logs. The producer and consumer are the same app, so Kafka adds infrastructure without a functional effect yet. | `ExpenseEventConsumer` |
| B7 | 🟠 | The daily scheduler sums **all users'** expenses and only logs. There is no per-user output, no persistence, and the cron uses the JVM default time zone. | `ExpenseSummaryScheduler` |
| B8 | 🟠 | Updating or deleting **one** category clears **every** cached monthly summary for **all users**. | `CategoryService`, `MonthlySummaryCacheClearListener` |
| B9 | 🟠 | `ddl-auto=update`, no Flyway/Liquibase. Schema changes are not versioned or reviewable, and there are no explicit indexes on `expenses(category_id, date)`. | `application.properties`, `entity/Expense` |
| B10 | 🟡 | `deleteCategory` loads **all** expenses of the category just to check that none exist (`findByCategoryId(id).isEmpty()`); an `existsBy…` query would be cheaper. | `CategoryService.deleteCategory` |
| B11 | 🟡 | `JwtAuthenticationFilter` hits the DB on every request (`loadUserByUsername`), and the services then query the user again (`getCurrentUser`). | `security/JwtAuthenticationFilter`, services |
| B12 | 🟡 | `JwtAuthenticationFilter` silently swallows every exception (no logging). | `security/JwtAuthenticationFilter` |
| B13 | 🟡 | Login returns `Map{token,message}` while register returns `AuthResponse{token,id,username,message}`: two different response shapes. | `AuthController` |
| B14 | 🟡 | `/actuator/metrics` and `/actuator/prometheus` are public; `spring.jpa.show-sql=true`. Fine for local development, not for production. | `SecurityConfig`, `application.properties` |
| B15 | 🟡 | `getCurrentUser()` and `findCategoryById()` are duplicated in `CategoryService` and `ExpenseService`. | services |
| B16 | 🟡 | No refresh tokens or logout/revocation on the server; the JWT is valid until it expires (1 h). | `JwtService` |
| B17 | 🟡 | `GET /api/categories/{id}/expenses` is not paginated. | `CategoryController` |

## C. Frontend

| # | Sev | Issue | Where |
|---|---|---|---|
| C1 | 🔴 | **Google login cannot complete in the UI.** The backend redirects to `/oauth2/success?token=…`, but there is no such route; the catch-all sends the user to `/dashboard` → `ProtectedRoute` → `/login`, and the token is never saved. There is also no "Sign in with Google" button. | `App.tsx`, `Login.tsx`, `OAuth2SuccessHandler` |
| C2 | 🔴 | **Expired tokens are not handled.** `isAuthenticated` only checks that a token exists. After 1 hour every API call returns 401, but the user is not logged out or redirected. There is no Axios response interceptor. | `AuthContext.tsx`, `api.ts` |
| C3 | 🟠 | Login failures are only `console.error`ed, so the user sees no message. | `Login.tsx` |
| C4 | 🟠 | "Recent Expenses" takes `content.slice(0,3)` from `/expenses?page=0&size=10` **without a `sort`**, so the items are not guaranteed to be the most recent. | `Dashboard.tsx` |
| C5 | 🟠 | Dashboard request fan-out: **2 + 13 × (number of categories)** HTTP calls per load (12 months × each category for the chart). With 10 categories that is 132 requests. A backend aggregate endpoint would replace this. | `Dashboard.tsx` |
| C6 | 🟠 | Current month is computed with `new Date().toISOString().slice(0,7)`, which is **UTC**. For IST users between 00:00 and 05:30 on the 1st of a month, the dashboard shows the previous month. The same issue affects the default date in the Expenses form. | `Dashboard.tsx`, `Expenses.tsx` |
| C7 | 🟡 | The chart's year dropdown is hard-coded to 2024–2026. | `Dashboard.tsx` |
| C8 | 🟡 | The backend supports date/amount/category filters on `/expenses`, but the UI exposes none. `getExpensesByCategory` is unused. | `Expenses.tsx`, `categoryService.ts` |
| C9 | 🟡 | The UI requires an expense description, but the backend treats it as optional. | `Expenses.tsx` vs `ExpenseRequest` |
| C10 | 🟡 | API base URL is hard-coded (no `import.meta.env.VITE_API_URL`). | `api.ts` |
| C11 | 🟡 | The JWT-decoding helper `getCurrentUsername` is duplicated in `Topbar` and `Dashboard`; the greeting always says "Good evening". | `Topbar.tsx`, `Dashboard.tsx` |
| C12 | 🟡 | The Expenses and Categories pages don't use the `Sidebar`/`Topbar` layout; `Topbar` always shows the title "Dashboard". | pages |
| C13 | 🟡 | The page `<title>` is `frontend`. | `frontend/index.html` |
| C14 | 🟡 | `frontend/src/types/*` hold `amount`/`budgetLimit` as `number`, but the backend sends `BigDecimal`. That is fine at this scale, but very large or high-precision values would lose precision in JS. | `types/*` |

## D. Infrastructure / ops

| # | Sev | Issue | Where |
|---|---|---|---|
| D1 | 🟠 | `compose.yaml` does not include **Redis, the backend, or the frontend** (PostgreSQL is on Supabase; Redis is started with `docker run`), so `docker compose up` is not enough to run the app. | `compose.yaml` |
| D2 | 🟠 | Prometheus scrapes `host.docker.internal:8080`, so it only works when the backend runs on the host. | `prometheus.yml` |
| D3 | 🟡 | `prom/prometheus:latest` and `grafana/grafana:latest` are unpinned; Grafana has no provisioned datasource or dashboard. | `compose.yaml` |
| D4 | 🟡 | There is no frontend Dockerfile or production web server config (e.g. nginx). | `frontend/` |
| D5 | 🟡 | No CI pipeline in the repo. | — |
| D6 | 🟡 | `application.properties` has an uncommitted change (adds `spring.datasource.driver-class-name=org.postgresql.Driver`). | git status |

## E. Testing

| # | Sev | Issue | Where |
|---|---|---|---|
| E1 | 🟠 | The only active test is `contextLoads()`, which needs PostgreSQL, Redis, Kafka and every env var to be available. No Testcontainers or test profile. | `ExpenseTrackerApplicationTests` |
| E2 | 🟠 | `CategoryServiceTest` is **fully commented out**. It also no longer matches the current `CategoryService` constructor, which now has 5 dependencies. | `CategoryServiceTest` |
| E3 | 🟡 | No frontend tests (no Vitest or Testing Library set up). | `frontend/package.json` |
