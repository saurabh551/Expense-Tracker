# 08 — Caching, Events & Messaging

This project has three async/side-effect mechanisms:

1. **Redis cache** for the monthly summary calculation.
2. **Spring in-process transactional events**, which tie side effects to DB commits.
3. **Kafka**, which publishes `expense-created` domain events.

There is also a **scheduled job** (section 5).

## 1. Redis cache — `monthlySummary`

| Property | Value |
|---|---|
| Cache manager | `RedisCacheManager` (`config/RedisConfig`) |
| TTL | 10 minutes |
| Value serializer | `GenericJackson2JsonRedisSerializer` (JSON with type info) |
| Key | `categoryId + ':' + month` → stored as `monthlySummary::<id>:<YYYY-MM>` |
| Cached method | `MonthlySummaryCacheService.getMonthlySummary(categoryId, categoryName, budgetLimit, month)` |
| Pattern | Cache-aside via `@Cacheable` |

### Read path

```mermaid
sequenceDiagram
    participant C as CategoryController
    participant CS as CategoryService
    participant MS as MonthlySummaryCacheService (proxy)
    participant R as Redis
    participant DB as PostgreSQL

    C->>CS: getMonthlySummary(id, month)
    CS->>DB: findByIdAndUser (ownership)
    CS->>MS: getMonthlySummary(id, name, limit, month)
    MS->>R: GET monthlySummary::id:month
    alt hit
        R-->>MS: JSON
    else miss
        MS->>DB: SUM(amount) WHERE category & month range
        MS->>MS: budgetExceeded = total > limit
        MS->>R: SET (TTL 10 min)
    end
    MS-->>C: MonthlySummaryResponse
```

### Invalidation matrix

| Action | Event published | Listener (AFTER_COMMIT) | Effect on cache |
|---|---|---|---|
| Create expense | `ExpenseCreatedEvent` | Kafka publisher only | **None** (see known gaps: the summary stays stale until the TTL expires) |
| Update expense | 2× `MonthlySummaryInvalidationEvent` (old + new category/month) | `MonthlySummaryCacheInvalidationListener` | Evict 2 keys |
| Delete expense | `MonthlySummaryInvalidationEvent` | `MonthlySummaryCacheInvalidationListener` | Evict 1 key |
| Update category | `MonthlySummaryCacheClearEvent` | `MonthlySummaryCacheClearListener` | Evict **all** keys (all users) |
| Delete category | `MonthlySummaryCacheClearEvent` | `MonthlySummaryCacheClearListener` | Evict **all** keys (all users) |

Category changes clear everything because `categoryName` and `budgetLimit` are stored inside the cached value but are not part of the key.

## 2. Spring transactional events

```mermaid
flowchart LR
    subgraph TX["@Transactional service method"]
        Save[repository.save / delete] --> Pub[eventPublisher.publishEvent]
    end
    Pub -.held until.-> Commit{Commit?}
    Commit -- yes --> L1[MonthlySummaryCacheInvalidationListener]
    Commit -- yes --> L2[MonthlySummaryCacheClearListener]
    Commit -- yes --> L3[ExpenseCreatedEventListener → Kafka]
    Commit -- rollback --> Drop[Listeners not called]
```

- `@TransactionalEventListener(phase = AFTER_COMMIT)` runs the listener on the same thread **after** the transaction commits.
- If the process crashes between the commit and the listener, the side effect is lost (no outbox). For cache eviction the TTL limits the damage. For Kafka the event is lost.

## 3. Kafka

| Item | Value |
|---|---|
| Broker | `apache/kafka:4.1.0`, single node, KRaft (`broker,controller`), `localhost:9092` |
| Topic | `expense-created` (created by the app on startup: 1 partition, replication factor 1) |
| Producer | `KafkaTemplate<String, ExpenseCreatedEvent>`, key = `categoryId` (String), value = JSON |
| Consumer | `ExpenseEventConsumer`, group `expense-tracker-group`, `auto-offset-reset=earliest` |
| Consumer action | Logs `expenseId, categoryId, amount` (**no business processing yet**) |
| Message schema | `{ "expenseId": Long, "categoryId": Long, "amount": BigDecimal, "date": "YYYY-MM-DD", "description": String }` |

```mermaid
sequenceDiagram
    participant UI as React
    participant ES as ExpenseService
    participant DB as PostgreSQL
    participant L as ExpenseCreatedEventListener
    participant K as Kafka (expense-created)
    participant CN as ExpenseEventConsumer

    UI->>ES: POST /api/expenses
    ES->>DB: INSERT expense
    ES->>ES: publishEvent(ExpenseCreatedEvent)
    ES-->>UI: 201 ExpenseResponse
    Note over ES,DB: transaction commits
    L->>K: send(key=categoryId, value=event)
    K-->>CN: poll
    CN->>CN: log.info(...)
```

Kafka settings are defined twice: in `application.properties` (`spring.kafka.*`) and in the custom `KafkaConfig` / `KafkaConsumerConfig` beans. The custom beans set their own bootstrap server (`localhost:9092`) and serializers, so for these factories the **Java config wins**.

## 4. Where Kafka is ready to be extended

The consumer is a placeholder. Natural consumers of `expense-created`, if you want them:
- budget-threshold notifications
- updating a pre-aggregated monthly totals table
- audit logs and analytics

(These are not implemented; they are listed only to show where the hook is.)

## 5. Scheduled job

| Item | Value |
|---|---|
| Class | `scheduler/ExpenseSummaryScheduler` |
| Enabled by | `@EnableScheduling` on the application class |
| Cron | `0 0 0 * * *`: daily at midnight, JVM default time zone |
| Work | `calculateTotalForDate(yesterday)` across **all users** → log line `Daily expense summary: date=..., totalExpenses=...` |
| Output | Log only (no DB write, no notification) |
