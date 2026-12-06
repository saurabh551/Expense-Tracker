# 05 — Data Model

Database: **PostgreSQL hosted on Supabase** (connected through the Supabase session pooler). Hibernate creates and alters the schema itself (`spring.jpa.hibernate.ddl-auto=update`). There are no migration scripts (Flyway/Liquibase) in the repo, so the JPA entities are the source of truth for the schema.

## 1. ER diagram

```mermaid
erDiagram
    USERS ||--o{ CATEGORIES : owns
    CATEGORIES ||--o{ EXPENSES : contains

    USERS {
        bigint id PK "identity"
        varchar username "NOT NULL, UNIQUE"
        varchar password "nullable (null for Google users), BCrypt hash"
        varchar email "UNIQUE, nullable"
        varchar provider "LOCAL | GOOGLE"
        varchar provider_id "Google 'sub' claim"
        varchar role "NOT NULL, default USER"
    }

    CATEGORIES {
        bigint id PK "identity"
        varchar name "NOT NULL, length 100"
        numeric budget_limit "NOT NULL"
        bigint user_id FK "NOT NULL -> users.id"
    }

    EXPENSES {
        bigint id PK "identity"
        numeric amount "NOT NULL"
        date date "NOT NULL"
        varchar description "length 500, nullable"
        bigint category_id FK "NOT NULL -> categories.id"
    }
```

## 2. Tables

### `users` (`entity/User`)
| Column | Type (JPA) | Constraints | Notes |
|---|---|---|---|
| id | Long | PK, `IDENTITY` | |
| username | String | NOT NULL, UNIQUE | For Google users: name in lowercase without spaces + `_` + 8 hex chars |
| password | String | nullable | BCrypt hash; `null` for Google users |
| email | String | UNIQUE | Set only for Google users |
| provider | String | | `LOCAL` (registration) or `GOOGLE` |
| provider_id | String | | Google subject id |
| role | String | NOT NULL, default `USER` | Mapped to authority `ROLE_USER` |

### `categories` (`entity/Category`)
| Column | Type | Constraints |
|---|---|---|
| id | Long | PK, `IDENTITY` |
| name | String(100) | NOT NULL |
| budget_limit | BigDecimal | NOT NULL |
| user_id | FK → users.id | NOT NULL, `ManyToOne(LAZY)` |
| — | | **UNIQUE (user_id, name)** as `uk_categories_user_name` |

### `expenses` (`entity/Expense`)
| Column | Type | Constraints |
|---|---|---|
| id | Long | PK, `IDENTITY` |
| amount | BigDecimal | NOT NULL |
| date | LocalDate | NOT NULL |
| description | String(500) | nullable |
| category_id | FK → categories.id | NOT NULL, `ManyToOne(LAZY)` |

## 3. Relationships and ownership

- `User 1 — * Category` and `Category 1 — * Expense`. Both are **unidirectional `@ManyToOne`**; the entities have no `@OneToMany` collections.
- **An expense's owner is derived**: `expense.category.user`. Every expense query filters on that path.
- No cascade rules. Deleting a category with expenses is blocked in the service layer, which returns 409.

## 4. Key queries

| Purpose | Query |
|---|---|
| Monthly total for a category | `SELECT COALESCE(SUM(e.amount),0) FROM Expense e WHERE e.category.id = :categoryId AND e.date >= :start AND e.date < :end` |
| Daily total (scheduler) | `SELECT COALESCE(SUM(e.amount),0) FROM Expense e WHERE e.date = :date` (all users) |
| Filtered expense list | Specification: `category.user = :user` AND optional `category.id`, `date` range, `amount` range + `Pageable` |

## 5. Indexes

Only the indexes implied by the constraints above exist: PKs, `users.username` unique, `users.email` unique, and `categories (user_id, name)` unique. **There is no explicit index** on `expenses.category_id` or `expenses.date`; those are the columns the monthly-total and filter queries use. Whether PostgreSQL has one depends on what Hibernate generated; PostgreSQL does not create indexes for foreign keys automatically.

## 6. Cached data (Redis)

| Cache name | Key | Value | TTL |
|---|---|---|---|
| `monthlySummary` | `"<categoryId>:<YYYY-MM>"` (Spring prefixes keys with `monthlySummary::`) | JSON of `MonthlySummaryResponse` | 10 min |
