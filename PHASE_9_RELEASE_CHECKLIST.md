# Ganjineh — Phase 9 Release & Store Readiness Checklist (`PHASE_9_RELEASE_CHECKLIST.md`)

## 1. Android Build & Identity Verification
- [x] `applicationId`: `ir.ganjineh.app` (`app/build.gradle.kts`)
- [x] `minSdk`: `24`, `targetSdk`: `34`, `compileSdk`: `34`
- [x] `versionCode`: `1`, `versionName`: `1.0.0`
- [x] Release R8 minification (`isMinifyEnabled = true`) & resource shrinking (`isShrinkResources = true`)
- [x] ProGuard rules configured for Kotlinx Serialization, Retrofit, OkHttp, MapLibre, Room, Firebase Messaging
- [x] Network Security Config (`cleartextTrafficPermitted="false"` for release; `10.0.2.2`/`localhost` only for dev)
- [x] `android:allowBackup="false"` in `AndroidManifest.xml`
- [x] Vector launcher icon (`@drawable/ic_ganjineh_launcher`) configured
- [ ] Release keystore generated & stored securely outside repository (Owner action)
- [ ] Signed `app-release.aab` verified with `apksigner` / Play App Signing (Blocked on keystore)

## 2. Permissions & Privacy Declarations
- [x] `INTERNET` — API & OSM map tile requests
- [x] `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` — Optional "Show my location" on Rasht Map
- [x] `POST_NOTIFICATIONS` — Android 13+ property alerts
- [x] `ACCESS_BACKGROUND_LOCATION` — **Not declared** (verified absent)

## 3. Google Play / Store Listing (Owner Action Required)
- [ ] **App Title (Persian):** گنجینه — جستجوی هوشمند ملک در رشت (owner to finalize)
- [ ] **Short Description (<= 80 chars):** Owner to provide final Persian store copy
- [ ] **Full Description:** Owner to provide final Persian store copy
- [ ] **Screenshots:** Capture from physical/emulated device (Home, MapLibre Rasht, Search + AI Assistant, Saved, Profile/Notifications)
- [ ] **High-Res Store Icon (512x512 PNG) & Feature Graphic (1024x500 PNG):** Owner/designer to export
- [ ] **Privacy Policy URL:** Owner to host and supply live HTTPS URL
- [ ] **Data Safety Declaration:**
  - Account info (phone/email, display name) — collected for authentication & sync, encrypted in transit (HTTPS)
  - Approximate/precise location (optional, user-triggered on Map) — not shared with third parties
  - Device/push tokens (FCM) — used solely for property alert notifications
  - Account deletion supported in-app (`Profile -> اطلاعات حساب -> حذف دائمی حساب کاربری`) and via `DELETE /api/v1/profile`
- [ ] **Content Rating & Target Audience:** Real estate / general audience (18+ / general)
- [ ] **Internal Testing Track:** Upload signed AAB to Google Play Console Internal Testing track after Firebase `google-services.json` and staging Worker URL verification
