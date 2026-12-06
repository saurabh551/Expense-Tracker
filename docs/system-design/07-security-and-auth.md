# 07 — Security & Authentication

## 1. Overview

| Concern | Implementation |
|---|---|
| Password storage | BCrypt (`BCryptPasswordEncoder`) |
| API authentication | Stateless JWT, `Authorization: Bearer <token>` |
| Token | HMAC-SHA signed (jjwt, key from `JWT_SECRET`), `sub=username`, `iat`, `exp` = 1 h |
| Social login | Google OAuth2 / OIDC (scopes `openid, profile, email`) |
| Session | `IF_REQUIRED`: only used during the OAuth2 handshake |
| CSRF | Disabled (the API uses header tokens, not cookies) |
| CORS | Origin `http://localhost:5173`; methods GET/POST/PUT/DELETE/OPTIONS; all headers; credentials allowed |
| Authorization | Every `/api/**` route except `/api/auth/**` must be authenticated. There are no role-based rules (every user has `ROLE_USER`). |
| Data isolation | Service layer: every lookup is scoped to the current user (`findByIdAndUser`, `findByIdAndCategoryUser`, `belongsToUser` spec) |
| Unauthenticated `/api/**` | 401 JSON (custom entry point), not a redirect to Google |
| Form login / HTTP Basic | Disabled |

## 2. Security filter chain (order of what happens)

```mermaid
flowchart TB
    Req[Incoming request] --> CORS[CORS filter]
    CORS --> JWT[JwtAuthenticationFilter]
    JWT -->|"Bearer header present & valid"| SetCtx[Set SecurityContext<br/>principal = UserDetails]
    JWT -->|"missing / invalid"| NoCtx[Continue unauthenticated]
    SetCtx --> AuthZ
    NoCtx --> AuthZ{authorizeHttpRequests}
    AuthZ -->|"/api/auth/**, /oauth2/**, /login/oauth2/**,<br/>swagger, /actuator/health, metrics, prometheus"| Permit[permitAll]
    AuthZ -->|"/api/** or anything else"| NeedAuth{authenticated?}
    NeedAuth -- yes --> Controller
    NeedAuth -- "no, path /api/**" --> E401[401 JSON]
    NeedAuth -- "no, other path" --> OAuth[Redirect to OAuth2 login]
```

## 3. Username / password flow

```mermaid
sequenceDiagram
    autonumber
    participant UI as React (Login/Register)
    participant AC as AuthController
    participant AS as AuthService
    participant DB as PostgreSQL
    participant JS as JwtService

    rect rgb(240,240,255)
    Note over UI,JS: Register
    UI->>AC: POST /api/auth/register {username, password}
    AC->>AC: @Valid RegisterRequest
    AC->>AS: register()
    AS->>DB: existsByUsername?
    AS->>AS: BCrypt hash
    AS->>DB: INSERT users (provider=LOCAL, role=USER)
    AS->>JS: generateToken(username)
    AC-->>UI: 201 {token, id, username, message}
    end

    rect rgb(240,255,240)
    Note over UI,JS: Login
    UI->>AC: POST /api/auth/login
    AC->>AS: login()
    AS->>DB: findByUsername
    AS->>AS: BCrypt matches?
    AS->>JS: generateToken(username)
    AC-->>UI: 200 {token, message}
    end

    UI->>UI: localStorage.setItem("token")
    UI->>UI: navigate("/dashboard")
```

## 4. Google OAuth2 flow (backend side)

```mermaid
sequenceDiagram
    autonumber
    participant Br as Browser
    participant BE as Spring Boot :8080
    participant G as Google
    participant H as OAuth2SuccessHandler
    participant DB as PostgreSQL
    participant FE as React :5173

    Br->>BE: GET /oauth2/authorization/google
    BE-->>Br: 302 → Google consent (session created)
    Br->>G: login + consent
    G-->>Br: 302 → /login/oauth2/code/google?code=...
    Br->>BE: GET /login/oauth2/code/google
    BE->>G: exchange code → tokens + userinfo
    BE->>H: onAuthenticationSuccess(email, name, sub)
    H->>DB: findByProviderAndProviderId("GOOGLE", sub)
    alt not found
        H->>DB: INSERT user (username = name_xxxxxxxx, email, provider=GOOGLE, password=null)
    end
    H->>H: generate app JWT
    H-->>Br: 302 → http://localhost:5173/oauth2/success?token=<jwt>
    Br->>FE: load /oauth2/success
```

> The frontend has **no `/oauth2/success` route and no Google button**. Today this flow ends on the frontend's catch-all route, and the token in the URL is never saved. See [10-known-gaps.md](10-known-gaps.md).

## 5. Data isolation model

```mermaid
flowchart LR
    Ctx[SecurityContext<br/>username] --> U[UserRepository.findByUsername]
    U --> CQ["CategoryRepository.findByIdAndUser(id, user)"]
    U --> EQ["ExpenseRepository.findByIdAndCategoryUser(id, user)"]
    U --> ES["ExpenseSpecification.belongsToUser(user)<br/>(category.user = user)"]
    CQ -->|empty| NF[404 Not Found]
    EQ -->|empty| NF
```

- The monthly summary cache key (`categoryId:month`) has **no user id** in it. Isolation depends on `CategoryService.getMonthlySummary` checking ownership **before** it reads the cache. Keep that order if you refactor this code.
- `ExpenseRepository.calculateMonthlyTotal` and `calculateTotalForDate` are **not** scoped to a user. Only call them after an ownership check, or for system-wide jobs.

## 6. Secrets & configuration

All secrets come from environment variables. None are committed:

| Variable | Used by |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | Datasource |
| `JWT_SECRET` | `JwtService` HMAC key (jjwt requires at least 256 bits, i.e. 32+ bytes) |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | OAuth2 client registration `google` |

`.gitignore` and `.dockerignore` exclude `.env` and `.env.*` (but not `.env.example`).
