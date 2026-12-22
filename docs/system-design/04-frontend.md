# 04 — Frontend

Location: `frontend/` (React 19 + TypeScript + Vite + Tailwind CSS 4).

## 1. Structure

```text
frontend/src/
├── main.tsx              # Renders <AuthProvider><App/></AuthProvider> in StrictMode
├── App.tsx               # Route table (BrowserRouter)
├── index.css / App.css   # Tailwind entry + styles
├── context/
│   └── AuthContext.tsx   # isAuthenticated, login(token), logout()
├── components/
│   ├── ProtectedRoute.tsx  # Redirects to /login if not authenticated
│   ├── Sidebar.tsx         # Nav: Dashboard / Expenses / Categories + Logout
│   ├── Topbar.tsx          # Shows username decoded from the JWT
│   └── StatCard.tsx        # Small KPI card
├── pages/
│   ├── Login.tsx
│   ├── Register.tsx
│   ├── Dashboard.tsx
│   ├── Expenses.tsx
│   └── Categories.tsx
├── services/
│   ├── api.ts              # Axios instance + JWT request / 401 response interceptors
│   ├── authService.ts
│   ├── categoryService.ts
│   └── expenseService.ts
├── types/
│   ├── auth.ts
│   ├── category.ts
│   └── expense.ts
└── utils/
    └── date.ts             # Local-time "YYYY-MM-DD" / "YYYY-MM" helpers
```

## 2. Routing (`App.tsx`)

| Path | Component | Protected |
|---|---|---|
| `/login` | `Login` | No |
| `/register` | `Register` | No |
| `/dashboard` | `Dashboard` | Yes |
| `/expenses` | `Expenses` | Yes |
| `/categories` | `Categories` | Yes |
| `/` | redirect → `/dashboard` | — |
| `*` | redirect → `/dashboard` | — |

```mermaid
flowchart LR
    Start((Open app)) --> Root["/"]
    Root --> Dash["/dashboard"]
    Dash --> PR{ProtectedRoute:<br/>token in localStorage?}
    PR -- no --> Login["/login"]
    PR -- yes --> DashPage[Dashboard]
    Login -- "Create account" --> Register["/register"]
    Register -- "success (token)" --> DashPage
    Login -- "success" --> DashPage
    DashPage -- Sidebar --> Exp[Expenses]
    DashPage -- Sidebar --> Cat[Categories]
    Exp -- "Back to Dashboard" --> DashPage
    Cat -- "Back to Dashboard" --> DashPage
    DashPage -- Logout --> Login
```

## 3. State management

- **Auth state:** React Context (`AuthContext`). `isAuthenticated` starts as `!!localStorage.getItem("token")`. `login(token)` saves the token; `logout()` removes it.
- **Page data:** local `useState` + `useEffect` in each page. There is no global store (no Redux or React Query) and no client-side cache. Each page refetches after a create, update or delete.
- **Username display:** `Topbar` and `Dashboard` base64-decode the JWT payload and read `sub`.

## 4. API layer

`services/api.ts`:
- Axios instance with `baseURL: "http://localhost:8080/api"` (hard-coded) and JSON content type.
- **Request interceptor:** adds `Authorization: Bearer <token>` when a token is in `localStorage`.
- **Response interceptor:** a 401 from any non-`/auth/` call removes the token and redirects to `/login`.
- On page load, `AuthContext` treats a token whose `exp` has passed as logged out and removes it.

| Service function | HTTP call |
|---|---|
| `authService.login` | `POST /auth/login` |
| `authService.register` | `POST /auth/register` |
| `categoryService.getCategories` | `GET /categories` |
| `categoryService.getCategoryById` | `GET /categories/{id}` |
| `categoryService.createCategory` | `POST /categories` |
| `categoryService.updateCategory` | `PUT /categories/{id}` |
| `categoryService.deleteCategory` | `DELETE /categories/{id}` |
| `categoryService.getExpensesByCategory` | `GET /categories/{id}/expenses` (defined, not used by any page) |
| `categoryService.getMonthlySummary` | `GET /categories/{id}/monthly-summary?month=YYYY-MM` |
| `expenseService.getExpenses(page, size, categoryId?)` | `GET /expenses?page&size[&categoryId]` |
| `expenseService.getExpenseById` | `GET /expenses/{id}` |
| `expenseService.createExpense` | `POST /expenses` |
| `expenseService.updateExpense` | `PUT /expenses/{id}` |
| `expenseService.deleteExpense` | `DELETE /expenses/{id}` |

## 5. Pages

### Login
Username/password form → `login()` → saves the token → navigates to `/dashboard`. On failure the server's message (e.g. "Invalid username or password") is shown in a red box. A "Continue with Google" button starts the OAuth2 flow.

### Register
Client-side validation that mirrors the backend rules (username 3–30 chars `[a-zA-Z0-9_]`; password 8–100 chars with upper, lower, digit and special `@#$%^&*!`; confirm password). On success the token from the response logs the user in and navigates to `/dashboard`. Server error messages are shown.

### Dashboard
Layout: `Sidebar` + `Topbar` + content.

Data loading:
1. In parallel: `getExpenses(0, 3, undefined, ["date,desc", "id,desc"])` and `getCategories()`. The current month comes from `utils/date.ts` (local time, not UTC).
2. For every category: `getMonthlySummary(categoryId, currentMonth)`.
3. Adds up `monthlyTotal` and `budgetLimit` across categories → "Total Expenses (this month)", "Monthly Budget", and the used percentage bar (red when > 100 %).
4. Chart: for the selected year (dropdown with 2024, 2025, 2026), and for **each of 12 months × each category**, it calls `getMonthlySummary` and plots the summed spending as a Recharts `BarChart`.
5. "Category Budget Status": each category shows `✓ Within Budget` or `⚠ Budget Exceeded`.
6. "Recent Expenses": the 3 newest expenses (sorted by date, then id, descending).

```mermaid
sequenceDiagram
    participant D as Dashboard
    participant API as Backend
    par
        D->>API: GET /expenses?page=0&size=10
    and
        D->>API: GET /categories
    end
    loop each category (current month)
        D->>API: GET /categories/{id}/monthly-summary?month=YYYY-MM
    end
    loop 12 months × each category (selected year)
        D->>API: GET /categories/{id}/monthly-summary?month=YYYY-MM
    end
    Note over D,API: N categories → 2 + 13·N requests per dashboard load
```

### Expenses
Table of expenses (10 per page) with Previous/Next pagination from `totalPages`. Add/Edit form (amount, date, category select, description; the UI requires every field). Delete asks for `window.confirm`. Reloads the list after every change. Filters supported by the backend (date/amount range) are not exposed in the UI.

### Categories
Table of categories with their monthly budget. Add/Edit form (name, budget ≥ 0). Delete asks for confirmation; the backend refuses (409) if the category has expenses, and the UI then shows "Unable to delete category."

## 6. Styling / UX conventions

- Tailwind utility classes only. Slate neutrals with indigo-600 as the primary colour.
- Currency is shown as `₹` with the `en-IN` locale format.
- Sidebar is hidden below the `md` breakpoint. Expenses and Categories pages have no sidebar; they use a "Back to Dashboard" link instead.

## 7. Build & run

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173
npm run build    # tsc -b && vite build → frontend/dist
npm run lint
```
