# Ganjineh — Phase 10, Step 6A: Physical Device to Local Backend Integration Report (`PHASE_10_STEP_6A_LOCAL_BACKEND_REPORT.md`)

**Date:** `2026-12-07`
**Git HEAD:** `12c54769a006a96a30cc0feba1b22e3df74a8263` (`12c5476`)
**Physical Device:** Xiaomi `M2012K11AG` (POCO F3), Serial `3366d990`, Android `17` / SDK `37`
**Mode:** Local testing only (no remote Cloudflare resources created, no Worker deployed, no Git commits made).

---

## 1. Local Worker & Connectivity Configuration
- **Actual Local Worker Port:** `8787` (`npx wrangler dev --env development --port 8787`, Wrangler `3.114.17`)
- **Local D1 Migration Results (`ganjineh-db-dev --local`):**
  - Applied all 4 migrations (`0001_initial_schema.sql`, `0002_seed_rasht_neighborhoods.sql`, `0003_ingestion_pipeline.sql`, `0004_user_features_notifications.sql`) to `.wrangler\state\v3\d1`.
  - Verified 18 SQLite tables exist (`users`, `user_sessions`, `user_favorites`, `user_saved_searches`, `device_tokens`, `notification_preferences`, `notifications`, `properties`, `neighborhoods`, etc.).
- **ADB Reverse Configuration:**
  - `adb -s 3366d990 reverse tcp:8787 tcp:8787` -> verified `UsbFfs tcp:8787 tcp:8787`.
- **Android Debug Base URL Configuration:**
  - Updated [app/build.gradle.kts](file:///d:/Antigravity/Ganjineh/app/build.gradle.kts) to accept `-PGANJINEH_DEBUG_API_BASE_URL` (defaulting to `http://10.0.2.2:8787/` for emulators; passed `-PGANJINEH_DEBUG_API_BASE_URL=http://127.0.0.1:8787/` for physical device `3366d990`).
  - Release (`https://api.ganjineh.ir/`) and `network_security_config.xml` cleartext restrictions remain unchanged.

---

## 2. Automated Test & Build Results (Baseline + Local)

| Suite / Build | Passed | Failed | Skipped | Environment |
|---|---:|---:|---:|---|
| Backend TypeScript (`npx tsc --noEmit`) | 1 | 0 | 0 | Local |
| Backend unit & E2E tests (`npm test`) | 30 | 0 | 0 | Local Node `--test` + `MockD1Database` (5 suites, mocked D1) |
| Android JVM unit tests (`testDebugUnitTest`) | 42 | 0 | 0 | Local JVM (10 suites, fake JVM cipher / local `ServerSocket`) |
| Android Debug Build (`assembleDebug`) | 1 | 0 | 0 | Local (`API_BASE_URL = http://127.0.0.1:8787/`) |

---

## 3. Real Local Worker & Physical-Device Integration Results

### A. Real Local Worker HTTP Integration Tests (`http://127.0.0.1:8787`)
Executed against live `wrangler dev --env development --port 8787` + local D1 using a disposable test account (deleted after test):
- `GET /api/v1/health`: **PASS** (`ok: true`, `database: true`, `environment: "development"`).
- `GET /api/v1/neighborhoods`: **PASS** (`8` seeded Rasht neighborhoods returned).
- `POST /api/v1/auth/register`: **PASS** (`ok: true`, session issued).
- `GET /api/v1/profile`: **PASS** (`ok: true`, `displayName` returned).
- `POST /api/v1/favorites` & `GET /api/v1/favorites`: **PASS** (`ok: true`, `1` item persisted & retrieved).
- `POST /api/v1/saved-searches` & `GET /api/v1/saved-searches`: **PASS** (`ok: true`, `1` item persisted & retrieved).
- `POST /api/v1/auth/logout` + old token check: **PASS** (old token rejected with HTTP `401`).
- `POST /api/v1/auth/login` + `POST /api/v1/auth/refresh` rotation + `/api/v1/auth/me`: **PASS** (`ok: true`).
- Invalid Bearer token check: **PASS** (HTTP `401`).
- `DELETE /api/v1/profile` cleanup: **PASS** (`ok: true`).

### B. Physical-Device Validation (`3366d990`, POCO F3)
- **App Launch (`http://127.0.0.1:8787/` build):** **PASS** (`LaunchState: COLD`, `TotalTime: 1927ms`).
- **On-Device Registration & Sync:** **PASS** — Registered a disposable local test user directly from Profile Auth sheet over ADB reverse; UI displayed `"حساب کاربری ساخته شد و اطلاعات همگام‌سازی شدند"` and updated header to `<disposable-user>` (`متصل`).
- **Encrypted Session Persistence Across Restart:** **PASS** — Executed `am force-stop ir.ganjineh.app` and cold relaunch (`TotalTime: 1338ms`); Profile restored the authenticated session (`متصل`) from AndroidKeyStore-encrypted `SessionDataStore`.
- **Home, Search, Profile & Logcat:** **PASS** — Navigated Home, Search, Profile; `logcat --pid=5068 *:E` recorded **0** errors/exceptions and **0** leaked tokens/passwords.
- **Screenshots Captured (scratch):** `device_registered.png`, `device_after_restart.png`.

---

## 4. Known Blockers / Notes
- **Live Remote Workers AI / Live FCM:** Not part of Step 6A (local testing only; remote Cloudflare resources and Firebase setup await subsequent approved steps).
- **Working Tree Note:** [app/build.gradle.kts](file:///d:/Antigravity/Ganjineh/app/build.gradle.kts) has the `-PGANJINEH_DEBUG_API_BASE_URL` property lookup added (not committed yet, per no-commit rule).
