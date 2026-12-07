# Ganjineh — Phase 9 Security Audit (`PHASE_9_SECURITY_AUDIT.md`)

**Audit Date:** 2026-12-07  
**Scope:** Authentication, Password Storage, Sessions, API Authorization, Secrets Management, Android Storage/Network Security, and Account Deletion Privacy.

---

## 1. Password Security & Hashing
- **Implementation:** `backend/src/auth/crypto.ts` & `backend/src/auth/authService.ts`
- **Algorithm:** `PBKDF2-HMAC-SHA256` via Web Crypto (`crypto.subtle.deriveBits`), `100,000` iterations, 16-byte CSPRNG salt (`crypto.getRandomValues`), constant-time XOR comparison.
- **OWASP vs. Cloudflare Workers Constraint:**
  - OWASP Password Storage Cheat Sheet recommends 600,000 iterations for PBKDF2-HMAC-SHA256 in general server environments.
  - **Platform Constraint:** Cloudflare Workers `workerd` Web Crypto enforces a hard cap of **100,000 iterations** for `PBKDF2`.
  - **Phase 9 Hardening:** Introduced versioned hash format `pbkdf2_sha256:100000:<hex>` (`hashPassword` / `verifyPassword` / `needsPasswordRehash`) with automatic transparent rehash-on-login for legacy unprefixed hashes.
- **Verdict:** **Acceptable under Cloudflare Workers runtime cap**; versioned format enables seamless future migration if Workers raises the limit or Argon2id becomes available.

---

## 2. Session & Token Security
- **Token Generation & Storage:** 32-byte CSPRNG hex (`generateRandomHex(32)`, 256-bit entropy). Only SHA-256 hashes (`token_hash`, `refresh_token_hash`) are stored in D1 `user_sessions`.
- **Expiration & Rotation:**
  - Access token TTL: 7 days; Refresh token TTL: 30 days.
  - `refreshSession` revokes the old session and issues a new pair.
  - **Phase 9 Hardening:** Added **refresh-token reuse detection** — presenting an already-revoked refresh token immediately revokes all active sessions for that `user_id` (`UPDATE user_sessions SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL`).
- **Android Client Token Storage:**
  - Stored in Jetpack Preferences DataStore (`ganjineh_auth_session`). Passwords are never persisted.
  - **Phase 9 Hardening:** `android:allowBackup="false"` in `AndroidManifest.xml` prevents ADB/cloud backup extraction of DataStore and Room DB.
  - **Remaining Medium Risk:** Preferences DataStore is not encrypted at rest with Android Keystore/Tink (mitigated by OS app sandboxing + `allowBackup="false"`).

---

## 3. API Security & Abuse Controls
- **IDOR / BOLA:** All user routes (`profile`, `favorites`, `saved-searches`, `notifications`, `notification-preferences`, `devices`) derive `userId` exclusively from `requireUserAuth` Bearer session lookup and scope all SQL queries with `WHERE ... AND user_id = ?`. Cross-user isolation is verified by automated tests.
- **SQL Injection:** All D1 queries use parameterized `.bind(...)` statements.
- **CORS (`backend/src/middleware/security.ts`):**
  - Explicit origin allowlist (`ALLOWED_ORIGINS`, production: `https://ganjineh.ir`).
  - **Phase 9 Hardening:** Expanded `Access-Control-Allow-Methods` from `GET, OPTIONS` to `GET, POST, PATCH, PUT, DELETE, OPTIONS`.
- **Rate Limiting (`backend/src/middleware/security.ts`, `backend/src/index.ts`):**
  - Global IP bucket (`120 req/60s`) plus **stricter per-endpoint throttling**:
    - `/api/v1/auth/*`: `20 req/60s` per IP (brute-force protection).
    - `/api/v1/ai/*`: `30 req/60s` per IP (AI quota/cost protection).
  - Bounded `rateBuckets` map (`MAX_RATE_BUCKETS = 10_000`) with expired-entry/oldest-entry eviction.
  - **Limitation:** Cloudflare Worker in-memory rate limiting is per-isolate; for distributed volumetric protection, configure Cloudflare WAF Rate Limiting Rules in production.
- **Error Handling:** Global `try/catch` in `index.ts` logs structured JSON errors without sensitive headers/tokens and returns generic `"An unexpected error occurred"` (`500`).

---

## 4. Android Network & Manifest Security
- **Cleartext Traffic:** Added `app/src/main/res/xml/network_security_config.xml` setting `cleartextTrafficPermitted="false"` globally, permitting HTTP only for `10.0.2.2`, `localhost`, and `127.0.0.1` (emulator/local dev).
- **Backup Disabled:** `android:allowBackup="false"` in `AndroidManifest.xml`.
- **Permissions:** Only `INTERNET`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`, and `POST_NOTIFICATIONS` are declared. No `ACCESS_BACKGROUND_LOCATION` or unnecessary permissions exist.
- **Logging:** `HttpLoggingInterceptor` is gated behind `if (BuildConfig.DEBUG)` at `Level.BASIC` (no headers/bodies logged in release).

---

## 5. Secrets Management & Git Hygiene
- **Repository Scan:** No hardcoded API keys, Firebase service-account private keys, or keystore passwords were found in `app/` or `backend/src/`.
- **FCM Credentials:** `FCM_PROJECT_ID` and `FCM_ACCESS_TOKEN` are read solely from Worker `env` secrets; `google-services.json` is absent and excluded in `.gitignore`.
- **Phase 9 Hardening:** Created root `.gitignore` excluding `*.jks`, `*.keystore`, `*.p12`, `google-services.json`, `.env*`, `keystore.properties`, `local.properties`, `.dev.vars`, `build/`, and `backend/node_modules/`.
- **Git History Note:** `D:\Antigravity\Ganjineh` is not yet initialized as a Git repository, so Git history scanning is N/A until `git init`.

---

## 6. Account Deletion & Data Lifecycle
- `DELETE /api/v1/profile` deletes the `users` row inside D1.
- Foreign keys with `ON DELETE CASCADE` remove all rows in `user_sessions`, `user_favorites`, `user_saved_searches`, `device_tokens`, `notification_preferences`, and `notifications`.
- Subsequent requests with old access or refresh tokens immediately return `401 Unauthorized`.
- Android `RemoteUserAccountRepository.deleteAccount()` clears `SessionDataStore` and in-memory notification/saved-search state, returning the app to Guest Mode.
