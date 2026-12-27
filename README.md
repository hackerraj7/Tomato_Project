<div align="center">

<img src="assets/tomato-live-banner.svg" alt="Tomato Live — Full-Stack Food Delivery & Real-Time Rider Dispatch Platform" width="100%" />

<br />

[![Live Demo](https://img.shields.io/badge/Live_Demo-tomato--live--rose.vercel.app-ff6b35?style=for-the-badge&logo=vercel&logoColor=white)](https://tomato-live-rose.vercel.app/)
[![Swagger Docs](https://img.shields.io/badge/API_Docs-%2Fdocs-ffc857?style=for-the-badge&logo=openapiinitiative&logoColor=09090b)](https://tomato-live-rose.vercel.app/docs)
[![CI Pipeline](https://github.com/hackerraj7/Tomato_Project/actions/workflows/ci.yml/badge.svg?style=for-the-badge)](https://github.com/hackerraj7/Tomato_Project/actions)
[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](backend/pom.xml)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.5-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](backend/pom.xml)
[![React 18](https://img.shields.io/badge/React-18.3-61DAFB?style=for-the-badge&logo=react&logoColor=09090b)](frontend/package.json)
[![PostGIS](https://img.shields.io/badge/PostgreSQL_+_PostGIS-3.6-336791?style=for-the-badge&logo=postgresql&logoColor=white)](backend/src/main/resources/db/migration)
[![Redis Streams](https://img.shields.io/badge/Redis-Streams_%2B_GEO-DC382D?style=for-the-badge&logo=redis&logoColor=white)](backend/src/main/java/com/tomato/dispatch)

**Production-grade food delivery, intelligent rider dispatch, live SSE tracking, signed payment webhooks, grounded AI customer support, and platform operations — architected for ~50,000 orders/day in one city.**

[Explore Live App](https://tomato-live-rose.vercel.app/) · [OpenAPI / Swagger](https://tomato-live-rose.vercel.app/docs) · [Architecture](#-system-architecture) · [Project Structure](#-repository-structure) · [API Contract](#-required-api-contract) · [Run Locally](#-quick-start)

</div>

---

## Animated Dispatch & Real-Time Flow

<div align="center">
  <img src="assets/dispatch-flow.svg" alt="Animated End-to-End Order and Asynchronous Dispatch Pipeline" width="100%" />
</div>

---

## Highlights & Verified Capabilities

| Capability | Guarantee / Proof |
| :--- | :--- |
| **4 Isolated Role Portals** | **Customer** (`/customer`), **Restaurant** (`/restaurant`), **Rider** (`/rider`), and **Admin** (`/admin`) backed by short-lived JWTs + rotating HttpOnly refresh cookies |
| **Authoritative State Machine** | Server-enforced `PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED` (+ `CANCELLED`) with pessimistic + optimistic locking & immutable history |
| **Idempotent Orders & Payments** | `Idempotency-Key` prevents duplicate orders; raw-body `HMAC-SHA256` webhook verification rejects forged (`401`) & expired (`401`) events and ignores replays |
| **Zero-Clash Concurrent Dispatch** | Redis Streams async worker + PostGIS/Haversine radius expansion (`3 km → 10 km`) + deadlock-safe row locking (`Rider → Offer → Order → DispatchJob`) |
| **High-Frequency GPS & Offline Rule** | 5-second rider GPS ingestion stored in PostgreSQL/PostGIS + Redis GEO; riders silent for **>60 seconds** are strictly excluded from auto-dispatch |
| **Admin Dispatch Fallback & Refunds** | Live order/customer/rider/refund monitor with **`Retry Dispatch`**, atomic **`Assign Rider`**, and audited **`Issue Refund`** (`HTTP 409` duplicate guard) |
| **Real-Time SSE Tracking & ETA** | Order-scoped `EventSource` / streaming `fetch` SSE with monotonic event IDs, 15s heartbeats, privacy masking, and distance-based ETA |
| **Grounded AI Support Assistant** | `POST /api/support/ask` powered by **NVIDIA NIM** (with deterministic fallback), read-only order tools, 10-turn context memory, delay classification, and IDOR-safe chat delete |
| **Durable Image Storage (`V11`)** | Validated PNG/JPEG/WebP/GIF binaries persisted as `BYTEA` in PostgreSQL (`uploaded_images`) with immutable 1-year caching — zero lost images across container restarts |
| **Midnight Food Bazaar UI** | Dark obsidian default + high-contrast Light mode toggle, full-bleed slow zoom-in/zoom-out hero animation on `/` only, reduced-motion & WCAG 2.2.2 Pause/Play control |

> **Verified Live Stress Test (Production):** 8 real online riders (with 2 already at `2/2` max capacity) + **5 simultaneous paid orders** marked `READY` at once → **5/5 automatically routed to the closest free rider**, skipping full riders, with **`0` double assignments**, **`0` capacity violations**, and **`10/10` competing duplicate/cross-rider clash attacks blocked** (`409` / `403`).

---

## System Architecture

```mermaid
flowchart TB
    subgraph Clients["Frontend Apps (React 18 · TypeScript · Vite · Tailwind)"]
        CUST["Customer Portal (/)"]
        REST["Restaurant Console (/restaurant)"]
        RIDER["Rider Mobile App (/rider)"]
        ADMIN["Admin Ops HQ (/admin)"]
    end

    subgraph Edge["Vercel Services / Nginx Reverse Proxy"]
        API["Spring Boot 3.4.5 API (Java 21 Modular Monolith)"]
    end

    subgraph Modules["Core Backend Modules"]
        AUTH["auth · JWT + Refresh + RateLimit"]
        CAT["restaurant · menu · PostgresImageStorage"]
        ORD["order · State Machine + Idempotency"]
        PAY["payment · HMAC-SHA256 Webhook"]
        DSP["dispatch · Outbox + Async Worker"]
        TRK["tracking · SSE Hub + ETA Engine"]
        AI["support · NVIDIA NIM + Grounded Tools"]
        ADM["admin · Analytics + Audit + Refunds"]
    end

    subgraph Data["Managed Data & Messaging Layer"]
        PG[("PostgreSQL + PostGIS 3.6\n(Flyway V1–V11 · Source of Truth)")]
        REDIS[("Redis 7 / Upstash TLS\n(Streams · GEO · Cache)")]
        LLM["NVIDIA NIM API\n(Deterministic Fallback)"]
    end

    CUST & REST & RIDER & ADMIN -->|HTTPS / JWT / SSE| API
    API --> AUTH & CAT & ORD & PAY & DSP & TRK & AI & ADM
    ORD -->|After Commit Outbox| DSP
    DSP <-->|dispatch:orders:ready| REDIS
    DSP -->|Row Locks & Assignments| PG
    TRK -->|Live Order Streams| CUST
    TRK <-->|Latest Rider GEO| REDIS
    PAY & CAT & ORD & AUTH & ADM --> PG
    AI -->|Read-Only Order Lookups| PG
    AI -.->|Optional External LLM| LLM
```

---

## Order Lifecycle & State Machine

```mermaid
stateDiagram-v2
    [*] --> PLACED : Customer places order (Idempotency-Key)
    PLACED --> PLACED : Payment Webhook (SUCCEEDED / FAILED)
    PLACED --> ACCEPTED : Restaurant accepts (requires SUCCEEDED payment)
    PLACED --> CANCELLED : Customer cancels or Restaurant rejects (reason required)
    ACCEPTED --> PREPARING : Kitchen begins prep
    ACCEPTED --> READY : Food packed & ready
    PREPARING --> READY : Food packed & ready
    ACCEPTED --> CANCELLED : Restaurant cancels (refund_required=true if paid)
    READY --> PICKED_UP : Assigned rider confirms pickup
    PICKED_UP --> DELIVERED : Assigned rider confirms delivery
    CANCELLED --> CANCELLED : Admin issues confirmed refund (REFUNDED)
    DELIVERED --> [*]
```

### Deadlock-Safe Atomic Dispatch Lock Order
Every offer accept and admin manual rider assignment acquires PostgreSQL `PESSIMISTIC_WRITE` row locks in one strict global order:

```text
1. Rider  ──▶  2. Offer (if offer-based)  ──▶  3. Order  ──▶  4. DispatchJob
```

Combined with partial unique constraints (`uq_rider_offers_active_order`, `uq_rider_assignments_active_order`), neither two riders nor parallel admin requests can ever double-assign an order or exceed a rider's carrying capacity.

---

## Repository Structure

```text
Tomato_accio/
├── assets/
│   ├── tomato-live-banner.svg          # Animated SVG hero banner for README
│   └── dispatch-flow.svg               # Animated SVG async dispatch pipeline diagram
├── frontend/                           # React 18 + TypeScript (strict) + Vite 6 + Tailwind
│   ├── public/
│   │   └── hero-bazaar.jpg             # Editorial full-bleed hero food photography
│   └── src/
│       ├── app/                        # App shell, query/auth providers, route guards (router.tsx)
│       ├── components/
│       │   ├── auth/                   # AuthLayout, PasswordInput, FieldError
│       │   ├── common/                 # BrandLogo, ThemeToggle, RestaurantCoverImage, status badges
│       │   ├── layout/                 # PortalSwitcher & navigation primitives
│       │   ├── order/                  # OrderStatusBadge & timeline components
│       │   ├── restaurant/             # ApprovalStatusBadge & kitchen widgets
│       │   └── ui/                     # Reusable Radix / shadcn design primitives
│       ├── config/                     # Runtime environment wrapper (env.ts)
│       ├── hooks/                      # TanStack Query data & mutation hooks
│       ├── layouts/                    # customer/, restaurant/, rider/, admin/ glass shells
│       ├── lib/                        # Axios API client, validation schemas, utils
│       ├── pages/
│       │   ├── auth/                   # Login, Register (Customer/Restaurant/Rider), Forgot/Reset
│       │   ├── customer/               # Home, Discovery, Restaurant Menu, Cart, Checkout, Tracking, AI Support
│       │   ├── restaurant/             # Dashboard, Profile (read-only + Edit), Menu, Categories, Hours, Orders
│       │   ├── rider/                  # Shift Home (GPS + Online toggle), Offers, Active Delivery, Profile
│       │   └── admin/                  # Overview, Orders/Riders/Refunds Monitor, Restaurants, Riders, Customers, Support, Audit Logs
│       ├── services/                   # Typed REST & SSE streaming clients
│       ├── stores/                     # Zustand auth (in-memory JWT) & UI toast stores
│       ├── styles/                     # Midnight Food Bazaar dark/light tokens & compositor animations
│       ├── test/                       # 11 Vitest suites (43 tests)
│       └── types/                      # Shared TypeScript API contracts
├── backend/                            # Java 21 + Spring Boot 3.4.5 modular monolith
│   ├── Dockerfile                      # Local/Docker Compose container build
│   ├── Dockerfile.vercel               # Vercel Services container build
│   ├── pom.xml                         # Maven dependencies & plugins
│   └── src/
│       ├── main/java/com/tomato/
│       │   ├── TomatoApplication.java
│       │   ├── admin/                  # Analytics, approvals, dispatch retry/assign, refunds, audit logs
│       │   ├── auth/                   # Users, JWT, refresh rotation, reset tokens, RateLimitService, bootstrap
│       │   ├── common/                 # ApiResponse envelope, health probes, GlobalExceptionHandler
│       │   ├── config/                 # SecurityConfig, CORS, OpenAPI (/docs), Redis, JPA auditing
│       │   ├── customer/               # Delivery addresses & shopping cart
│       │   ├── dispatch/               # Transactional outbox, Redis Streams worker, offers, assignments
│       │   ├── eval/                   # Isolated eval actor hook (EVAL_HOOKS_ENABLED=true)
│       │   ├── menu/                   # Categories, items, pricing guards (@DecimalMin 0.01)
│       │   ├── order/                  # Orders, state machine, history, idempotency, lifecycle events
│       │   ├── payment/                # PaymentProvider interface, MockProvider, HMAC-SHA256 webhook
│       │   ├── restaurant/             # Profiles, hours, MediaController, PostgresImageStorageService, UploadedImage
│       │   ├── rider/                  # Profiles, GPS ingestion, PostGIS/Redis GEO cache, retention job
│       │   ├── support/                # AI orchestration, intent/delay classifiers, NVIDIA NIM provider, IDOR-safe delete
│       │   └── tracking/               # OrderTrackingHub (SSE), monotonic event IDs, ETA calculator
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── application-dev.yml
│       │   └── db/migration/           # Flyway migrations V1 through V11
│       │       ├── V1__init_foundation.sql
│       │       ├── V2__create_auth_tables.sql
│       │       ├── V3__create_restaurant_and_menu_tables.sql
│       │       ├── V4__create_customer_cart_and_order_tables.sql
│       │       ├── V5__create_payments_tables.sql
│       │       ├── V6__order_lifecycle_and_history.sql
│       │       ├── V7__create_riders_and_locations.sql
│       │       ├── V8__create_dispatch_tables.sql
│       │       ├── V9__create_support_tables.sql
│       │       ├── V10__create_admin_audit_logs.sql
│       │       └── V11__create_uploaded_images.sql
│       └── test/                       # 43 JUnit 5 / MockMvc integration & unit tests (H2 PostgreSQL mode)
├── simulator/
│   ├── dispatch-simulator.mjs          # 100-rider / 200-order moving-GPS concurrency simulator
│   └── load-test.mjs                   # Lightweight Node 22 HTTP load tester
├── infrastructure/
│   ├── database/init/                  # PostGIS extension bootstrap
│   └── docker/                         # redis.conf & nginx.conf
├── docs/                               # Architecture, runbook, audit report, phase tracker
├── .github/workflows/ci.yml            # GitHub Actions CI (Backend, Frontend, Docker images)
├── docker-compose.yml                  # Full local stack (Frontend, Backend, PostGIS, Redis)
├── docker-compose.prod.yml             # Production compose overrides
├── vercel.json                         # Multi-service Vercel deployment (Vite SPA + Spring Boot container)
└── .env.example                        # Safe environment variable template
```

---

## Technology Stack

| Layer | Technologies |
| :--- | :--- |
| **Frontend** | React 18.3, TypeScript 5.7 (strict), Vite 6, Tailwind CSS 3.4, Radix UI / shadcn primitives, Lucide React, React Router 7, TanStack Query 5, Zustand 5, React Hook Form 7, Zod 3, Axios, Leaflet + OpenStreetMap, Fetch SSE |
| **Backend** | Java 21, Spring Boot 3.4.5, Spring Security 6, Spring Data JPA, Spring Validation, Flyway, Spring Actuator, SpringDoc OpenAPI 2.8.6, JJWT |
| **Data & Cloud** | PostgreSQL 16/18 + PostGIS 3.6, Redis 7 / Upstash TLS (Streams + GEO), Vercel Services, Docker & Docker Compose, Nginx |
| **AI Support** | Pluggable `AiSupportProvider` — NVIDIA NIM (`OpenAiCompatibleAiSupportProvider`) + deterministic grounded `MockAiSupportProvider` fallback |
| **Testing & CI** | JUnit 5, Mockito, Spring MockMvc, H2 PostgreSQL-mode test profile, Vitest, React Testing Library, Playwright, GitHub Actions |

---

## Live Demo & Demo Accounts

- **Live App:** [https://tomato-live-rose.vercel.app/](https://tomato-live-rose.vercel.app/)
- **OpenAPI / Swagger UI:** [https://tomato-live-rose.vercel.app/docs](https://tomato-live-rose.vercel.app/docs)

All seeded demo customer, restaurant, and rider accounts share the password **`TomatoDemo!2026`** *(admin credentials are managed privately via environment configuration and never committed)*:

| Role | Example Accounts | Portal |
| :--- | :--- | :--- |
| **Customer** | `priya@customer.app`, `rohan@customer.app`, `meera@customer.app`, `kiran@customer.app` | `/customer` |
| **Restaurant** | `owner@deccanspice.app`, `owner@charminarbiryani.app`, `owner@napolipizza.app`, `owner@greenbowl.app`, `owner@bombayburger.app`, `owner@dragonwok.app`, `owner@tokyozen.app`, `owner@bellapasta.app`, `owner@tacoloco.app`, `owner@kebabekhas.app`, `owner@malabarcoast.app`, `owner@amritsarikulcha.app`, `owner@chaichaat.app`, `owner@velvetcrumble.app` | `/restaurant` |
| **Rider** | `ravi@rider.app`, `sneha@rider.app`, `imran@rider.app`, `divya@rider.app`, `arvind@rider.app`, `karthik@rider.app`, `vikram@rider.app`, `pooja@rider.app` | `/rider` |

---

## Required API Contract

| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/orders` | `CUSTOMER` | Create order with `Idempotency-Key` header (no duplicates) |
| `POST` | `/api/orders/{id}/status` | Role-checked | Unified state transition endpoint |
| `GET` | `/api/orders/{id}` | Owner / Assigned / Admin | Order JSON including `id`, `status`, `total`, `paymentStatus` |
| `GET` | `/api/orders/{id}/track` | Owner / Assigned / Admin | Server-Sent Events (`text/event-stream`) live tracking |
| `GET` | `/api/orders/{id}/eta` | Owner / Assigned / Admin | Distance-based delivery ETA & calculation timestamp |
| `POST` | `/api/riders/{id}/location` | Owner `RIDER` | High-frequency GPS ingestion (5s interval; >60s marks offline) |
| `GET` | `/api/riders/{id}/offers` | Owner `RIDER` | Returns `{ "offers": [{ "offer_id", "order_id", ... }] }` |
| `POST` | `/api/riders/{id}/offers/{offerId}/accept` | Owner `RIDER` | Atomic offer acceptance (prevents double-assign & overflow) |
| `POST` | `/api/payments/webhook` | `X-Signature` HMAC | Raw-body `HMAC-SHA256(secret, "<t>.<raw>")` verification |
| `POST` | `/api/support/ask` | `CUSTOMER` | Grounded AI support alias for `/api/support/chat` |
| `POST` | `/api/admin/dispatch/orders/{orderId}/retry` | `ADMIN` | Safely re-run automatic dispatch on unassigned `READY` orders |
| `POST` | `/api/admin/dispatch/orders/{orderId}/assign` | `ADMIN` | Atomic manual rider assignment with audit log |
| `POST` | `/api/admin/orders/{orderId}/refund` | `ADMIN` | Idempotent refund confirmation for cancelled paid orders |
| `POST` | `/api/eval/actors` | `EVAL_HOOKS_ENABLED` | Automated evaluation actor provisioning hook |
| `GET` | `/docs` | Public | Interactive Swagger / OpenAPI documentation |

---

## Quick Start

### Option 1: Docker Compose (Recommended)
```bash
cp .env.example .env
# Edit .env and set POSTGRES_PASSWORD & JWT_SECRET
docker compose up --build -d
docker compose ps
```
Open:
- Frontend: `http://localhost:5173`
- Backend Health: `http://localhost:8080/api/health`
- Swagger UI: `http://localhost:8080/docs`

### Option 2: Run Independently
**Backend (Java 21 + Maven 3.9+):**
```bash
cd backend
mvn spring-boot:run
```
**Frontend (Node.js 22+):**
```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

### Run Automated Tests
```bash
# Backend (43 JUnit 5 / MockMvc tests — isolated H2 PostgreSQL-mode profile)
cd backend && mvn test

# Frontend (TypeScript strict check, 43 Vitest tests, Vite production build)
cd frontend && npm run lint && npm test && npm run build
```

### Run the 100-Rider / 200-Order Dispatch Simulator
```bash
BASE_URL=http://localhost:8080 RIDERS=100 ORDERS=200 RESTAURANTS=10 CUSTOMERS=50 node simulator/dispatch-simulator.mjs
```

---

## Environment Variables (Summary)

Copy [`.env.example`](.env.example) to `.env` (never commit real secrets):

| Variable | Purpose |
| :--- | :--- |
| `POSTGRES_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | PostgreSQL / PostGIS connection |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | Redis / Upstash Streams & GEO store |
| `JWT_SECRET` | Base64 secret (≥32 bytes) for short-lived access JWTs |
| `PAYMENT_WEBHOOK_SECRET` | Shared HMAC-SHA256 secret for `/api/payments/webhook` |
| `AI_SUPPORT_PROVIDER`, `AI_PROVIDER_BASE_URL`, `AI_SUPPORT_MODEL`, `AI_PROVIDER_API_KEY` | Optional external OpenAI-compatible / NVIDIA NIM AI support configuration (falls back cleanly to `MOCK`) |
| `EVAL_HOOKS_ENABLED` | Enables `POST /api/eval/actors` on isolated test deployments (`false` by default) |
| `ADMIN_BOOTSTRAP_ENABLED`, `ADMIN_BOOTSTRAP_EMAIL`, `ADMIN_BOOTSTRAP_PASSWORD` | Secure one-time admin account bootstrap |

---

<div align="center">

Built with precision by **Rajesh Panigrahi** · [Live App](https://tomato-live-rose.vercel.app/) · [Swagger API](https://tomato-live-rose.vercel.app/docs) · [GitHub Actions CI](https://github.com/hackerraj7/Tomato_Project/actions)

</div>
