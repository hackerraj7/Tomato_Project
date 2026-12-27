# Tomato Live — Architecture Overview

## 1. High-Level Architecture

Tomato Live uses a **modular monolith** backend paired with a **single multi-role React SPA** frontend. This avoids premature microservice overhead while preserving crisp domain boundaries that can support ~50,000 orders/day in a single city (~0.6 avg orders/sec, ~5–15 peak orders/sec, and high-frequency rider GPS bursts).

```mermaid
flowchart LR
  subgraph Clients["Frontend SPA (React + Vite)"]
    Customer["Customer (/)"]
    Restaurant["Restaurant (/restaurant)"]
    Rider["Rider (/rider)"]
    Admin["Admin (/admin)"]
  end

  subgraph Edge["Docker Edge (Nginx)"]
    Proxy["Nginx Reverse Proxy"]
  end

  subgraph Core["Spring Boot Modular Monolith (Java 21)"]
    API["REST Controllers + Validation"]
    Security["Spring Security (JWT in Phase 2)"]
    Modules["Domain Modules"]
    SSE["SSE Stream Layer (Phase 9)"]
    Dispatch["Dispatch Workers (Phase 8)"]
  end

  subgraph Data["Infrastructure"]
    PG[("PostgreSQL 16 + PostGIS")]
    Redis[("Redis 7.4\n(GEO, Streams, Cache, Pub/Sub)")]
  end

  Clients --> Proxy
  Proxy --> API
  Proxy --> SSE
  API --> Security --> Modules
  Modules --> PG
  Modules --> Redis
  Redis --> Dispatch --> PG
  Redis --> SSE
```

## 2. Frontend Architecture

| Directory | Responsibility |
|---|---|
| `src/app/` | Root providers (`QueryClientProvider`, `ErrorBoundary`, `ToastContainer`) and `createBrowserRouter` route tree |
| `src/layouts/{role}/` | Distinct role-specific chrome: editorial storefront (Customer), operational sidebar (Restaurant, Admin), mobile-first frame (Rider) |
| `src/pages/{role}/` | Route-level views composed from reusable primitives |
| `src/components/ui/` | Low-level accessible design-system primitives (`Button`, `Badge`, `Card`, `Input`, `Separator`, `Skeleton`) |
| `src/components/common/` | Cross-cutting components (`BrandLogo`, `SystemStatusBadge`, `ErrorBoundary`, `ToastContainer`, `EmptyState`, `ErrorState`, `DemoBanner`) |
| `src/services/` | Typed HTTP modules over the shared Axios instance (`src/lib/api-client.ts`) |
| `src/hooks/` | TanStack Query server-state hooks (e.g., `useHealthCheck`, `useDependenciesHealth`) |
| `src/stores/` | Zustand client-only UI state (toasts, preview toggles) |
| `src/styles/globals.css` | Semantic design tokens, WCAG-safe focus rings, forced-colors and reduced-motion rules |

### Visual Design System
- **Brand Primary:** `#E34B3D` (with `#D13B2D` hover / `#C03528` accessible text token meeting WCAG ≥ 4.5:1 on white)
- **Ink:** Charcoal `#252525`
- **Surfaces:** Warm `#FFF8F4` (customer storefront), `#F7F6F5` (operational dashboards), `#FFFFFF` (cards/headers)
- **Semantic Statuses:** Success `#16794B`, Warning `#9A5B00`, Destructive red — always paired with icons and text labels (never color alone)

## 3. Backend Module Boundaries

Package root: `com.tomato`. Each domain lives in its own package with empty `package-info.java` placeholders established in Phase 1:

| Package | Responsibility | Target Phase |
|---|---|---|
| `config` | Security, CORS, OpenAPI, Redis serialization, JPA auditing | Phase 1 |
| `common` | Standard `ApiResponse<T>`, `HealthController`, `GlobalExceptionHandler` | Phase 1 |
| `auth` | User identity, JWT access/refresh tokens, RBAC | Phase 2 |
| `restaurant` | Store onboarding, operating hours, PostGIS location | Phase 3 |
| `menu` | Categories, dishes, pricing, stock availability | Phase 3 |
| `customer` | Profiles, saved addresses, discovery queries | Phase 4 |
| `order` | Cart checkout, order ledger, strict lifecycle state machine | Phases 4 & 6 |
| `payment` | Payment intents, webhook signature validation, idempotency | Phase 5 |
| `rider` | Rider profiles, capacity limits, shift status, GPS ingestion | Phase 7 |
| `dispatch` | Async consumer workers, nearest-rider matching, atomic assignment | Phase 8 |
| `tracking` | Live rider location streams, SSE fan-out, ETA calculation | Phase 9 |
| `support` | AI customer support grounded in real order state | Phase 10 |
| `admin` | Live ops overview, fleet/order monitoring, analytics, delay reports | Phase 11 |

## 4. Data & Infrastructure Responsibilities

### PostgreSQL 16 + PostGIS
- **Source of truth** for transactional records (users, restaurants, menus, orders, payments, rider assignments, audit logs).
- **PostGIS** stores `geography(Point, 4326)` coordinates and supports delivery zone checks, radius filtering, and distance indexing (GIST).
- **Schema evolution** is strictly managed by **Flyway** (`backend/src/main/resources/db/migration/`); Hibernate runs in `validate` mode.

### Redis 7.4
Configured with `appendonly yes` and `maxmemory-policy noeviction` so stream entries are never silently evicted:
- **GEO (`GEOADD` / `GEOSEARCH`)** *(Phase 7–8)* — Sub-millisecond active rider spatial lookup.
- **Redis Streams (`XADD` / `XREADGROUP` / `XACK`)** *(Phase 8)* — Durable asynchronous dispatch queue decoupling kitchen `READY` transitions from rider matching.
- **Distributed Atomic Locks** *(Phase 8)* — Short-TTL Lua/SET NX guards combined with PostgreSQL unique constraints to prevent double-assignment and enforce carrying capacity.
- **Caching** *(Phases 3–4)* — Restaurant listings, menus, and hot read paths.
- **Pub/Sub** *(Phase 9)* — Horizontal fan-out of location/status updates across backend instances for SSE clients.

## 5. API Communication

- RESTful JSON API under `/api/**`.
- Standard envelope `ApiResponse<T>` (`success`, `data`, `message`, `timestamp`) for domain endpoints; `GET /api/health` returns `{ "status": "UP", "service": "tomato-live-backend" }`.
- Errors normalized via `GlobalExceptionHandler` with `code`, `message`, `path`, `timestamp`, and optional `fieldErrors`.
- OpenAPI 3 specification served at `/v3/api-docs` with interactive Swagger UI at `/docs`.
- CORS configured from `CORS_ALLOWED_ORIGINS` environment variable.

## 6. Planned Real-Time SSE Architecture (Phase 9)

1. Rider apps send periodic GPS coordinates to the backend (`POST /api/riders/location`).
2. Coordinates update **Redis GEO** (hot path) and are batched/sampled into PostgreSQL/PostGIS (history).
3. Order state changes and rider pings publish to a Redis channel (`order:{orderId}:events`).
4. Customers subscribe via native browser `EventSource` to `GET /api/orders/{orderId}/stream`.
5. Backend `SseEmitter` instances forward events with heartbeat comments and clean disconnect handling.

## 7. Future Asynchronous Dispatch Architecture (Phase 8)

1. When a restaurant marks an order `READY`, the order transaction commits an outbox event / publishes to a **Redis Stream** (`dispatch:orders`).
2. Dispatch consumer group workers query **Redis GEO** for online riders within expanding radii (e.g., 2 km → 4 km → 6 km).
3. Candidates are filtered by carrying capacity and lock status.
4. Assignment executes inside a PostgreSQL transaction guarded by a unique active assignment constraint to guarantee zero duplicate rider assignments even under concurrent retries.
5. Unaccepted/timed-out offers automatically re-enqueue for the next nearest eligible rider.
