# Tomato Live

Full-stack food delivery, intelligent rider dispatch, and live tracking platform designed for city-scale throughput (~50,000 orders/day in one city).

> **Current status:** All 12 phases implemented (Phase 12 — Testing, Optimization & Deployment complete). See [docs/phase-tracker.md](docs/phase-tracker.md), [docs/audit-report.md](docs/audit-report.md), and [docs/operations-runbook.md](docs/operations-runbook.md).

## Product Overview

Tomato Live unifies four role-specific applications on a single modular monolith backend:

- **Customer (`/`)** — Discover restaurants, browse menus, manage cart, checkout, track deliveries live, and access AI order support.
- **Restaurant (`/restaurant`)** — Manage menu categories/availability, accept or reject incoming orders, track preparation, and signal readiness for dispatch.
- **Rider (`/rider`)** — Mobile-first app for availability toggles, delivery offers, GPS sharing, navigation, and active drops.
- **Admin (`/admin`)** — Live platform health, orders, fleet oversight, dispatch monitoring, and operational analytics.

## Technology Stack

| Layer | Technologies |
|---|---|
| Frontend | React 18.3, TypeScript 5.7 (strict), Vite 6, Tailwind CSS 3.4, Radix UI / shadcn foundation, Lucide React, React Router 7, TanStack Query 5, Zustand 5, React Hook Form 7, Zod 3, Axios |
| Backend | Java 21, Spring Boot 3.4.5, Spring Security 6, Spring Data JPA, Spring Validation, Flyway, Spring Actuator, SpringDoc OpenAPI 2.8.6 |
| Data & Infra | PostgreSQL 16 + PostGIS 3.4, Redis 7.4 (AOF enabled), Docker, Docker Compose, Nginx |
| Testing | JUnit 5, Mockito, Spring MockMvc, Testcontainers, Vitest, React Testing Library |

*(Leaflet + OpenStreetMap and native `EventSource` SSE are integrated when maps and live tracking begin in Phases 7 and 9.)*

## Repository Structure

```text
.
├── frontend/                  # React + TypeScript + Vite application
│   ├── public/                # Static assets (favicon)
│   └── src/
│       ├── app/               # App shell, providers, router
│       ├── assets/            # Static graphics and media
│       ├── components/        # ui/, common/, layout/
│       ├── config/            # Runtime environment wrapper
│       ├── hooks/             # TanStack Query hooks
│       ├── layouts/           # customer/, restaurant/, rider/, admin/
│       ├── lib/               # API client and class utilities
│       ├── pages/             # Role-specific page shells
│       ├── services/          # HTTP service modules
│       ├── stores/            # Zustand client stores
│       ├── styles/            # Design tokens and global CSS
│       ├── test/              # Vitest setup & tests
│       └── types/             # Shared TypeScript contracts
├── backend/                   # Java 21 + Spring Boot modular monolith
│   ├── src/main/java/com/tomato/
│   │   ├── TomatoApplication.java
│   │   ├── config/            # Security, CORS, OpenAPI, Redis, JPA auditing
│   │   ├── common/            # Health endpoint, API envelope, exception handler
│   │   └── {auth,customer,restaurant,menu,order,payment,rider,dispatch,tracking,support,admin}/
│   └── src/main/resources/
│       ├── application.yml
│       ├── application-dev.yml
│       └── db/migration/      # Flyway SQL migrations (V1__init_foundation.sql)
├── infrastructure/
│   ├── database/init/         # Docker Postgres PostGIS bootstrap script
│   └── docker/                # redis.conf and nginx.conf
├── simulator/                 # Reserved for GPS/load simulator (Phases 7–9)
├── docs/
│   ├── architecture.md
│   ├── development-guide.md
│   └── phase-tracker.md
├── docker-compose.yml
├── .env.example
└── .gitignore
```

## Prerequisites

For full containerized execution:
- **Docker** and **Docker Compose v2**

For independent local development:
- **Java 21** (JDK 21) and **Apache Maven 3.9+**
- **Node.js 22+** and **npm 10+**
- **PostgreSQL 16+** with **PostGIS** extension
- **Redis 7+**

## Environment Setup

1. Copy the root environment template:
   ```bash
   cp .env.example .env
   ```
   On Windows PowerShell:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Edit `.env` and set a local value for `POSTGRES_PASSWORD` (required by Docker Compose). Never commit `.env`.

## Running Everything with Docker Compose

```bash
docker compose up --build -d
```

Check container health:
```bash
docker compose ps
```

Stop services (preserving volumes):
```bash
docker compose down
```

### Docker Services & Default Ports

| Service | Container | Host Port | Notes |
|---|---|---|---|
| Frontend | `tomato-live-frontend` | `5173` | Nginx serving Vite build, proxying `/api` and `/docs` to backend |
| Backend | `tomato-live-backend` | `8080` | Spring Boot API + Swagger UI |
| PostgreSQL / PostGIS | `tomato-live-db` | `5432` | Database `tomato_live`, persistent volume `postgres_data` |
| Redis | `tomato-live-redis` | `6379` | AOF persistence, `noeviction` policy for future Streams |

## Running Frontend Independently

```bash
cd frontend
cp .env.example .env   # optional; Vite dev server proxies /api to localhost:8080
npm install
npm run dev
```

Available scripts:
- `npm run dev` — Start Vite dev server at `http://localhost:5173`
- `npm run build` — Type-check and build production bundle to `dist/`
- `npm run lint` — Run TypeScript strict check (`tsc --noEmit`)
- `npm test` — Run Vitest + React Testing Library suite

## Running Backend Independently

Set database and Redis environment variables matching your local services (or start only `db` and `redis` via `docker compose up -d db redis`):

```bash
cd backend
mvn spring-boot:run
```

Run backend tests (uses isolated `test` profile; does not require live Postgres/Redis):
```bash
cd backend
mvn test
```

## Phase 5: Payments & Webhook Verification

Tomato Live uses a pluggable `PaymentProvider` interface (`MockPaymentProvider` in development) with HMAC-SHA256 signed webhook verification over the **exact raw request body**.

### Environment Variables

Configure these in `.env` (see `.env.example`):

| Variable | Default / Example | Purpose |
|---|---|---|
| `PAYMENT_PROVIDER` | `MOCK` | Active payment provider implementation |
| `PAYMENT_WEBHOOK_SECRET` | `whsec_aiopen_r2_test` | Shared HMAC-SHA256 secret (use a strong random secret in production) |
| `PAYMENT_WEBHOOK_TOLERANCE_SECONDS` | `300` | Maximum allowed clock skew / replay window for `t=` timestamps |
| `PAYMENT_CURRENCY` | `INR` | Default order currency |

### Payment API Endpoints

| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` | `/api/payments/orders/{orderId}/intent` | `ROLE_CUSTOMER` | Create or reuse an idempotent `PENDING` payment intent (supports `Idempotency-Key`) |
| `GET` | `/api/payments/orders/{orderId}` | `ROLE_CUSTOMER` | Fetch payment status, restaurant-acceptance eligibility, and transaction history |
| `POST` | `/api/payments/webhook` | `X-Signature` HMAC | Public provider webhook endpoint verifying `t=<unix>,v1=<hex>` over `<timestamp>.<rawBody>` |
| `POST` | `/api/payments/orders/{orderId}/mock-complete` | `ROLE_CUSTOMER` (`!prod` only) | Dev helper that signs a mock event and executes the real `processSignedWebhook` pipeline |

### Webhook Contract

Header format:

```text
X-Signature: t=<unix-epoch-seconds>,v1=<lowercase-hex-hmac-sha256>
```

Signed payload string:

```text
<timestamp>.<exact-raw-json-body>
```

Example payload:

```json
{"id":"event-id-001","type":"payment.succeeded","data":{"order_id":"<order-uuid>","amount":250.00}}
```

### Local Mock Payment Testing

1. Create an order via `/customer/checkout` (`POST /api/orders`) and open `/customer/orders/{orderId}`.
2. Select a payment method (`UPI`, `CARD`, `NET_BANKING`, or `WALLET`) and click **Initiate Payment** — no card digits or CVV are collected or stored.
3. Either click the dev-only **Simulate Success / Failure** controls (which sign and route through `POST /api/payments/webhook`), or send a signed webhook directly:

```powershell
$secret = "whsec_aiopen_r2_test"
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
$body = '{"id":"evt_manual_001","type":"payment.succeeded","data":{"order_id":"<ORDER_UUID>","amount":250.00}}'
$payload = "$ts.$body"
$hmac = [System.Security.Cryptography.HMACSHA256]::new([System.Text.Encoding]::UTF8.GetBytes($secret))
$sig = ($hmac.ComputeHash([System.Text.Encoding]::UTF8.GetBytes($payload)) | ForEach-Object { $_.ToString("x2") }) -join ""
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/payments/webhook" `
  -Headers @{ "X-Signature" = "t=$ts,v1=$sig" } `
  -ContentType "application/json" -Body $body
```

On valid `payment.succeeded`, both `payments.status` and `orders.payment_status` become `SUCCEEDED`, while `orders.status` remains `PLACED` (eligible for restaurant acceptance in Phase 6). Duplicate `event_id` deliveries are ignored idempotently, and late `payment.failed` webhooks never downgrade an already `SUCCEEDED` order.

## Phase 6: Order Lifecycle & State Machine

Orders follow an authoritative, server-enforced state machine persisted in PostgreSQL with full audit history in `order_status_history`:

```text
PLACED → ACCEPTED → (PREPARING →) READY → PICKED_UP → DELIVERED
  │         │            │
  └─────────┴────────────┴──→ CANCELLED (terminal)
```

### Key Transition & Cancellation Rules
- **Payment gate:** Restaurants may only move `PLACED → ACCEPTED` when `payment_status` is `SUCCEEDED` (`PAID` kept for backward compatibility).
- **Restaurant rejection:** Requires a non-empty `reason` and transitions the order to `CANCELLED`.
- **Customer cancellation:** Allowed only while the order is still `PLACED`. Never permitted after `PICKED_UP`.
- **Paid cancellations:** Flag `refund_required = true` on the order without falsely marking `payment_status` as `REFUNDED` before provider confirmation.
- **Concurrency & events:** Transitions acquire a pessimistic row lock (`PESSIMISTIC_WRITE`), maintain JPA `@Version` optimistic locking (returning HTTP `409 Conflict` on races), write immutable `order_status_history` rows, and emit a post-commit `OrderStatusChangedEvent` (`TransactionPhase.AFTER_COMMIT`) ready for Phase 9 SSE/Redis fan-out.

### Lifecycle API Endpoints
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/api/restaurants/me/orders` | `ROLE_RESTAURANT` | Paginated kitchen order queue with optional `status` filter |
| `GET` | `/api/restaurants/me/orders/{orderId}` | `ROLE_RESTAURANT` | Full order snapshot and lifecycle timestamps |
| `GET` | `/api/restaurants/me/orders/{orderId}/history` | `ROLE_RESTAURANT` | Chronological status transition history |
| `POST` | `/api/restaurants/me/orders/{orderId}/accept` | `ROLE_RESTAURANT` | Accept paid `PLACED` order (`PLACED → ACCEPTED`) |
| `POST` | `/api/restaurants/me/orders/{orderId}/reject` | `ROLE_RESTAURANT` | Reject with mandatory reason (`→ CANCELLED`) |
| `PATCH` | `/api/restaurants/me/orders/{orderId}/status` | `ROLE_RESTAURANT` | Advance to `PREPARING`, `READY`, or `CANCELLED` |
| `GET` | `/api/orders/{id}/history` | `ROLE_CUSTOMER` | Customer order status audit history |
| `POST` | `/api/orders/{id}/cancel` | `ROLE_CUSTOMER` | Cancel `PLACED` order (optional reason) |

## Phase 7: Rider Management & GPS Location Ingestion

Riders manage their delivery profile, toggle shift availability, and stream GPS fixes approximately every **5 seconds** while online.

### Rider & GPS API Endpoints
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` | `/api/riders/me/profile` | `ROLE_RIDER` | Create rider profile (vehicle type, registration, capacity 1–10) |
| `GET` | `/api/riders/me` | `ROLE_RIDER` | Retrieve own profile, effective availability, and latest location |
| `PUT` | `/api/riders/me` | `ROLE_RIDER` | Update vehicle details and carrying capacity |
| `PATCH` | `/api/riders/me/availability` | `ROLE_RIDER` | Switch `OFFLINE`, `AVAILABLE`, or `BUSY` (requires GPS permission when going `AVAILABLE`) |
| `GET` | `/api/riders/me/orders` | `ROLE_RIDER` | Paginated orders assigned to the rider |
| `GET` | `/api/riders/{id}` | Self or `ADMIN` | Retrieve permitted rider info (blocks unauthorized GPS exposure) |
| `POST` | `/api/riders/{id}/location` | `ROLE_RIDER` (owner only) | Ingest GPS fix (`latitude`, `longitude`, `accuracy`, `speed`, `heading`, `timestamp`) |
| `GET` | `/api/admin/riders` | `ROLE_ADMIN` | List riders with optional status/verification filters |
| `PATCH` | `/api/admin/riders/{id}/verification` | `ROLE_ADMIN` | Update rider identity verification (`PENDING`/`VERIFIED`/`REJECTED`) |
| `PATCH` | `/api/admin/riders/{id}/suspension` | `ROLE_ADMIN` | Suspend or reactivate rider account |

### GPS Validation & Storage
- **Freshness & ordering:** Updates older than `60s` (`RIDER_LOCATION_MAX_STALENESS_SECONDS`) or >`30s` in the future are rejected (`400`), and out-of-order fixes (`timestamp <= current_location_at`) return `409 Conflict`.
- **Offline detection:** Riders with no server-received GPS ping within `60s` (`RIDER_LOCATION_OFFLINE_AFTER_SECONDS`) report `effectiveAvailabilityStatus = OFFLINE` and `dispatchEligible = false`.
- **Storage:** PostgreSQL (`riders` + `rider_location_history` with conditional PostGIS `geography(Point, 4326)` + GIST index) is the durable source of truth; Redis GEO (`riders:geo:active`) and a 120s TTL hash cache latest positions for fast reads.

### Local GPS Testing Example
```powershell
$body = @{
  latitude  = 17.3850
  longitude = 78.4867
  accuracy  = 10.5
  speed     = 5.2
  heading   = 90.0
  timestamp = (Get-Date).ToUniversalTime().ToString("o")
} | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/riders/<RIDER_UUID>/location" `
  -Headers @{ Authorization = "Bearer <RIDER_JWT>" } `
  -ContentType "application/json" -Body $body
```

## Phase 8: Asynchronous Dispatch Engine & Rider Assignment

When a restaurant marks an order `READY`, dispatch runs **outside the HTTP request** via a transactional outbox (`dispatch_outbox`) + Redis Streams (`dispatch:orders:ready`) + background worker (`DispatchWorkerScheduler`).

### Dispatch Flow & Guarantees
- **Single active offer:** At most one `PENDING` offer per order (`uq_rider_offers_active_order`), expiring in **30 seconds**.
- **Eligibility:** Rider must be `VERIFIED` (`DISPATCH_REQUIRE_VERIFIED_RIDER=true`), `AVAILABLE`, have a GPS fix ≤ `60s` old, have remaining `active_order_count < max_order_capacity`, and fall within the expanding radius (`3km → +2km → 10km` via Haversine/PostGIS).
- **Concurrency:** `acceptOffer` locks in fixed order (`Rider → Offer → Order → DispatchJob`) backed by `uq_rider_assignments_active_order` so double assignments and capacity overflows are impossible. Accepting leaves `order.status = READY` (pickup is a later action).
- **Expiry & recovery:** `DispatchWorkerScheduler` retries pending/failed outbox entries (dead-lettering after `5` attempts) and sweeps expired offers to try the next closest eligible rider.

### Dispatch API Endpoints
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/api/riders/{id}/offers` | `ROLE_RIDER` (owner) | Returns `{ "offers": [ { "offer_id", "order_id", ... } ] }` |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | `ROLE_RIDER` (owner) | Atomically assign order & update rider capacity |
| `POST` | `/api/riders/{id}/offers/{offerId}/decline` | `ROLE_RIDER` (owner) | Decline offer & immediately search next candidate |
| `GET` | `/api/restaurants/me/orders/{orderId}/dispatch` | `ROLE_RESTAURANT` | View dispatch status & assigned rider summary |
| `GET` | `/api/admin/dispatch/metrics` | `ROLE_ADMIN` | Live dispatch & offer outcome counters |
| `GET` | `/api/admin/dispatch/jobs` | `ROLE_ADMIN` | Paginated dispatch jobs with attempts & offers |
| `POST` | `/api/admin/dispatch/outbox/{outboxId}/retry` | `ROLE_ADMIN` | Safely retry a failed or dead-letter outbox event |

## Phase 9: Real-Time Order Tracking & Delivery ETA

Real-time updates stream over Server-Sent Events (`text/event-stream`) using an order-scoped `OrderTrackingHub` with monotonic sequence IDs, bounded emitters, 15s heartbeats, and automatic cleanup on terminal states.

### SSE & Tracking Endpoints
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `GET` | `/api/orders/{orderId}/track` | Owner / Assigned Rider / `ADMIN` | Opens SSE stream (`tracking_snapshot`, `order_status`, `rider_assigned`, `rider_location`, `eta_updated`, `heartbeat`, `tracking_ended`) |
| `GET` | `/api/orders/{orderId}/tracking/snapshot` | Owner / Assigned Rider / `ADMIN` | Fresh state snapshot for reconnect recovery |
| `GET` | `/api/orders/{orderId}/eta` | Owner / Assigned Rider / `ADMIN` | Distance-based delivery ETA with calculation timestamp and disclaimer |
| `POST` | `/api/riders/me/orders/{orderId}/pickup` | Assigned `ROLE_RIDER` | Confirm pickup (`READY → PICKED_UP`) via Phase 6 state machine |
| `POST` | `/api/riders/me/orders/{orderId}/deliver` | Assigned `ROLE_RIDER` | Confirm delivery (`PICKED_UP → DELIVERED`) and close tracking |

### ETA Assumptions & Privacy
- **Distance estimate:** Straight-line Haversine distance multiplied by `TRACKING_ROAD_FACTOR=1.35` divided by `TRACKING_AVG_SPEED_KMH=24.0` (clearly labeled `HAVERSINE_ROAD_APPROX` with a non-exact disclaimer).
- **Throttling:** Rider GPS moves must exceed `TRACKING_MIN_ETA_MOVE_METERS=100` before recalculating ETA.
- **Privacy:** Rider identity and coordinates are strictly hidden (`null`) before assignment and cleared after `DELIVERED` / `CANCELLED`. JWTs are sent via the `Authorization` header using `fetch()` streaming (never in URL query strings).

## Phase 10: AI-Powered Customer Support Assistant

A grounded, strictly read-only customer support assistant at `/customer/support` backed by persisted conversations (`support_conversations`, `support_messages`) and controlled backend order lookup tools.

### Support API Endpoints
| Method | Path | Auth | Purpose |
|---|---|---|---|
| `POST` | `/api/support/chat` | `ROLE_CUSTOMER` | Send message with optional `conversationId` & `orderId` |
| `GET` | `/api/support/conversations` | `ROLE_CUSTOMER` | List customer-owned support conversations |
| `GET` | `/api/support/conversations/{id}` | `ROLE_CUSTOMER` | Retrieve conversation messages (ownership enforced) |
| `POST` | `/api/support/conversations/{id}/messages` | `ROLE_CUSTOMER` | Send a follow-up message in an existing conversation |

### Safety & Grounding Controls
- **Allowlisted read-only tools:** `getOrderDetails`, `getOrderStatus`, `getPaymentStatus`, `getDeliveryTracking`, `getDeliveryETA`, `getRestaurantDetails` (all validate `order.customerId == authenticatedUser.id`).
- **Prompt injection defense:** Refuses secret/system-prompt extraction, SQL/shell execution, and mutation requests; flags `requiresHumanSupport = true`.
- **Delay classification:** Reports `RESTAURANT_NOT_ACCEPTED`, `RESTAURANT_PREPARATION_DELAY`, `WAITING_FOR_RIDER`, `RIDER_ASSIGNMENT_DELAY`, `RIDER_LOCATION_UNAVAILABLE`, `DELIVERY_IN_PROGRESS`, or honest `UNKNOWN` based purely on real timestamps and dispatch state.
- **Provider fallback:** `MockAiSupportProvider` runs locally (`AI_SUPPORT_PROVIDER=MOCK`) and acts as deterministic grounded fallback if an external LLM provider fails or returns unsafe output.

## Phase 11: Admin Dashboard, Analytics & Operations

All admin analytics use **database-side JPQL aggregation** in UTC with a configurable short TTL cache (`ADMIN_ANALYTICS_CACHE_TTL_SECONDS=30`) invalidated automatically on admin mutations.

### Admin Analytics & Operations Endpoints (`ROLE_ADMIN`)
| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/admin/dashboard/summary` | Real-time platform KPIs, orders, fleet, dispatch & payment totals |
| `GET` | `/api/admin/analytics/orders` | Orders over time, status breakdown, AOV, avg processing duration |
| `GET` | `/api/admin/analytics/revenue` | `SUCCEEDED` payment volume, confirmed refunds, net revenue, success/failure rates |
| `GET` | `/api/admin/analytics/restaurants` | Per-restaurant order & completion metrics |
| `GET` | `/api/admin/analytics/riders` | Rider delivery performance (no unnecessary precise GPS) |
| `GET` | `/api/admin/analytics/dispatch` | Dispatch job & offer outcome distributions |
| `GET` | `/api/admin/analytics/payments` | Payment counts & totals grouped by status |
| `GET` | `/api/admin/customers` | Paginated customer search with order count summary |
| `GET` | `/api/admin/orders` | Read-only order & dispatch state monitor |
| `GET` | `/api/admin/support/conversations` | Support summaries & escalations (audit-logged; no message bodies) |
| `GET` | `/api/admin/audit-logs` | Immutable audit log of admin approvals, suspensions & oversight |

## Phase 12: Testing, Optimization, CI/CD & Production Deployment

- **Audit & security review:** [docs/audit-report.md](docs/audit-report.md)
- **Backup, recovery & prod runbook:** [docs/operations-runbook.md](docs/operations-runbook.md)
- **CI pipeline:** `.github/workflows/ci.yml` (Java 21 Maven test/package, Node 22 lint/test/build, Docker image builds)
- **Production Compose override:** `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`
- **Load simulator (Node 22, zero dependencies):**
  ```bash
  BASE_URL=http://localhost:8080 TARGET_PATH=/api/health REQUESTS=200 CONCURRENCY=20 node simulator/load-test.mjs
  ```

## Evaluation Test Hooks & Dispatch Simulator

Enable automated actor provisioning only on isolated evaluation deployments (`EVAL_HOOKS_ENABLED=true`):

| Contract Endpoint | Purpose |
|---|---|
| `POST /api/eval/actors` | Provisions ready-to-use `riders`, `restaurants` (approved & open with a menu item), and `customers` (with default address) near `{"lat","lng"}`. Returns exact `{ "riders": [{"id","token","capacity"}], "restaurants": [{"id","token"}], "customers": [{"id","token"}] }`. Gated by `EVAL_HOOKS_ENABLED=true`. |
| `POST /api/orders/{id}/status` | Unified role-validated state transition endpoint (`RESTAURANT`: `ACCEPTED`/`PREPARING`/`READY`/`CANCELLED`, `RIDER`: `PICKED_UP`/`DELIVERED`, `CUSTOMER`: `CANCELLED` while `PLACED`). |
| `POST /api/support/ask` | Alias for `POST /api/support/chat` returning grounded, tool-backed order & delay answers. |
| `GET /api/riders/{id}/offers` | Returns exact top-level `{ "offers": [{"offer_id", "order_id"}] }`. |
| `POST /api/payments/webhook` | Raw-body HMAC-SHA256 verification (`X-Signature: t=<unix>,v1=<hex>`). Configure `PAYMENT_WEBHOOK_SECRET=whsec_aiopen_r2_test` for evaluation. |

Run the configurable 200-order + 100-moving-rider simulator (`simulator/dispatch-simulator.mjs`):

```bash
BASE_URL=http://localhost:8080 RIDERS=100 ORDERS=200 RESTAURANTS=10 CUSTOMERS=50 node simulator/dispatch-simulator.mjs
```

## Key URLs

| Surface | URL |
|---|---|
| Customer Portal | `http://localhost:5173/` |
| Restaurant Console | `http://localhost:5173/restaurant` |
| Rider App (Mobile-first) | `http://localhost:5173/rider` |
| Admin Operations | `http://localhost:5173/admin` |
| Backend Health Check | `http://localhost:8080/api/health` |
| Dependency Probes | `http://localhost:8080/api/health/dependencies` |
| Swagger UI | `http://localhost:8080/docs` |
| OpenAPI JSON | `http://localhost:8080/v3/api-docs` |

## Troubleshooting

- **Backend fails to connect to PostgreSQL on startup:** Confirm PostgreSQL is running on `POSTGRES_PORT`, credentials match `.env`, and database `tomato_live` exists. When using local PostgreSQL without PostGIS installed, Flyway `V1__init_foundation.sql` logs a warning and still succeeds; use Docker Compose (`postgis/postgis:16-3.4-alpine`) for full PostGIS geospatial support.
- **`/api/health/dependencies` reports Redis `DOWN`:** Start Redis on port `6379` or run `docker compose up -d redis`.
- **Frontend shows `API Offline` badge:** Verify the backend is reachable at `http://localhost:8080/api/health` and that `CORS_ALLOWED_ORIGINS` includes your frontend URL (`http://localhost:5173`).
- **Docker Compose complains about missing `POSTGRES_USER` / `POSTGRES_PASSWORD`:** Ensure `.env` exists at the repository root with both variables populated.

## Development Conventions

- Keep phase boundaries strict — implement only the active phase.
- Use TypeScript strict mode (`strict: true`, `noUncheckedIndexedAccess: true`) on the frontend and Java 21 `record` DTOs on the backend.
- Use Flyway migrations for all schema changes (`ddl-auto: validate` is enforced).
- Never commit secrets or display fabricated operational metrics as live data.
