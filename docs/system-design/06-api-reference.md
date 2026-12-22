# 06 — API Reference

Base URL (local): `http://localhost:8080`
All application endpoints are under **`/api`**. Content type is JSON.
Protected endpoints need `Authorization: Bearer <jwt>`. Without a valid token, `/api/**` returns:

```json
{ "status": 401, "error": "UNAUTHORIZED", "message": "Authentication required" }
```

Live OpenAPI docs while the app is running: `/swagger-ui.html` and `/v3/api-docs`.

## Endpoint summary

| Method | Path | Auth | Success | Description |
|---|---|---|---|---|
| POST | `/api/auth/register` | public | 201 | Create a local user and return a JWT |
| POST | `/api/auth/login` | public | 200 | Return a JWT |
| GET | `/oauth2/authorization/google` | public | 302 | Start Google login (Spring Security default) |
| GET | `/login/oauth2/code/google` | public | 302 | Google callback → redirect to the frontend with the token |
| POST | `/api/categories` | JWT | 201 | Create category |
| GET | `/api/categories` | JWT | 200 | List my categories |
| GET | `/api/categories/{id}` | JWT | 200 | Get one category |
| PUT | `/api/categories/{id}` | JWT | 200 | Update category |
| DELETE | `/api/categories/{id}` | JWT | 204 | Delete category (409 if it has expenses) |
| GET | `/api/categories/{id}/expenses` | JWT | 200 | All expenses of a category (not paginated) |
| GET | `/api/categories/{id}/monthly-summary?month=YYYY-MM` | JWT | 200 | Monthly total vs. budget (cached) |
| POST | `/api/expenses` | JWT | 201 | Create expense |
| GET | `/api/expenses` | JWT | 200 | Paginated, filterable list |
| GET | `/api/expenses/{id}` | JWT | 200 | Get one expense |
| PUT | `/api/expenses/{id}` | JWT | 200 | Update expense |
| DELETE | `/api/expenses/{id}` | JWT | 204 | Delete expense |
| GET | `/api/notifications` | JWT | 200 | My 20 latest budget alerts + unread count |
| PUT | `/api/notifications/{id}/read` | JWT | 204 | Mark one alert as read |
| PUT | `/api/notifications/read-all` | JWT | 204 | Mark all my alerts as read |
| GET | `/actuator/health` | public | 200 | Health |
| GET | `/actuator/metrics`, `/actuator/metrics/jvm.memory.used` | public | 200 | Metrics |
| GET | `/actuator/prometheus` | public | 200 | Prometheus scrape endpoint |
| GET | `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**` | public | 200 | API docs |

---

## Auth

### `POST /api/auth/register`
Request:
```json
{ "username": "john_doe", "password": "Secret@123" }
```
Rules: username 3–30 characters, `^[a-zA-Z0-9_]+$`; password 8–100 characters with at least one uppercase letter, one lowercase letter, one digit, and one of `@#$%^&*!`.

201 response (`AuthResponse`):
```json
{ "token": "<jwt>", "id": 1, "username": "john_doe", "message": "User registered successfully" }
```
Errors: 400 validation; 409 `"Username already exists"`.

### `POST /api/auth/login`
Request:
```json
{ "username": "john_doe", "password": "Secret@123" }
```
200 response (a plain map, **not** `AuthResponse`):
```json
{ "token": "<jwt>", "message": "Login successful" }
```
Errors: 400 `"Invalid username or password"`, 400 validation.

JWT: subject = username, expires after 1 hour, signed with HMAC using `JWT_SECRET`.

---

## Categories

### `POST /api/categories` · `PUT /api/categories/{id}`
Request (`CategoryRequest`):
```json
{ "name": "Food", "budgetLimit": 5000 }
```
Response (`CategoryResponse`):
```json
{ "id": 1, "name": "Food", "budgetLimit": 5000 }
```
Errors: 400 validation; 400 `"Category already exists for this user."`; 404 if the category is not found or not owned by you.
Side effect of PUT: clears the **entire** `monthlySummary` cache after commit.

### `GET /api/categories`
Returns `CategoryResponse[]` for the current user.

### `DELETE /api/categories/{id}`
204 on success. 409 `"Cannot delete category because it has existing expenses."`. 404 if not found.
Side effect: clears the entire `monthlySummary` cache after commit.

### `GET /api/categories/{id}/expenses`
Returns `ExpenseResponse[]` (not paginated). 404 if the category is not yours.

### `GET /api/categories/{id}/monthly-summary?month=2026-08`
Response (`MonthlySummaryResponse`):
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
- Ownership is checked on every call, then the result is read from or written to Redis (`monthlySummary::1:2026-08`, TTL 10 minutes).
- A missing `month` returns 400 `"Required parameter 'month' is missing"`; a malformed one (e.g. `2026-13`) returns 400 with the expected format.

---

## Expenses

### `POST /api/expenses` · `PUT /api/expenses/{id}`
Request (`ExpenseRequest`):
```json
{ "amount": 1500, "date": "2026-08-20", "description": "Dinner", "categoryId": 1 }
```
Response (`ExpenseResponse`):
```json
{ "id": 10, "amount": 1500, "date": "2026-08-20", "description": "Dinner", "categoryId": 1, "categoryName": "Food" }
```
Errors: 400 validation (amount ≥ 0.01, date and categoryId required, description ≤ 500 characters); 404 if the category or expense is not yours.
Side effects:
- POST / PUT → in the same transaction, writes an `ExpenseEvent` (CREATED / UPDATED) to the outbox; it reaches Kafka topic `expense-events` (key = categoryId) within ~1 s. The budget-alert consumer may then create a notification.
- POST → after commit, evicts the cached monthly summary for that (category, month).
- PUT → after commit, evicts the cached monthly summary for the old (category, month) and the new one.

### `GET /api/expenses`
Query parameters (all optional):

| Param | Type | Meaning |
|---|---|---|
| `page` | int | 0-based page index (Spring default 0) |
| `size` | int | Page size (Spring default 20) |
| `sort` | string | e.g. `date,desc` (Spring `Pageable` standard; the frontend does not send it) |
| `categoryId` | long | Only this category |
| `fromDate` | `YYYY-MM-DD` | `date >= fromDate` |
| `toDate` | `YYYY-MM-DD` | `date <= toDate` |
| `minAmount` | decimal | `amount >= minAmount` |
| `maxAmount` | decimal | `amount <= maxAmount` |

Response: Spring Data `Page<ExpenseResponse>`, e.g.
```json
{
  "content": [ { "id": 10, "amount": 1500, "date": "2026-08-20", "description": "Dinner", "categoryId": 1, "categoryName": "Food" } ],
  "totalElements": 1, "totalPages": 1, "number": 0, "size": 10,
  "first": true, "last": true, "numberOfElements": 1, "empty": false
}
```
(The exact page JSON depends on Spring Data's page serialization settings. The frontend reads `content` and `totalPages`.)

### `DELETE /api/expenses/{id}`
204. Side effects: writes a DELETED `ExpenseEvent` to the outbox; evicts the cached monthly summary for that (category, month) after commit.

---

## Notifications

Budget alerts are created asynchronously by the Kafka consumer `budget-alert-service`, so they can appear a second or two after the expense request returns.

### `GET /api/notifications`
```json
{
  "notifications": [
    {
      "id": 3,
      "type": "BUDGET_EXCEEDED",
      "categoryId": 1,
      "categoryName": "Food",
      "month": "2026-12",
      "message": "Food is over budget for 2026-12: spent ₹5600.00 of ₹5000.00.",
      "monthlyTotal": 5600.00,
      "budgetLimit": 5000.00,
      "read": false,
      "createdAt": "2026-12-23T10:15:31Z"
    }
  ],
  "unreadCount": 1
}
```

### `PUT /api/notifications/{id}/read` · `PUT /api/notifications/read-all`
204. 404 if the notification is not yours. (PUT, not PATCH, because CORS allows only GET/POST/PUT/DELETE/OPTIONS.)

---

## Error format

```json
{
  "timestamp": "2026-12-06T10:15:30",
  "status": 400,
  "error": "BAD_REQUEST",
  "message": "Validation failed",
  "errors": { "amount": "Amount must be greater than 0" }
}
```

| Status | When |
|---|---|
| 400 | Bean validation failed; `IllegalArgumentException` (duplicate category, bad login); missing or wrongly typed parameter; unparseable date/month; malformed JSON body |
| 401 | `/api/**` without a valid JWT |
| 404 | `ResourceNotFoundException` (missing, or owned by another user) |
| 409 | `IllegalStateException` (deleting a category with expenses) |
| 500 | Any other exception (generic message) |
