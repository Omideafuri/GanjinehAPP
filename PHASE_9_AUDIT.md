# Ganjineh — Phase 9 Repository & Environment Audit (`PHASE_9_AUDIT.md`)

**Audit Date:** 2026-12-07  
**Project Root:** `D:\Antigravity\Ganjineh`  
**Scope:** Full read-only inspection of Android (`app/`), Backend (`backend/`), D1 migrations, Gradle/build configuration, security posture, and test/runtime environment prior to Phase 9 hardening.

---

## 1. Current Architecture

- **Android (`ir.ganjineh.app`):**
  - Kotlin + Jetpack Compose + Material 3, RTL-first (`supportsRtl="true"`, Vazirmatn font family).
  - Hilt DI (`DatabaseModule`, `RepositoryModule`, `NetworkModule`), Room (`ganjineh.db`), Jetpack DataStore (`UserPreferencesDataStore`, `SessionDataStore`), Retrofit + OkHttp + Kotlinx Serialization, Coil, MapLibre Android SDK `12.3.1` (standard OpenStreetMap raster tiles), Firebase Messaging `24.1.0` (library-only, no `google-services.json`).
  - 5-tab navigation: Home, Map, Search (+ AI Assistant), Saved, Profile (+ Auth, Notification Center, Notification Settings, Saved Searches, History, Display Settings).
- **Backend (`ganjineh-api`):**
  - Cloudflare Workers + TypeScript (`5.7.3`) + Zod (`3.24.2`) + Cloudflare D1 (`DB`) + Cloudflare Workers AI (`AI`).
  - Modular layout: `routes/` (`v1.ts`, `auth.ts`, `user.ts`, `ai.ts`, `admin.ts`), `services/`, `repositories/`, `auth/` (`crypto.ts`, `authService.ts`), `ai/` (`interpreterService.ts`, `provider.ts`, `schemas.ts`), `notifications/` (`notificationEngine.ts`, `fcmClient.ts`, `quietHours.ts`), `ingestion/`, `middleware/` (`security.ts`, `auth.ts`).
  - 4 D1 SQL migrations (`0001`–`0004`).

---

## 2. Environment & Tooling Status

- **JDK:** Eclipse Temurin JDK 17 (`C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot`).
- **Android SDK:** Installed at `%LOCALAPPDATA%\Android\Sdk` (`compileSdk = 34`, `targetSdk = 34`, `minSdk = 24`).
- **Gradle:** Wrapper `8.11.1`, AGP `8.7.3`, Kotlin `2.0.21`, KSP `2.0.21-1.0.26`.
- **Git:** `D:\Antigravity\Ganjineh` is **not** initialized as a Git repository (`fatal: not a git repository`). No `.gitignore` exists at root.
- **Devices / Emulators:** `adb devices` reports **0** attached devices/emulators.
- **External Credentials:** No `google-services.json`, no live Cloudflare API token / D1 database IDs, no live FCM project/access token, and no Android release keystore are present in the workspace.

---

## 3. Audit Findings by Severity

### Critical Issues
1. **Missing Release Signing & R8/ProGuard Configuration (`app/build.gradle.kts`, `app/proguard-rules.pro`):**
   - `buildTypes.release` has `isMinifyEnabled = false` and `proguard-rules.pro` is empty (`# Add project specific ProGuard rules here.`).
   - Enabling R8 without keep rules for Kotlinx Serialization, Retrofit, OkHttp, MapLibre, Room, and Firebase Messaging would break release builds/runtime deserialization.
   - No `signingConfig` is configured for release APK/AAB generation.
2. **Incomplete Production Worker Configuration (`backend/wrangler.toml`):**
   - `[env.production]` is missing `[env.production.ai]` (`binding = "AI"`) and AI/rate-limit `[env.production.vars]` (`AI_MODEL`, `AI_FALLBACK_MODEL`, `AI_TIMEOUT_MS`, `RATE_LIMIT_MAX_REQUESTS`, `RATE_LIMIT_WINDOW_SECONDS`), and uses placeholder `database_id = "00000000-0000-0000-0000-000000000000"`.
3. **Device Backup & Cleartext Exposure (`app/src/main/AndroidManifest.xml`):**
   - `android:allowBackup="true"` allows ADB/cloud backup extraction of `ganjineh_auth_session` DataStore and `ganjineh.db`.
   - No explicit `android:networkSecurityConfig` is defined to enforce HTTPS-only in release on API 24–27 while allowing `10.0.2.2` / `localhost` in debug.

### High-Priority Issues
4. **CORS Allowed Methods Too Restrictive (`backend/src/middleware/security.ts`):**
   - `Access-Control-Allow-Methods` only returns `"GET, OPTIONS"`, omitting `POST, PATCH, PUT, DELETE` needed by Phase 7/8 endpoints.
5. **No Auth/AI Endpoint Brute-Force Protection & Unbounded Rate-Limit Map (`backend/src/middleware/security.ts`):**
   - Single global IP rate limit (`120/60s`) applies equally to `/api/v1/auth/login`, `/api/v1/auth/register`, and `/api/v1/ai/*` without stricter per-route throttling, and `rateBuckets` has no size cap/eviction.
6. **Missing Refresh-Token Rotation Execution & 401 Retry on Android (`UserAccountRepository.kt`):**
   - Backend supports `POST /api/v1/auth/refresh`, but Android `RemoteUserAccountRepository` does not automatically refresh expired access tokens or expose a refresh flow.
7. **Notification Deep-Link Extras Not Consumed (`MainActivity.kt`):**
   - `GanjinehMessagingService` attaches `EXTRA_PROPERTY_ID` and `EXTRA_NOTIFICATION_ID` to notification `PendingIntent`, but `MainActivity` does not read or route them on launch/newIntent.
8. **Missing Launcher Icon Resources (`app/src/main/res`):**
   - No `mipmap-*` launcher icon resources exist, which is required for Android release packaging and store submission.
9. **Missing Root `.gitignore`:**
   - Without `.gitignore`, keystores, `local.properties`, `.env`, `build/`, and `node_modules/` risk accidental commit once Git is initialized.

### Medium-Priority Issues
10. **Password Hash Format Not Versioned (`backend/src/auth/crypto.ts`):**
    - Uses `PBKDF2-SHA256` with `100_000` iterations (the maximum supported by Cloudflare Workers `crypto.subtle` PBKDF2), stored as raw `salt:hash` without algorithm/iteration version prefix for future migration.
11. **FCM Token Strategy (`backend/src/notifications/fcmClient.ts`):**
    - Relies on a static `FCM_ACCESS_TOKEN` env secret; Google OAuth2 access tokens expire after 1 hour, so production requires either automated OAuth2 JWT-to-token minting or an external token-rotation job.
12. **Unencrypted Preferences DataStore for Auth Tokens (`SessionDataStore.kt`):**
    - Access and refresh tokens sit in plain `Preferences DataStore` (mitigated once `allowBackup="false"`, and should be noted in Security Audit / Data Safety).
13. **Database Query / Foreign-Key Pragma Verification:**
    - Local/mock D1 test harness must enforce `PRAGMA foreign_keys = ON` and verify cascade deletes across all 7 user tables in `0004_user_features_notifications.sql`.

### Low-Priority Issues
14. **Observability / Crash Reporting:**
    - No structured request ID / latency logging middleware on backend and no Android crash-reporting integration (documented for owner decision to avoid unapproved third-party SDKs).
15. **Android `compileSdk` / `targetSdk`:**
    - Currently `34`; acceptable today, though Google Play requires targeting recent API levels on future annual deadlines.

---

## 4. Testing Gaps Identified

1. Backend has 25 unit/service tests using `MockD1Database`, but needs **end-to-end integration tests** covering token rotation, reuse/revocation, concurrent notification deduplication, malformed payloads, empty datasets, DB errors, and AI timeout/fallback.
2. Android has 31 unit tests, but **0 instrumentation tests** executed (no connected emulator/device), **no lint report** generated yet, and **no release/AAB build** verified yet.
3. Live Cloudflare Workers AI and live FCM device delivery are **blocked** on external credentials and physical/emulated Android device availability.

---

## 5. Recommended Remediation Order (Stages 2–10)

1. **Stage 2:** Run & expand backend E2E integration tests (valid/invalid payloads, auth lifecycle, rotation, isolation, concurrency, DB/AI failure modes).
2. **Stage 3:** Audit all 4 D1 migrations (`0001`–`0004`), verify cascade deletes & indexes, and document backup/restore procedures.
3. **Stage 4:** Verify AI provider config, schemas, deterministic filter boundary, timeout/fallback behavior, and document live-test status.
4. **Stage 5:** Fix security findings (versioned password hash format, CORS methods, tighter auth/AI rate limiting + bucket eviction, `allowBackup="false"`, `network_security_config.xml`, Android deep-link/token refresh hardening) and write `PHASE_9_SECURITY_AUDIT.md`.
5. **Stage 6:** Verify FCM flow, token refresh, and document blocked live device/credential checks.
6. **Stage 7:** Run Android unit tests + `lintDebug` + compile instrumentation tests if feasible, build full verification matrix in `PHASE_9_TEST_REPORT.md`.
7. **Stage 8:** Review performance, reliability, structured logging, and monitoring signals.
8. **Stage 9:** Configure R8/ProGuard rules, launcher icon, `.gitignore`, env-var release signing, run `assembleRelease` / `bundleRelease` (or document signing block), and create `PHASE_9_RELEASE_CHECKLIST.md`.
9. **Stage 10:** Write `PHASE_9_DEPLOYMENT_GUIDE.md` and present final Phase 9 report.
