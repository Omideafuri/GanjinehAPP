# Ganjineh — Phase 9 Real Device Test Report (`PHASE_9_DEVICE_TEST_REPORT.md`)

## 1. Device Information
- **Device Model:** Xiaomi `M2012K11AG` (`alioth_global`, POCO F3)
- **Serial:** `3366d990` (ADB status: `device`)
- **Android Version:** `17`
- **SDK Level:** `37`
- **Screen Resolution / Density:** `1080x2400` (`440 dpi` physical, `396 dpi` override)
- **Available Storage:** `50G` free (`/data/user/0`, `54%` used)
- **Test Date:** `2026-12-07`

---

## 2. Bug Discovered & Fixed During Real-Device Session

### Bug #1 (CRITICAL — Fixed & Re-verified)
- **Symptom:** App crashed immediately (`FATAL EXCEPTION: main`) upon tapping the **نقشه** (Map) tab.
- **Root Cause:** In `app/src/main/java/ir/ganjineh/app/feature/map/OsmMapConfig.kt`, `HttpRequestUtil.setOkHttpClient(tileHttpClient)` was called at line 117 **before** `MapLibre.getInstance(appContext)` at line 118. MapLibre's `HttpRequestImpl.<clinit>` calls `MapLibre.getApplicationContext()`, throwing `MapLibreConfigurationException`.
- **Evidence:** Raw stack trace saved in `PHASE_9_DEVICE_LOGS.txt` (PID `23551` & `23946`).
- **Fix:** Swapped lines 117–118 in `OsmMapConfig.kt` so `MapLibre.getInstance(appContext)` executes before `HttpRequestUtil.setOkHttpClient(tileHttpClient)`.
- **Regression Verification:** Rebuilt `assembleDebug testDebugUnitTest` (`BUILD SUCCESSFUL`, 31/31 unit tests pass), reinstalled on `3366d990`, launched `MainActivity` (PID `24466`), opened Map tab, panned map, returned to Map tab from Search/Profile — **0 crashes**, OpenStreetMap Rasht tiles rendered cleanly.

---

## 3. Real-Device Test Matrix

| Area | Result | Evidence | Issues |
|---|---|---|---|
| Installation | PASS | `adb -s 3366d990 install -r app-debug.apk` -> `Success` | None |
| Startup | PASS | `LaunchState: COLD`, `TotalTime: 2051ms` (PID `24466`) | None |
| Navigation | PASS | Navigated across Home, Map, Search, Saved, Profile tabs & back | None |
| Persian RTL | PASS | Screenshots (`home.png`, `search.png`, `saved.png`, `profile.png`, sheets) show Vazirmatn RTL, Persian numerals, proper alignment | Minor: 3rd search card metadata (`۲ روز پیش`) wraps `پیش` onto 2nd line |
| Search | PASS | Suggested chip `آپارتمان در گلسار` filtered `۷ نتیجه` -> `۲ نتیجه` | None |
| Property details | NOT TESTED | Dedicated Property Details screen deferred in prior phases; preview cards verified on Home/Map/Search/Saved | Deferred screen |
| MapLibre | PASS | Crashed initially (`Bug #1`), fixed in `OsmMapConfig.kt`, re-verified with pan & tab re-entry | Benign `Mbgl-HttpRequest: Unable to parse resourceUrl` warning (no glyphs URL) |
| OSM tiles | PASS | `map_fixed.png` displays Rasht OSM tiles (`بلوار گلسار`, `بلوار معلم`, `منطقه ۲`) & `OpenStreetMap contributors ©` attribution | None |
| Location | PASS | Custom Persian rationale dialog + Android system location dialog (`Precise`/`Approximate`/`Don't allow`/`While using the app`) tested; app remained stable | None |
| AI interface | PASS | `ai_sheet.png`, `ai_offline_error.png`, `ai_timeout.png` show input, loading spinner, and unavailable fallback | Minor UX: raw OkHttp connect timeout string shown in error box |
| Live AI | BLOCKED | Debug `API_BASE_URL` points to `http://10.0.2.2:8787/` (emulator host) and no remote staging Worker is deployed | No live backend reachable from physical phone |
| Guest mode | PASS | Profile displays `کاربر مهمان`, `حالت مهمان · رشت، گیلان`, local favorites (`۲`), and guest Notification Center prompt | None |
| Authentication | BLOCKED | Auth bottom sheet (`ورود`/`ثبت‌نام`) verified visually (`profile_auth_sheet.png`); live register/login/logout blocked without reachable backend | Same as Live AI (`10.0.2.2:8787` unreachable) |
| Favorites | PASS | Room-backed favorites (`۲ ملک در فهرست شما`, comparison badge `مقایسه (۱)`) verified in `saved.png` & Profile badge | None |
| Saved searches | NOT TESTED | Local/remote saved search sheet UI compiled & unit-tested (`UserFeaturesTest`), not tapped interactively on device | Remote sync blocked on backend |
| Notifications | PASS (Local/Permission) / BLOCKED (Live FCM) | Android 17 `POST_NOTIFICATIONS` system dialog (`notif_permission_dialog.png`) triggered & granted; live FCM push blocked without `google-services.json` & FCM credentials | Live FCM untested |
| Deep links | PASS | `am start -W -n ir.ganjineh.app/.MainActivity --es ganjineh_property_id "sample-1"` delivered `onNewIntent` and routed to Search without crash | None |
| Network recovery | PASS (Timeout/Fallback) | 10s connect timeout transitioned cleanly to `هوش مصنوعی در دسترس نیست — جستجوی عادی فعال است` without crash | Raw OkHttp message shown in AI error banner |
| Crash stability | PASS (After Fix) | PID `24466` remained alive with 0 `FATAL EXCEPTION` / `AndroidRuntime` errors across all post-fix stages | Initial crash (`Bug #1`) fixed & logged in `PHASE_9_DEVICE_LOGS.txt` |

---

## 4. Final Assessment

**Assessment:** **DEVICE VERIFIED WITH ISSUES**

1. **Bugs Discovered:** 1 Critical crash (`MapLibreConfigurationException` in `OsmMapConfig.kt`). Also noted 2 minor UX/dev-config items (raw OkHttp timeout message in AI error banner; `10.0.2.2:8787` debug base URL requires emulator or `adb reverse` + `127.0.0.1` for physical phones).
2. **Bugs Fixed:** 1 (`OsmMapConfig.kt`: moved `MapLibre.getInstance(appContext)` before `HttpRequestUtil.setOkHttpClient(tileHttpClient)`).
3. **Remaining Bugs:** Minor UX polish on AI network error message formatting and metadata wrapping on narrow search card rows; no crashes or blocking device bugs remain.
4. **Tests Blocked by Unavailable Infrastructure:** Live AI inference, live Auth/Favorites/Saved-Search backend sync, and live FCM push delivery (no deployed staging Worker or Firebase `google-services.json` / FCM credentials).
5. **Screenshots Captured (in conversation scratch folder):** `home.png`, `map.png` (pre-fix crash), `map_fixed.png`, `map_location_dialog.png`, `map_after_location_grant.png`, `search.png`, `ai_sheet.png`, `ai_offline_error.png`, `ai_timeout.png`, `saved.png`, `profile.png`, `profile_auth_sheet.png`, `profile_notif_center.png`, `profile_notif_settings.png`, `notif_permission_dialog.png`, `deeplink.png`.
6. **Build Results:** `.\gradlew.bat assembleDebug testDebugUnitTest` -> `BUILD SUCCESSFUL` after fix.
7. **Updated Test Counts:** Android JVM unit tests: **31 passed, 0 failed, 0 skipped** (8 suites); Backend: **30 passed, 0 failed, 0 skipped** (5 suites, unchanged).
8. **Recommended Next Actions:**
   - Deploy Cloudflare Workers staging (`development`) and configure `google-services.json` + FCM credentials to run live AI, Auth, and FCM push verification on `3366d990`.
   - Optionally map OkHttp socket/timeout exceptions in `RemoteAiDataSource` to a user-friendly Persian message.
   - Generate the release keystore and build/verify the signed `app-release.aab` when ready for internal testing.
