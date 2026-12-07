# Ganjineh — Phase 10 Initial Audit (`PHASE_10_INITIAL_AUDIT.md`)

**Audit Date:** `2026-12-07`  
**Audit Mode:** Strictly read-only (no files modified, no dependencies installed, no Cloudflare resources created, no deployments or credential changes performed).

---

## 1. Project Structure & Current Architecture
- **Root:** `D:\Antigravity\Ganjineh`
  - **Android (`app/`):** Kotlin `2.0.21`, Jetpack Compose + Material 3, Hilt `2.52`, Room `2.6.1`, Jetpack Preferences DataStore `1.1.1`, Retrofit `2.11.0` + OkHttp `4.12.0` + Kotlinx Serialization `1.7.3`, Coil `2.7.0`, MapLibre Android SDK `12.3.1` (standard OpenStreetMap raster tiles), Firebase Messaging `24.1.0`.
  - **Backend (`backend/`):** Cloudflare Workers, TypeScript `5.7.3`, Zod `3.24.2`, Wrangler `3.114.17`, Cloudflare D1 (`DB`), Cloudflare Workers AI (`AI`).
  - **Phase 9 Documentation:** `PHASE_9_AUDIT.md`, `PHASE_9_SECURITY_AUDIT.md`, `PHASE_9_TEST_REPORT.md`, `PHASE_9_DEPLOYMENT_GUIDE.md`, `PHASE_9_RELEASE_CHECKLIST.md`, `PHASE_9_DEVICE_TEST_REPORT.md`, `PHASE_9_DEVICE_LOGS.txt`.

---

## 2. Cloudflare Workers Configuration & Wrangler Auth Status
- **Config File:** `backend/wrangler.toml` (`name = "ganjineh-api"`, `compatibility_date = "2026-11-24"`, `nodejs_compat`).
- **Environments Configured:**
  - Default (`local`), `env.development` (`ganjineh-api-dev`), and `env.production` (`ganjineh-api-prod`).
  - Both `development` and `production` define `DB` (D1) and `AI` (Workers AI) bindings and rate-limit/AI vars.
- **Wrangler Authentication (`npx wrangler whoami`):**
  - **Authenticated** as `omideafuri@gmail.com` via OAuth Token with `workers (write)`, `d1 (write)`, `ai (write)`, `secrets_store (write)`, etc.
  - **Two Accounts Present:**
    1. `kakino` (`90094ac88f53781e3517fc274b284fef`)
    2. `Omideafuri@gmail.com's Account` (`1bf3c277433e1cb657626744e98ede27`)
  - Neither `account_id` in `wrangler.toml` nor `CLOUDFLARE_ACCOUNT_ID` is pinned yet, so the target account must be selected before provisioning D1 or deploying.

---

## 3. D1 Database Configuration & Migrations
- **Database IDs:** `backend/wrangler.toml` still has placeholder `database_id = "00000000-0000-0000-0000-000000000000"` for both `ganjineh-db-dev` (`env.development`) and `ganjineh-db-prod` (`env.production`). No live remote D1 databases are bound yet.
- **Migrations (`backend/migrations/`):**
  1. `0001_initial_schema.sql`
  2. `0002_seed_rasht_neighborhoods.sql`
  3. `0003_ingestion_pipeline.sql`
  4. `0004_user_features_notifications.sql` (7 user tables with `ON DELETE CASCADE`, `dedup_key`, `filter_signature`, indexes).
- Verified locally via SQLite `d1-mock.ts`; not yet applied to a remote Cloudflare D1 database.

---

## 4. Workers AI Configuration & Model Assumptions
- **Configured Models (`backend/wrangler.toml` & `backend/src/ai/provider.ts`):**
  - Primary: `@cf/meta/llama-3.1-8b-instruct-fp8`
  - Fallback: `@cf/meta/llama-3.3-70b-instruct-fp8-fast`
  - Timeout: `AI_TIMEOUT_MS = "8000"`
- **Architecture:** `USER QUERY -> AI INTERPRETATION -> ZOD VALIDATION -> DETERMINISTIC FILTER ENGINE -> VERIFIED PROPERTY RESULTS`.
- **Verification Status:** Tested locally with mocked AI providers (`ai.test.ts`). **Not yet live-tested** against Cloudflare Workers AI; model availability and JSON-schema behavior on live `env.AI` remain to be verified after staging deployment.

---

## 5. Firebase & FCM Configuration
- **Android (`app/build.gradle.kts`, `AndroidManifest.xml`, `GanjinehMessagingService.kt`):**
  - `com.google.firebase:firebase-messaging:24.1.0` library is included without applying `com.google.gms.google-services` Gradle plugin because `google-services.json` is absent.
  - `POST_NOTIFICATIONS` permission, channel `ganjineh_property_alerts`, and deep-link `onNewIntent` routing are implemented and verified locally/on-device.
- **Backend (`backend/src/notifications/fcmClient.ts`):**
  - Uses FCM HTTP v1 with `FCM_PROJECT_ID` and `FCM_ACCESS_TOKEN` secrets.
  - **Gap:** `FCM_ACCESS_TOKEN` is a static Bearer token (Google OAuth2 tokens expire every 60 minutes) rather than automated OAuth2 service-account JWT minting (`FCM_SERVICE_ACCOUNT_JSON`).

---

## 6. Android Session Storage & Encryption
- **Implementation:** `SessionDataStore.kt` uses standard Jetpack **Preferences DataStore** (`ganjineh_auth_session`).
- **Encryption Status:** Tokens (`access_token`, `refresh_token`) are **not encrypted at rest** with Android Keystore / Tink; they rely on Android OS app-private sandboxing and `android:allowBackup="false"`. Passwords are never stored on disk.
- **Refresh Handling:** Backend supports `POST /api/v1/auth/refresh` with token rotation and reuse detection, while Android `RemoteUserAccountRepository` does not yet automatically retry `401` responses via `refreshToken`.

---

## 7. Android Debug, Staging & Release Build Configurations
- **Identity (`app/build.gradle.kts`):** `applicationId = "ir.ganjineh.app"`, `minSdk = 24`, `targetSdk = 34`, `compileSdk = 34`, `versionCode = 1`, `versionName = "1.0.0"`.
- **Build Types:**
  - `debug`: `API_BASE_URL = "http://10.0.2.2:8787/"` (emulator host).
  - `release`: `API_BASE_URL = "https://api.ganjineh.ir/"`, `isMinifyEnabled = true`, `isShrinkResources = true`, ProGuard rules configured, env-var signing config (`GANJINEH_KEYSTORE_*`).
  - **Missing `staging` buildType / flavor:** There is no dedicated `staging` build type pointing to a `workers.dev` staging URL.
- **Signing:** No keystore exists in the workspace (`*.jks` / `*.keystore` absent); release APK/AAB are currently unsigned.

---

## 8. Physical-Device Connectivity Configuration
- **ADB Device:** `3366d990` (Xiaomi `M2012K11AG`, Android `17` / SDK `37`, `1080x2400`) is connected and authorized (`device`).
- **Network Security (`network_security_config.xml`):** Disallows cleartext globally; permits cleartext HTTP only for `10.0.2.2`, `localhost`, and `127.0.0.1`.
- **Connectivity Gap:** Debug builds hardcode `http://10.0.2.2:8787/`, which works on emulators but is unreachable from a physical phone over USB (physical phones require either a `staging` HTTPS Worker URL or `http://127.0.0.1:8787/` paired with `adb reverse tcp:8787 tcp:8787`).

---

## 9. Existing Tests & Latest Build Status
- **Backend (`backend/`):** `npx tsc --noEmit` (0 errors); `npm test` -> **30 passed, 0 failed, 0 skipped** across 5 suites (all using SQLite `MockD1Database`). `wrangler deploy --dry-run --env production` passed.
- **Android (`app/`):** `testDebugUnitTest` -> **31 passed, 0 failed, 0 skipped** across 8 suites; `lintDebug` & `lintVitalRelease` -> 0 errors.
- **Latest Artifacts on Disk:**
  - `app/build/outputs/apk/debug/app-debug.apk` (`71,440,649` bytes) — installed & verified on `3366d990`.
  - `app/build/outputs/apk/release/app-release-unsigned.apk` (`52,916,417` bytes, unsigned).
  - `app/build/outputs/bundle/release/app-release.aab` (`23,717,901` bytes, unsigned).

---

## 10. Git Status, Ignored Files & Secret Exposure Risks
- **Git Status:** `D:\Antigravity\Ganjineh` is **not** a Git repository (`fatal: not a git repository`).
- **`.gitignore`:** Present at root and excludes `*.jks`, `*.keystore`, `*.p12`, `google-services.json`, `.env*`, `keystore.properties`, `local.properties`, `.dev.vars`, `build/`, `backend/node_modules/`, `backend/dist/`, `backend/.wrangler/`.
- **Secret Scan:** Zero keystores, `google-services.json`, `.env`, or `.dev.vars` files found in the workspace.

---

## Summary & Phase 10 Readiness

### A. What Is Already Configured
- Complete Android & Cloudflare Workers codebase (Phases 1–9), R8/ProGuard rules, `network_security_config.xml`, `allowBackup="false"`, `.gitignore`.
- Wrangler CLI authenticated (`omideafuri@gmail.com`) with write permissions for Workers, D1, AI, and Secrets.
- Physical Android phone (`3366d990`) connected via ADB with `app-debug.apk` verified.

### B. What Is Missing
- `account_id` selection & real `database_id`s in `backend/wrangler.toml`.
- Remote Cloudflare D1 databases (`ganjineh-db-dev`, `ganjineh-db-prod`) and remote migration execution.
- Deployed staging Worker (`ganjineh-api-dev`) and live Workers AI verification.
- Firebase project setup (`google-services.json`, `com.google.gms.google-services` plugin, backend OAuth2 FCM service-account token minting or `FCM_ACCESS_TOKEN`).
- Android `staging` build configuration (and optional `127.0.0.1:8787` / staging URL support for physical devices).
- Android Keystore/Tink encryption for `SessionDataStore` tokens and automatic `401` refresh-token retry.
- Android release keystore (`ganjineh-release.jks`) and Git initialization (`git init`).

### C. What You Personally Need to Configure Outside Antigravity
1. **Select Cloudflare Account:** Decide between `kakino` (`90094ac88f53781e3517fc274b284fef`) and `Omideafuri@gmail.com's Account` (`1bf3c277433e1cb657626744e98ede27`), and ensure Workers AI / D1 / custom domain (`api.ganjineh.ir`) are enabled on that account.
2. **Firebase Console:** Create/open the Firebase project, register Android app `ir.ganjineh.app`, download `google-services.json`, and generate a Firebase Service Account JSON key (for FCM HTTP v1).
3. **Android Release Keystore & Play Console:** Generate `ganjineh-release.jks` outside the repo, prepare store listing copy/screenshots/icon/Privacy Policy URL, and set up Google Play Console.

### D. Required Credentials & Accounts
- Cloudflare account (`omideafuri@gmail.com` — already logged in via Wrangler OAuth).
- Worker secrets (staging & prod): `ADMIN_API_KEY`, `FCM_PROJECT_ID`, and `FCM_SERVICE_ACCOUNT_JSON` (or rotating `FCM_ACCESS_TOKEN`).
- Firebase `google-services.json` (Android `app/`).
- Android release keystore + `GANJINEH_KEYSTORE_*` env vars.

### E. Security Risks Identified
1. **Unencrypted `SessionDataStore` (Medium):** Access/refresh tokens stored in plain Preferences DataStore (mitigated by `allowBackup="false"`, recommended to encrypt with Tink/Keystore in Phase 10).
2. **Static `FCM_ACCESS_TOKEN` (Medium):** Google OAuth2 access tokens expire after 1 hour; production needs automated JWT-to-OAuth2 minting in `FcmPushClient`.
3. **Per-Isolate In-Memory Rate Limiter (Medium):** Works per Worker isolate; production should pair it with Cloudflare WAF Rate Limiting Rules.
4. **No Git Version Control (Low/Operational):** Initialize `git init` after verifying `.gitignore` before adding any local configs.

### F. Recommended Implementation Order for Phase 10
1. **Confirm Target Cloudflare Account & Initialize Git** (`git init` + verify `.gitignore`).
2. **Provision Staging D1 & Deploy Staging Worker:** Create `ganjineh-db-dev`, update `wrangler.toml`, apply migrations `0001`–`0004` remotely, set staging secrets, deploy `ganjineh-api-dev`, and run **live Workers AI verification**.
3. **Upgrade FCM Backend Auth & Integrate `google-services.json`:** Implement OAuth2 service-account JWT minting in `FcmPushClient`, add `google-services.json` + Google Services Gradle plugin, and verify **live end-to-end FCM push** on `3366d990`.
4. **Android Hardening & Staging Build:** Add `staging` buildType pointing to `ganjineh-api-dev` URL, implement `401` refresh-token retry and optional Tink/Keystore token encryption in `SessionDataStore`, and run full live end-to-end tests on `3366d990`.
5. **Production Rollout & Signed AAB:** Provision `ganjineh-db-prod` + `ganjineh-api-prod` (with explicit approval), sign `app-release.aab` with the owner's keystore, verify with `apksigner`, and publish to Google Play Internal Testing.
