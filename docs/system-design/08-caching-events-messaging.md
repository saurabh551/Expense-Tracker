# 08 — Caching, Events & Messaging

This project has three async/side-effect mechanisms:

1. **Redis cache** for the monthly summary calculation.
2. **Spring in-process transactional events**, which tie side effects to DB commits.
3. **Kafka**, which carries `expense-events` (CREATED / UPDATED / DELETED) through a transactional outbox to two consumer groups.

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
| Create expense | `MonthlySummaryInvalidationEvent` | `MonthlySummaryCacheInvalidationListener` | Evict 1 key |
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
    Commit -- rollback --> Drop[Listeners not called]
```

- `@TransactionalEventListener(phase = AFTER_COMMIT)` runs the listener on the same thread **after** the transaction commits.
- If the process crashes between the commit and the listener, the side effect is lost. For cache eviction the TTL limits the damage.
- Kafka events do **not** use this mechanism any more: they go through the transactional outbox (section 3), so a crash cannot lose them.

## 3. Kafka

### 3.1 Overview

| Item | Value |
|---|---|
| Broker | `apache/kafka:4.1.0`, single node, KRaft (`broker,controller`), `${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}` |
| Configuration | Spring Boot auto-configuration (`spring-boot-starter-kafka`) from `spring.kafka.*` in `application.properties`. `config/KafkaConfig` only adds topics and the error handler |
| Topic | `expense-events`: 3 partitions, replication factor 1, created on startup |
| Dead-letter topic | `expense-events.DLT`: 3 partitions (a failed record keeps its partition number) |
| Message key | `categoryId`: every event for a category goes to the same partition, so it is consumed in order |
| Message value | JSON string (`StringSerializer` / `StringDeserializer`); parsed by `ExpenseEventParser` |
| Producer guarantees | `acks=all`, `enable.idempotence=true` |
| Publishing | Transactional outbox: `outbox_events` table + `OutboxPublisher` (`@Scheduled`, every 1 s) |
| Consumer groups | `budget-alert-service` (creates budget alerts), `expense-activity-log` (logs every event) |
| Offset commit | `enable-auto-commit=false`, `listener.ack-mode=record`: committed after each record succeeds |
| Error handling | `DefaultErrorHandler`: 3 retries with exponential back-off (1 s, 2 s, 4 s), then `DeadLetterPublishingRecoverer` → `expense-events.DLT`. `InvalidEventException` skips the retries |
| Delivery semantics | At-least-once end to end; duplicates removed by the idempotent consumer (`processed_events`) |

### 3.2 Event contract (`event/ExpenseEvent`, schema version 1)

```jsonc
{
  "eventId": "3f2a1c9e-…",          // UUID, unique per event: the de-duplication key
  "eventType": "UPDATED",           // CREATED | UPDATED | DELETED
  "schemaVersion": 1,               // consumers reject versions they don't know
  "occurredAt": "2026-12-23T10:15:30Z",
  "userId": 7,
  "expenseId": 100,
  "categoryId": 1,
  "amount": 1500.00,
  "date": "2026-12-20",
  "description": "Dinner",
  "previousCategoryId": 2,          // UPDATED only
  "previousDate": "2026-11-30"      // UPDATED only
}
```

- **One topic for all event types** keeps ordering per category: a CREATED is never consumed after the DELETED of the same expense.
- **Evolution:** adding an optional field is non-breaking (consumers ignore unknown fields). A breaking change bumps `schemaVersion`.

### 3.3 End-to-end flow

```mermaid
sequenceDiagram
    autonumber
    participant UI as React
    participant ES as ExpenseService
    participant DB as PostgreSQL
    participant OP as OutboxPublisher (@Scheduled 1s)
    participant K as Kafka expense-events
    participant BA as BudgetAlertConsumer<br/>group budget-alert-service
    participant AL as ExpenseEventConsumer<br/>group expense-activity-log
    participant DLT as expense-events.DLT

    UI->>ES: POST / PUT / DELETE /api/expenses
    rect rgb(240,240,255)
    Note over ES,DB: one DB transaction
    ES->>DB: INSERT/UPDATE/DELETE expense
    ES->>DB: INSERT outbox_events (payload JSON, published_at = NULL)
    end
    ES-->>UI: 201 / 200 / 204
    OP->>DB: SELECT unpublished ORDER BY id LIMIT 100
    OP->>K: send(key = categoryId, value = JSON) and wait for ack
    OP->>DB: UPDATE published_at = now()
    par each consumer group gets every message
        K-->>BA: poll
        BA->>DB: processed_events has eventId? → skip
        BA->>DB: SUM(amount) for category + month
        BA->>DB: INSERT notification (80% / 100%) + processed_events (one transaction)
    and
        K-->>AL: poll
        AL->>AL: log.info(...)
    end
    Note over BA,DLT: on failure: retry 1s, 2s, 4s → publish to DLT, commit offset, continue
```

### 3.4 Reliability building blocks

| Problem | Where it can happen | Solution in this project |
|---|---|---|
| Event lost if the app crashes between DB commit and Kafka send | Producer side | **Transactional outbox**: event row is committed with the business row (`OutboxService.enqueue` is `@Transactional(propagation = MANDATORY)`) |
| Kafka down | Producer side | Outbox rows stay unpublished; `OutboxPublisher` retries every second, stops at the first failure to keep order, records `attempts` / `last_error` |
| Same event sent twice (crash after send, before marking published; consumer crash before offset commit) | Both sides | **Idempotent consumer**: `processed_events (event_id, consumer)` unique, saved in the same transaction as the notification |
| A message that can never be processed (bad JSON, unknown version) | Consumer side | Parsed in the listener → `InvalidEventException` → not retried → DLT. No "poison pill" loop |
| Temporary failure (e.g. DB timeout) | Consumer side | Retried 3× with exponential back-off, then DLT |
| Concurrent alerts for one category | Consumer side | Same key → same partition → one consumer thread; plus unique constraint `(category_id, budget_month, type)` on `notifications` |

### 3.5 Budget alert rule (`service/BudgetAlertService`)

- For CREATED and UPDATED events, read the **current** monthly total of the event's category from the database. Using the current total rather than event data makes late or repeated events harmless.
- `total > budget` → `BUDGET_EXCEEDED`; else `total ≥ 80% of budget` → `BUDGET_WARNING`.
- Each level fires at most **once per category per month**. No warning is created once the month is already over budget.
- DELETED events only lower the total, so they never create an alert.
- The UI shows alerts in a bell in the Topbar (`components/NotificationBell.tsx`), polling `GET /api/notifications` every 30 s.

### 3.6 Known limitations

- The outbox publisher assumes **one backend instance**. Several instances would need `SELECT … FOR UPDATE SKIP LOCKED` or a scheduler lock (ShedLock).
- Published outbox rows and `processed_events` rows are never cleaned up.
- Retries block the partition for up to ~7 s (in-memory back-off). Non-blocking retry topics (`@RetryableTopic`) would avoid that.
- Nothing consumes `expense-events.DLT` yet; inspect it with the CLI (section 4).

## 4. Inspecting Kafka (CLI)

```bash
K="docker exec -it expense-kafka /opt/kafka/bin"

# Topics, partitions, leaders
$K/kafka-topics.sh --bootstrap-server localhost:9092 --list
$K/kafka-topics.sh --bootstrap-server localhost:9092 --describe --topic expense-events

# End offset of each partition (= number of messages written)
$K/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic expense-events

# Watch messages live, with key, partition and offset
$K/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic expense-events \
  --from-beginning --property print.key=true --property print.partition=true --property print.offset=true

# Each group's committed offset and LAG (messages not yet processed)
$K/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group budget-alert-service
$K/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group expense-activity-log

# Dead letters (headers include the exception and original topic/partition/offset)
$K/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic expense-events.DLT \
  --from-beginning --property print.headers=true

# Send a poison pill on purpose: it should land in the DLT, and the consumer keeps running
$K/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic expense-events
> {not json
```

Database side:

```sql
SELECT id, event_type, message_key, attempts, published_at, last_error FROM outbox_events ORDER BY id DESC LIMIT 10;
SELECT * FROM processed_events ORDER BY id DESC LIMIT 10;
SELECT category_name, budget_month, type, message, is_read FROM notifications ORDER BY id DESC;
```

## 5. Scheduled job

| Item | Value |
|---|---|
| Class | `scheduler/ExpenseSummaryScheduler` |
| Enabled by | `@EnableScheduling` on the application class |
| Cron | `0 0 0 * * *`: daily at midnight, JVM default time zone |
| Work | `calculateTotalForDate(yesterday)` across **all users** → log line `Daily expense summary: date=..., totalExpenses=...` |
| Output | Log only (no DB write, no notification) |
