# 03 — Backend

Root package: `com.saurabh.ExpenseTracker`
Entry point: `ExpenseTrackerApplication` (`@SpringBootApplication`, `@EnableKafka`, `@EnableScheduling`).

## 1. Package map

```mermaid
flowchart LR
    controller --> service
    controller --> dto
    service --> repository
    service --> dto
    service --> entity
    service --> event
    service --> specification
    repository --> entity
    security --> service
    security --> repository
    config --> security
    event --> service
    messaging --> event
    scheduler --> repository
    exception
```

## 2. Classes by package

### `config/`
| Class | Role |
|---|---|
| `SecurityConfig` | Defines the `SecurityFilterChain` (public vs. protected paths, 401 JSON entry point for `/api/**`, JWT filter before `UsernamePasswordAuthenticationFilter`, Google `oauth2Login`, form login and HTTP Basic disabled, CSRF disabled), a `BCryptPasswordEncoder`, and CORS (allowed origin `http://localhost:5173`). |
| `RedisConfig` | `@EnableCaching`. `RedisCacheManager` with a default **TTL of 10 minutes** and `GenericJackson2JsonRedisSerializer` for values. |
| `KafkaConfig` | Declares topics `expense-events` and `expense-events.DLT` (3 partitions each) and the `DefaultErrorHandler` (3 retries with exponential back-off, then `DeadLetterPublishingRecoverer`; `InvalidEventException` not retried). Producer, consumer and listener factories come from Boot auto-configuration (`spring.kafka.*`). |
| `OpenApiConfig` | OpenAPI metadata (title "Expense Tracker API", version 1.0.0). |

### `controller/`
| Class | Base path | Endpoints |
|---|---|---|
| `AuthController` | `/api/auth` | `POST /register`, `POST /login` |
| `CategoryController` | `/api/categories` | CRUD + `GET /{id}/expenses` + `GET /{id}/monthly-summary?month=YYYY-MM` |
| `NotificationController` | `/api/notifications` | `GET`, `PUT /{id}/read`, `PUT /read-all` |
| `ExpenseController` | `/api/expenses` | CRUD; `GET` is paginated and filterable |

See [06-api-reference.md](06-api-reference.md) for the full contract.

### `dto/`
| Class | Direction | Validation / notes |
|---|---|---|
| `RegisterRequest` | in | username 3–30 chars, `^[a-zA-Z0-9_]+$`; password 8–100 chars with at least one upper, one lower, one digit, and one of `@#$%^&*!` |
| `LoginRequest` | in | username, password `@NotBlank` |
| `AuthResponse` | out | `token, id, username, message` (returned by register) |
| `CategoryRequest` | in | name `@NotBlank`, 2–100 chars; budgetLimit `@NotNull`, ≥ 0 |
| `CategoryResponse` | out | `id, name, budgetLimit` |
| `ExpenseRequest` | in | amount `@NotNull`, ≥ 0.01; date `@NotNull`; description ≤ 500 chars (optional); categoryId `@NotNull` |
| `ExpenseResponse` | out | `id, amount, date, description, categoryId, categoryName` |
| `ExpenseFilterRequest` | in (query params) | `categoryId, fromDate, toDate, minAmount, maxAmount`, all optional |
| `MonthlySummaryResponse` | out | `categoryId, categoryName, month, monthlyTotal, budgetLimit, budgetExceeded`; has `@JsonCreator` so it can be deserialized from Redis |

### `entity/`
`User`, `Category`, `Expense`. See [05-data-model.md](05-data-model.md).

### `repository/`
| Repository | Notable methods |
|---|---|
| `UserRepository` | `findByUsername`, `existsByUsername`, `findByEmail`, `findByProviderAndProviderId` |
| `CategoryRepository` | `findByUser`, `findByIdAndUser` (ownership), `existsByNameAndUser`, `existsByNameAndUserAndIdNot` (unique name on update) |
| `OutboxEventRepository` | `findByPublishedAtIsNullOrderByIdAsc(Pageable)` |
| `NotificationRepository` | `existsByCategoryIdAndMonthAndType`, `findTop20ByUserOrderByCreatedAtDesc`, `countByUserAndReadFalse`, `findByIdAndUser`, JPQL `markAllRead(user)` |
| `ProcessedEventRepository` | `existsByEventIdAndConsumer` |
| `ExpenseRepository` | extends `JpaSpecificationExecutor`; `findByIdAndCategoryUser` (ownership), `findByCategoryIdAndCategoryUser`, `findByCategoryId`; JPQL `calculateMonthlyTotal(categoryId, start, end)` = `COALESCE(SUM(amount),0)` over `[start, end)`; JPQL `calculateTotalForDate(date)` (all users) |

### `specification/`
`ExpenseSpecification` has static builders: `belongsToUser(user)` (joins `category.user`), `hasCategory`, `dateGreaterThanOrEqualTo`, `dateLessThanOrEqualTo`, `amountGreaterThanOrEqualTo`, `amountLessThanOrEqualTo`. `ExpenseService.getAllExpenses` always starts from `belongsToUser`, then `AND`s each filter that is not null.

### `service/`
| Service | Responsibilities |
|---|---|
| `AuthService` | `register`: reject duplicate username (`IllegalStateException` → 409), BCrypt-hash the password, save the user with role `USER` and provider `LOCAL`, return a JWT straight away. `login`: look up the user, `passwordEncoder.matches`, return a JWT; throws `IllegalArgumentException("Invalid username or password")` (→ 400). |
| `JwtService` | HS-signed JWT with `sub = username`, `iat`, `exp = now + jwt.expiration` (3,600,000 ms = **1 hour**). `extractUsername`, `isTokenValid`. |
| `CategoryService` | Category CRUD scoped to the current user; unique name per user; refuses to delete a category that has expenses (`IllegalStateException` → 409); `updateCategory`/`deleteCategory` publish `MonthlySummaryCacheClearEvent`; `getMonthlySummary` checks ownership, then delegates to the cache service. |
| `ExpenseService` | Expense CRUD scoped to the current user (via category ownership); filtered + paginated listing. Create/update/delete each write an `ExpenseEvent` (CREATED/UPDATED/DELETED) to the outbox **in the same transaction**, and publish `MonthlySummaryInvalidationEvent` for every affected (category, month). |
| `OutboxService` | `enqueue(ExpenseEvent)`: serializes the event to JSON and saves an `outbox_events` row. `@Transactional(propagation = MANDATORY)`, so it only works inside the caller's transaction. |
| `BudgetAlertService` | Logic of the `budget-alert-service` consumer: skips already-processed `eventId`s, computes the category's current monthly total, creates a `BUDGET_WARNING` (≥ 80 %) or `BUDGET_EXCEEDED` (> 100 %) notification at most once per category/month/level, and records the event in `processed_events`, all in one transaction. |
| `NotificationService` | Current user's 20 latest notifications + unread count; mark one / all as read (ownership-checked). |
| `MonthlySummaryCacheService` | `@Cacheable("monthlySummary", key = categoryId:month)` computes total/limit/exceeded; `evictMonthlySummary` evicts one key; `evictAllMonthlySummaries` clears the whole cache. |

### `event/`
| Class | Type | Handled by |
|---|---|---|
| `ExpenseEvent` | record: Kafka message contract (`eventId`, `eventType`, `schemaVersion`, `occurredAt`, `userId`, `expenseId`, `categoryId`, `amount`, `date`, `description`, `previousCategoryId`, `previousDate`) | Outbox → Kafka → `BudgetAlertConsumer`, `ExpenseEventConsumer` |
| `ExpenseEventType` | enum `CREATED`, `UPDATED`, `DELETED` | — |
| `MonthlySummaryInvalidationEvent` | record (`categoryId, YearMonth month`) | `MonthlySummaryCacheInvalidationListener` → evict one key |
| `MonthlySummaryCacheClearEvent` | record (empty) | `MonthlySummaryCacheClearListener` → evict all |

The cache listeners use `@TransactionalEventListener(phase = AFTER_COMMIT)`.

### `messaging/`
| Class | Role |
|---|---|
| `KafkaTopics` | Topic name constants: `expense-events`, `expense-events.DLT`. |
| `InvalidEventException` | A message that can never be processed; sent straight to the DLT. |
| `outbox/OutboxPublisher` | `@Scheduled` every 1 s: sends unpublished outbox rows in id order, waits for the broker ack, marks them published; stops at the first failure to keep order. |
| `expense/ExpenseEventParser` | Parses the JSON string into `ExpenseEvent` and validates required fields and `schemaVersion`. |
| `expense/BudgetAlertConsumer` | `@KafkaListener(topics = "expense-events", groupId = "budget-alert-service")` → `BudgetAlertService.handle`. |
| `expense/ExpenseEventConsumer` | `@KafkaListener(topics = "expense-events", groupId = "expense-activity-log")`: logs every event. A second group on the same topic shows fan-out. |

### `scheduler/`
| Class | Schedule | Action |
|---|---|---|
| `ExpenseSummaryScheduler` | `cron = "0 0 0 * * *"` (every day at 00:00, server time zone) | Sums **all** expenses dated yesterday (across all users) and logs the total. |

### `security/`
| Class | Role |
|---|---|
| `JwtAuthenticationFilter` | `OncePerRequestFilter`. If there is an `Authorization: Bearer …` header, it extracts the username, loads `UserDetails` from the DB, validates the token, and sets the `SecurityContext`. Any exception is swallowed, so the request continues unauthenticated. |
| `CustomUserDetailsService` | Loads `User` by username and maps the role to the authority `ROLE_<role>`. |
| `OAuth2SuccessHandler` | After Google login it finds or creates the user by (`GOOGLE`, `sub`), issues an app JWT, and redirects to `http://localhost:5173/oauth2/success?token=<jwt>`. |

### `exception/`
| Exception | HTTP | Body `error` |
|---|---|---|
| `ResourceNotFoundException` | 404 | `NOT_FOUND` |
| `MethodArgumentNotValidException` | 400 | `BAD_REQUEST` + `errors{field: message}` |
| `IllegalArgumentException` | 400 | `BAD_REQUEST` |
| `IllegalStateException` | 409 | `CONFLICT` |
| any other `Exception` | 500 | `INTERNAL_SERVER_ERROR`, generic message (details are logged) |

Error body shape: `{ "timestamp": "...", "status": 400, "error": "BAD_REQUEST", "message": "...", "errors": { ... } }`.

## 3. Business rules (as implemented)

1. A category name is unique **per user** (checked in the service and enforced by the DB constraint `uk_categories_user_name`).
2. A category budget is ≥ 0. An expense amount is ≥ 0.01.
3. A category **cannot be deleted while it has expenses** (409).
4. An expense can only be created in, or moved to, a category owned by the current user (otherwise 404).
5. Monthly total = sum of the category's expenses where `date ∈ [first day of month, first day of next month)`.
6. `budgetExceeded = monthlyTotal > budgetLimit`. A total **equal** to the budget is *not* exceeded.
7. Any resource that belongs to another user is reported as **404 Not Found**, not 403. This avoids revealing that it exists.
