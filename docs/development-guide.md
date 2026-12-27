# Tomato Live — Development Guide

## Conventions

### General
- Work strictly within the active phase defined in [phase-tracker.md](phase-tracker.md).
- Never commit `.env` files, API keys, or passwords.
- Never fabricate live metrics in the UI — distinguish Phase 1 shells and empty states clearly.

### Frontend
- TypeScript strict mode (`strict: true`, `noUncheckedIndexedAccess: true`) is mandatory.
- Use `src/lib/api-client.ts` for all HTTP calls; keep API wrappers in `src/services/` and server state in `src/hooks/` (TanStack Query).
- Keep UI primitives reusable under `src/components/ui/` and cross-cutting widgets under `src/components/common/`.
- Maintain WCAG AA contrast (use `#C03528` / `#D13B2D` for small text/buttons paired with white), visible `:focus-visible` outlines, keyboard accessibility, and zero horizontal overflow across 375px, 768px, 1024px, and 1440px.
- Prefer Lucide icons over emojis. Always pair status colors with icons and text.

### Backend
- Target Java 21; prefer `record` types for immutable request/response DTOs.
- Keep domain logic inside its module package (`com.tomato.<module>`). Cross-module access should go through service interfaces rather than directly touching repositories of another module.
- Use Flyway migrations (`V{n}__{description}.sql`) for every schema change. Never switch Hibernate `ddl-auto` away from `validate`.
- Document new REST endpoints with SpringDoc OpenAPI annotations (`@Tag`, `@Operation`, `@ApiResponses`).

## Common Commands

### Frontend
```bash
cd frontend
npm run lint     # TypeScript check
npm test       # Vitest suite
npm run build    # Production build
```

### Backend
```bash
cd backend
mvn test         # Unit & slice tests (isolated test profile)
mvn package -DskipTests
```

### Full Stack (Docker)
```bash
docker compose config       # Validate Compose configuration
docker compose up --build   # Start db, redis, backend, frontend
```
