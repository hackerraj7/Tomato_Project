# Tomato Live — Operations, Deployment & Recovery Runbook

## 1. Local & Production Startup

### Local Docker Compose (all services)
```bash
cp .env.example .env
# Populate POSTGRES_USER, POSTGRES_PASSWORD, JWT_SECRET (>=32-byte Base64), PAYMENT_WEBHOOK_SECRET
docker compose up --build -d
docker compose ps
```

### Production Override (behind TLS reverse proxy)
```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up --build -d
```
- Terminate TLS at your reverse proxy / load balancer (Caddy, Traefik, AWS ALB, Nginx).
- Enforce `SPRING_PROFILES_ACTIVE=prod`, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=Strict`, and strong random secrets from a secret manager.

## 2. Database Migrations & Rollback Strategy
- Flyway runs automatically on startup (`V1` through `V10`) with `ddl-auto: validate`.
- **Forward-fix policy:** Never edit or delete an already-applied migration. To correct a schema bug in production, ship a new `V<N+1>__...sql` forward-fix migration.

## 3. PostgreSQL Backup & Restore
*(Verify a restore in a non-production environment before relying on backups.)*

```bash
# Backup (custom compressed format)
docker exec -t tomato-live-db pg_dump -U "$POSTGRES_USER" -d tomato_live -Fc > tomato_live_$(date +%F).dump

# Restore to a clean database
docker exec -i tomato-live-db pg_restore -U "$POSTGRES_USER" -d tomato_live --clean --if-exists < tomato_live_YYYY-MM-DD.dump
```

## 4. Redis Persistence & Recovery
- `infrastructure/docker/redis.conf` enables AOF (`appendonly yes`, `appendfsync everysec`) and `maxmemory-policy noeviction` so Redis Stream entries are never silently evicted.
- Because dispatch events use a **transactional outbox** (`dispatch_outbox` in PostgreSQL) and rider locations persist to PostgreSQL (`riders` + `rider_location_history`), restarting or losing Redis **cannot lose committed orders or rider records**.

## 5. Failed Dispatch Jobs & Interrupted Payment Webhooks
- **Inspect stuck dispatch jobs:** `GET /api/admin/dispatch/jobs?status=EXHAUSTED` (as `ADMIN`).
- **Retry dead-letter outbox event:** `POST /api/admin/dispatch/outbox/{outboxId}/retry`.
- **Interrupted payment webhooks:** Re-send the signed webhook payload with the exact same `id` and `X-Signature`. `payment_webhook_events` guarantees idempotent single execution.

## 6. Stale Rider GPS & Location Retention
- Riders without a server-received ping for `60s` (`RIDER_LOCATION_OFFLINE_AFTER_SECONDS`) automatically report `effectiveAvailabilityStatus = OFFLINE` and `dispatchEligible = false`.
- Prune historical rows with `RiderLocationRetentionJob.pruneExpiredHistory()` (default `RIDER_LOCATION_RETENTION_HOURS=24`).

## 7. Optional Monitoring Stack
- Spring Boot Actuator exposes `/actuator/health` and `/actuator/info` (details hidden via `show-details: never`).
- Every HTTP response carries `X-Request-ID` correlated with SLF4J MDC (`requestId`).
- Protect management endpoints at the network/reverse-proxy layer in production.
- Add `micrometer-registry-prometheus` if scraping into Prometheus/Grafana in your cloud environment.

## 8. Load Testing (`simulator/load-test.mjs`)
Planning baseline: ~50,000 orders/day (~0.6 req/s average; ~3–5 req/s lunch/dinner peak).

```bash
BASE_URL=http://localhost:8080 TARGET_PATH=/api/health REQUESTS=500 CONCURRENCY=25 node simulator/load-test.mjs
```
*(No live load benchmark numbers are claimed until executed against a running Docker/PostgreSQL/Redis host.)*
