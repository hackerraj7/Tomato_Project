# Tomato Live — Phase 12 Monorepo Audit & Security Review

## Summary of Findings & Fixes

| Severity | Area | Finding | Resolution |
|---|---|---|---|
| **Critical** | `docker-compose.yml` | Backend container omitted env vars added in Phases 2–11 (`JWT_SECRET`, `PAYMENT_WEBHOOK_SECRET`, `RIDER_LOCATION_*`, `DISPATCH_*`, `TRACKING_*`, `AI_SUPPORT_*`, `ADMIN_ANALYTICS_*`) and lacked a persistent `uploads_data` volume. | Updated `docker-compose.yml` to forward every config variable cleanly and mount `uploads_data:/app/uploads`. |
| **High** | `infrastructure/docker/nginx.conf` | Missing `client_max_body_size 6m;` (Nginx defaults to `1m`, blocking 5 MB restaurant/menu uploads) and missing explicit SSE keep-alive timeout (`proxy_read_timeout 1800s;`, `proxy_cache off;`, `Connection ""`). | Fixed in `nginx.conf`. |
| **Medium** | `frontend/vite.config.ts` | Single production JS bundle exceeded 900 kB (`>500 kB` Vite warning). | Added `manualChunks` (`vendor-react`, `vendor-query`, `vendor-forms`, `vendor-ui`). |
| **Medium** | Observability | Missing HTTP correlation/request ID propagation for structured log tracing. | Added `CorrelationIdFilter` binding `X-Request-ID` to SLF4J MDC and echoing it on responses. |
| **Medium** | CI/CD & Prod | Missing automated CI workflow and production Docker resource/TLS override. | Added `.github/workflows/ci.yml` and `docker-compose.prod.yml`. |
| **Medium** | Load Testing | `simulator/` only held a placeholder README. | Added zero-dependency Node 22 load simulator `simulator/load-test.mjs` reporting throughput, error rate, p50/p95/p99 latency. |

## Security Checklist Review

- **JWT & Refresh Tokens:** Short-lived HS256 access tokens (`900s`) kept in memory; HttpOnly `SameSite` refresh cookie hashed with SHA-256 + family reuse detection (`CsrfOriginValidationFilter`).
- **Passwords & Reset:** BCrypt (strength 12); single-use hashed expiring reset tokens; non-enumerating forgot-password responses.
- **RBAC & Ownership:** Enforced in `SecurityConfig` + method annotations + service-level ownership verification across customer, restaurant, rider, dispatch, tracking, support, and admin APIs.
- **Payment Integrity:** Exact raw-body HMAC-SHA256 verification (`X-Signature: t=<ts>,v1=<hex>`), constant-time compare, timestamp freshness window, unique `event_id` idempotency, `BigDecimal` math.
- **Concurrency & Data Integrity:** `UNIQUE(customer_id, idempotency_key)` on orders, `@Version` + `PESSIMISTIC_WRITE` on order transitions, deadlock-free lock ordering (`Rider → Offer → Order → DispatchJob`) + partial unique indexes (`uq_rider_offers_active_order`, `uq_rider_assignments_active_order`).
- **Uploads:** Magic-byte validation + 5 MB cap + `X-Content-Type-Options: nosniff`.
- **AI Safety & Privacy:** Strictly read-only allowlisted tools, prompt-injection detection, output secret filtering, customer ownership check, no card/token logging.
- **Rider & SSE Privacy:** `GET /api/orders/{id}/track` authenticated via `Authorization` header (never tokens in URL query strings); rider identity/coordinates hidden before assignment and cleared after terminal status.
- **Audit Logging:** Immutable `admin_audit_logs` records restaurant approvals/rejections/reactivations, rider verifications/suspensions, and support summary oversight.
- **Open Items for Live Deployment:** Run `mvn test`, `docker compose up --build`, Playwright browser E2E tests, and live load benchmarks against a real PostgreSQL+PostGIS+Redis host before production cutover.
