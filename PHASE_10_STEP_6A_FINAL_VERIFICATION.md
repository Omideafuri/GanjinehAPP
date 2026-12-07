# Ganjineh — Phase 10, Step 6A.1: Local Android Integration Final Verification (`PHASE_10_STEP_6A_FINAL_VERIFICATION.md`)

**Date:** `2026-12-07`
**Physical Device:** Xiaomi `M2012K11AG` (POCO F3), ADB Serial `3366d990`, Android `17` / SDK `37`
**Local Backend:** `npx wrangler dev --env development --port 8787` (`http://127.0.0.1:8787/` via `adb -s 3366d990 reverse tcp:8787 tcp:8787`)
**Mode:** Local integration only (no Cloudflare staging/production deployment, no remote resources created, no Git commits made).

---

## 1. Code Fix Applied During Step 6A.1
- **Finding:** `UserAccountRepository` defined `syncFavoriteAdd` / `syncFavoriteRemove`, but `HomeViewModel`, `MapViewModel`, `SearchViewModel`, and `SavedViewModel` only called `favoritesRepository.toggleFavorite(...)` locally.
- **Fix:** Added `toggleAndSyncFavorite(propertyId)` to [UserAccountRepository.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/data/repository/UserAccountRepository.kt) (using `sessionDataStore.getCurrentSession()`) and wired it into [HomeViewModel.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/feature/home/HomeViewModel.kt), [MapViewModel.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/feature/map/MapViewModel.kt), [SearchViewModel.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/feature/search/SearchViewModel.kt), and [SavedViewModel.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/feature/saved/SavedViewModel.kt) (and stubbed in [UserFeaturesTest.kt](file:///d:/Antigravity/Ganjineh/app/src/test/java/ir/ganjineh/app/feature/profile/UserFeaturesTest.kt)).

---

## 2. Real Physical-Device + Local Worker Integration Results

### A. Android Favorites Synchronization — **PASS**
- Registered a fresh disposable account (`<disposable-user>`) on `3366d990`; guest favorites (`prop-2`, `prop-3`) migrated to local D1 (`fav_count: 2`).
- Tapped heart on `prop-1` (`آپارتمان مدرن در گلسار`) on Home -> local D1 `user_favorites` updated to `['prop-1', 'prop-2', 'prop-3']`.
- Executed `am force-stop ir.ganjineh.app` + cold restart -> Saved tab displayed `۳ ملک در فهرست شما` including `prop-1` (`sync_fav_added.png`).
- Tapped heart again on `prop-1` to remove -> local D1 `user_favorites` updated to `['prop-2', 'prop-3']`.

### B. Android Saved Search Synchronization — **PASS (Manual) / BLOCKED (Live AI)**
- Selected `آپارتمان در گلسار` on Search tab and tapped Save Search -> local D1 `user_saved_searches` created `ss_82acb50fc7b39f528f5d` (`is_enabled: 1`, `frequency: "instant"`).
- Executed `am force-stop ir.ganjineh.app` + cold restart -> Profile -> `جستجوهای ذخیره‌شده` restored `آپارتمان در گلسار` (`۱` badge, `saved_searches_restored.png`).
- Switched frequency to `خلاصه روزانه` and toggled Switch off in Android UI -> local D1 updated to `is_enabled: 0`, `frequency: "daily_digest"`.
- Tapped Delete (`حذف جستجو`) in Android UI -> local D1 `COUNT(*)` became `0`.
- **AI-Interpreted Saved Search:** **BLOCKED** — live Workers AI inference was intentionally not invoked against remote Cloudflare AI during local Step 6A.1 testing (verified via unit tests in `UserFeaturesTest`).

### C. Physical-Device Automatic Token Refresh — **PASS**
- Expired **only** the disposable user's active session in local D1 (`UPDATE user_sessions SET expires_at='2020-01-01T00:00:00.000Z' WHERE user_id='<disposable-user-id>'`), leaving `refresh_expires_at` valid and `revoked_at = NULL`.
- Force-stopped & relaunched `ir.ganjineh.app` on `3366d990` and opened Profile (`syncAccountData()`):
  - Local Worker logs observed `401` on initial `/favorites`, `/saved-searches`, `/notification-preferences`, `/notifications` calls, **exactly 1** `POST /api/v1/auth/refresh 200 OK (200ms)`, and `200 OK` on all retried calls.
  - Local D1 `user_sessions` confirmed rotation: old session marked `revoked_at` non-null, and **1** new active session (`expires_at` +7d, `revoked_at: null`) created.
  - Executed a second `am force-stop` + cold restart -> `<disposable-user>` (`متصل`) remained authenticated (`device_after_token_refresh.png`) and subsequent `/favorites`, `/saved-searches`, `/notification-preferences`, `/notifications` all returned `200 OK`.
- **Transient Network Failure Preservation:** Verified via `TokenRefreshAuthenticatorTest` (`HTTP 500`, malformed JSON, incomplete `200` payload).

---

## 3. Regression & Logcat Verification
- **Backend (`npm test`, mocked D1):** `npx tsc --noEmit` (0 errors); **30 passed, 0 failed, 0 skipped** (5 suites).
- **Android JVM (`testDebugUnitTest`):** **42 passed, 0 failed, 0 skipped** (10 suites) + `assembleDebug` (`BUILD SUCCESSFUL`).
- **Logcat (`--pid=7385 *:E`):** **0** errors/exceptions and **0** leaked tokens or passwords.
- **Cleanup:** Deleted disposable test user and test properties `prop-1`..`prop-3`, `local-test-prop-1` from local D1; verified `adb -s 3366d990 reverse --list` (`UsbFfs tcp:8787 tcp:8787`).
