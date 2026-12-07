# Ganjineh Backend (Cloudflare Workers + D1)

Modular TypeScript REST API for the Ganjineh Rasht real-estate Android application.

## Architecture
- `src/index.ts` — Worker entrypoint (CORS, rate limiting, D1 binding validation, error boundary)
- `src/routes/v1.ts` — Versioned `/api/v1/*` HTTP handlers
- `src/services/propertyService.ts` — Business logic layer
- `src/repositories/propertyRepository.ts` — Parameterized D1 SQL queries and hydration
- `src/validators/propertyQuery.ts` — Zod query/path validation with Persian digit/category support
- `src/utils/persian.ts` — Persian/Arabic text and digit normalization (adapted from `divar-watcher`)
- `src/middleware/security.ts` — Explicit-origin CORS and sliding-window rate limiter

## Room ↔ D1 Schema Mapping
| Android Room (`ganjineh.db`) | Cloudflare D1 (`ganjineh-db-*`) | Notes |
|---|---|---|
| `properties` | `properties` + `property_images` + `property_features` + `neighborhoods` | D1 normalizes images, features, and neighborhood centroids into separate tables; Android flattens them for offline Room queries. |
| `favorites` | *(deferred to Phase 8 auth)* | Local-only in Phase 4. |
| `recently_viewed` | *(local-only)* | Device-local history. |
| `saved_searches` | `saved_searches` | Schema prepared for Phase 8 sync. |

## Local Development
```bash
npm install
npm run test
npm run db:migrate:local
npm run dev
```

## Production Deployment (Requires Explicit Approval)
1. `npx wrangler d1 create ganjineh-db-prod`
2. Update `database_id` in `wrangler.toml` under `[env.production.d1_databases]`.
3. `npx wrangler d1 migrations apply ganjineh-db-prod --remote --env production`
4. `npx wrangler deploy --env production`
