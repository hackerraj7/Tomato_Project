# Tomato Live — System Architecture

This document details the modular architecture, asynchronous dispatch pipeline, order lifecycle state machine, concurrency guarantees, and scaling design powering **Tomato Live**.

For setup instructions, API contract reference, and live demo details, see [README.md](README.md).

---

## End-to-End Asynchronous Order & Dispatch Pipeline

<div align="center">
  <img src="assets/dispatch-flow.svg" alt="Animated End-to-End Order and Asynchronous Dispatch Pipeline" width="100%" />
</div>

---

## High-Level System Architecture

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

### Lifecycle Rules
- **Payment gate:** Restaurants can only transition `PLACED → ACCEPTED` once `payment_status` is `SUCCEEDED` (`PAID` retained for backward compatibility).
- **Rejection & cancellation:** Restaurant rejections require a non-empty reason and transition to `CANCELLED`. Customer cancellations are allowed only while `PLACED`.
- **Paid cancellations:** Flag `refund_required = true` without fabricating a completed refund. Refunds become `REFUNDED` only when explicitly confirmed via the payment provider or audited admin action (`POST /api/admin/orders/{orderId}/refund`).
- **Audit trail:** Every successful state change writes an immutable row in `order_status_history` inside the same database transaction and emits a post-commit `OrderStatusChangedEvent` (`TransactionPhase.AFTER_COMMIT`).

---

## Concurrency & Deadlock-Safe Dispatch

Dispatch never runs inside the restaurant's HTTP request. When an order moves to `READY`:
1. The state transition and a `dispatch_outbox` record commit atomically in PostgreSQL.
2. A background worker publishes the outbox event to **Redis Streams** (`dispatch:orders:ready`) and runs candidate matching.
3. Candidates must be `VERIFIED`, `AVAILABLE`, have a GPS update within **60 seconds**, carry remaining capacity (`active_order_count < max_order_capacity`), and fall within the expanding search radius (`3 km → 5 km → 7 km → 10 km`).
4. Exactly one active `PENDING` offer exists per order (`uq_rider_offers_active_order`), expiring after **30 seconds**.

### Global Lock Ordering
Every rider offer acceptance and admin manual assignment acquires PostgreSQL `PESSIMISTIC_WRITE` row locks in a strict global order to prevent deadlocks, double assignment, and capacity overflow:

```text
1. Rider  ──▶  2. Offer (if offer-based)  ──▶  3. Order  ──▶  4. DispatchJob
```

Partial unique indexes (`uq_rider_offers_active_order`, `uq_rider_assignments_active_order`) enforce single-assignment correctness at the database layer even under parallel retries or worker restarts.

---

## Key Architectural Guarantees

| Concern | Implementation |
| :--- | :--- |
| **Idempotent Orders** | Unique `Idempotency-Key` scoped per customer prevents duplicate orders on retries. |
| **Webhook Security** | `X-Signature: t=<unix>,v1=<hex HMAC-SHA256(secret, "<t>.<raw>")>` verified against the exact raw request body with timestamp freshness window and persisted `event_id` deduplication. |
| **Geospatial & Offline Rule** | Durable PostgreSQL/PostGIS (`SRID 4326` + GIST index) backed by Redis GEO for low-latency proximity lookups. Riders silent for >60s report `effectiveAvailabilityStatus = OFFLINE` and `dispatchEligible = false`. |
| **Real-Time Tracking & Privacy** | Order-scoped Server-Sent Events (`OrderTrackingHub`) with monotonic event IDs, 15s heartbeats, and `fetch()` header authentication. Rider coordinates stay hidden before assignment and stop after `DELIVERED`/`CANCELLED`. |
| **Grounded AI Support** | `AiSupportProvider` abstraction (NVIDIA NIM + deterministic `MockAiSupportProvider` fallback), prompt-injection guards, 10-turn conversation memory, strictly read-only ownership-verified tools, and atomic customer-scoped deletion (`DELETE /api/support/conversations/{id}`). |
| **Durable Media Storage** | Flyway `V11__create_uploaded_images.sql` persists validated PNG/JPEG/WebP/GIF binaries in PostgreSQL (`BYTEA`), eliminating ephemeral container disk loss and serving with immutable 1-year `Cache-Control`. |
| **Role & Auth Security** | Short-lived in-memory JWT access tokens, SHA-256-hashed rotating HttpOnly refresh cookies, CSRF origin filtering, auth endpoint rate limiting (`RateLimitService`), and immutable admin audit logging (`admin_audit_logs`). |

---

## Modular Monolith Structure & Future Scaling Path

Designed for **~50,000 orders/day in one city** (~0.6 avg orders/sec, bursting to ~15–25 orders/sec during peak meal hours) as a clean modular monolith:

- **Stateless API tier:** Horizontally scalable Spring Boot containers behind a load balancer / Vercel Services.
- **Database tier:** PostgreSQL + PostGIS as the authoritative system of record with Flyway-managed schema migrations (`V1`–`V11`), HikariCP pooling, and composite/partial indexes on hot dispatch & order paths.
- **Messaging & cache tier:** Redis Streams (`noeviction`, AOF persistence) for async dispatch decoupling, Redis GEO for hot rider coordinates, and short-TTL caching on admin analytics.
- **Extraction readiness:** Module boundaries (`auth`, `order`, `payment`, `rider`, `dispatch`, `tracking`, `support`, `admin`) communicate through service contracts and domain events so `dispatch` or `tracking` can be extracted into standalone services later without rewriting core business logic.
