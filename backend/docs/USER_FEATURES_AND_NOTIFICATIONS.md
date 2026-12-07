# Ganjineh Phase 8 — User Features, Authentication, Saved Searches & Notifications

## 1. Overview
Phase 8 upgrades Ganjineh from a local-first property discovery app into a personalized real-estate monitoring platform for Rasht, Gilan, Iran, while preserving full **Guest Mode** support.

---

## 2. Guest Mode Behavior
- Users can browse properties, inspect the Map, use AI Search, save local Favorites (Room `favorites`), and save local Searches (Room `saved_searches`) without creating an account.
- When `SessionDataStore` has no active token (`isAuthenticated = false`), the Profile screen displays **کاربر مهمان** (`حالت مهمان · رشت، گیلان`).
- Authenticated-only capabilities (server-backed notification center, push alerts, cross-device sync) prompt the user gently without blocking discovery.

---

## 3. Authentication Architecture & Session Lifecycle
- **Identifiers:** Normalized Iranian phone numbers (`09XXXXXXXXX`, `9XXXXXXXXX`, `+989XXXXXXXXX` -> `989XXXXXXXXX`) or lowercased emails.
- **Password Hashing:** Web Crypto `PBKDF2-SHA256` (`100_000` iterations, random 16-byte salt, constant-time comparison) in `backend/src/auth/crypto.ts`.
- **Sessions (`user_sessions`):**
  - Access token: 24h TTL, SHA-256 hashed in D1 (`token_hash`).
  - Refresh token: 30d TTL, SHA-256 hashed in D1 (`refresh_token_hash`), rotated on `POST /api/v1/auth/refresh`.
  - Revocation: `POST /api/v1/auth/logout` marks `revoked_at` on the active session.
- **Client Storage:** `SessionDataStore` (`ganjineh_auth_session` Preferences DataStore) stores tokens and profile summary; passwords are never stored on disk.

### Auth Endpoints
- `POST /api/v1/auth/register` — `{ identifier, password, displayName }`
- `POST /api/v1/auth/login` — `{ identifier, password }`
- `POST /api/v1/auth/refresh` — `{ refreshToken }`
- `POST /api/v1/auth/logout` — Bearer auth
- `GET /api/v1/auth/me` — Bearer auth

---

## 4. D1 Schema (`0004_user_features_notifications.sql`)
Tables added in `backend/migrations/0004_user_features_notifications.sql`:
- `users` (`id`, `identifier`, `identifier_type`, `password_hash`, `display_name`, `contact_phone`, `is_active`)
- `user_sessions` (`id`, `user_id`, `token_hash`, `refresh_token_hash`, `expires_at`, `refresh_expires_at`, `revoked_at`)
- `user_favorites` (`user_id`, `property_id`, `created_at` — `PRIMARY KEY (user_id, property_id)`)
- `user_saved_searches` (`id`, `user_id`, `title`, `original_query`, `filters_json`, `filter_signature`, `is_enabled`, `frequency`, `last_evaluated_at`)
- `device_tokens` (`id`, `user_id`, `fcm_token`, `platform`, `is_active`, `last_seen_at`)
- `notification_preferences` (`user_id`, `new_matches_enabled`, `price_drops_enabled`, `status_updates_enabled`, `general_enabled`, `frequency`, `quiet_hours_enabled`, `quiet_start_hhmm`, `quiet_end_hhmm`, `timezone`)
- `notifications` (`id`, `user_id`, `property_id`, `saved_search_id`, `event_type`, `title`, `body`, `payload_json`, `dedup_key` UNIQUE, `is_read`, `delivery_status`, `retry_count`, `next_attempt_at`)

---

## 5. Profile Management & Account Deletion
- `GET /api/v1/profile` / `PATCH /api/v1/profile` (`displayName`, `contactPhone`)
- `DELETE /api/v1/profile` — Permanently removes user account and cascades through sessions, favorites, saved searches, device tokens, preferences, and notifications; client clears `SessionDataStore` and reverts to Guest Mode.

---

## 6. Favorites & Guest-to-Account Migration
- `GET /api/v1/favorites`, `POST /api/v1/favorites`, `DELETE /api/v1/favorites/:propertyId`
- `POST /api/v1/guest/migrate`:
  - Automatically invoked by `RemoteUserAccountRepository` immediately after `login()` or `register()`.
  - Idempotent: `INSERT OR IGNORE` for favorites and `filter_signature` deduplication for saved searches.
  - Verifies property IDs exist in D1 `properties` before inserting into `user_favorites`.

---

## 7. Saved Searches & AI Saved Searches
- Endpoints: `GET /api/v1/saved-searches`, `POST /api/v1/saved-searches`, `PATCH /api/v1/saved-searches/:id`, `DELETE /api/v1/saved-searches/:id`.
- Supports toggling `isEnabled`, switching `frequency` (`instant`, `daily_digest`), and saving AI-interpreted queries directly from `AiAssistantSheet` (`ذخیره جستجو`) via `SearchViewModel.onSaveAiPreviewAsSavedSearch()`.

---

## 8. Notification Engine & Trigger Rules
Implemented in `backend/src/notifications/notificationEngine.ts`:
- **`new_match`:** Evaluates enabled saved searches against newly ingested properties (`category`, `transactionType`, `neighborhood`, `minPrice`/`maxPrice`, `minArea`/`maxArea`, `minBedrooms`, `query` normalized with `PersianNormalizer`).
- **`price_drop`:** Notifies users who favorited a property when its price decreases (`newPrice < oldPrice`).
- **`status_change`:** Notifies users who favorited a property when its status changes (e.g., `sold`, `archived`, `expired`).
- **Idempotency:** Every notification uses a deterministic `dedup_key` (e.g., `new_match:<userId>:<savedSearchId>:<propertyId>`).
- **Quiet Hours & Digest:** `quietHours.ts` checks `Asia/Tehran` (or user timezone) against `quietStartHhmm`..`quietEndHhmm` (supporting overnight windows like `23:00`–`08:00`) and defers `next_attempt_at` to quiet end or digest time without dropping notifications.
- **Retry & Token Cleanup:** `dispatchPending()` retries transient failures up to `MAX_RETRIES = 3` and deactivates invalid FCM tokens (`UNREGISTERED` / `INVALID_ARGUMENT`).

---

## 9. FCM Push Setup (Android & Backend)
- **Android:**
  - `POST_NOTIFICATIONS` permission declared in `AndroidManifest.xml` and requested on Android 13+ in Notification Settings.
  - `GanjinehMessagingService` handles `onNewToken` and `onMessageReceived`, creating channel `ganjineh_property_alerts` and attaching `EXTRA_PROPERTY_ID` / `EXTRA_NOTIFICATION_ID` deep-link extras.
- **Backend (`FcmPushClient`):**
  - Uses Cloudflare Worker secrets `FCM_PROJECT_ID` and `FCM_ACCESS_TOKEN` (never committed to git or bundled in Android).

---

## 10. In-App Notification Center & Preferences
- `GET /api/v1/notifications?page=1&limit=30` (returns `items`, `unreadCount`, `hasMore`)
- `POST /api/v1/notifications/:id/read`, `POST /api/v1/notifications/read-all`, `DELETE /api/v1/notifications/:id`
- `GET /api/v1/notification-preferences`, `PUT /api/v1/notification-preferences`
- Accessible in Android from Profile -> **مرکز اعلان‌ها** and **تنظیمات اعلان‌ها**, and via the Home top-bar bell button.

---

## 11. Verification Commands (Windows PowerShell)

### Backend Typecheck & Tests
```powershell
Push-Location "d:\Antigravity\Ganjineh\backend"
npx tsc --noEmit
npm test
Pop-Location
```

### Android Build & Unit Tests
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:GRADLE_OPTS = "-Djava.net.preferIPv4Stack=true"
.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon --no-watch-fs --console=plain
```

---

## 12. Troubleshooting
- **Notifications not delivered during night:** Check `quietHoursEnabled` (`23:00`–`08:00` `Asia/Tehran`) or `frequency = "daily_digest"`; notifications are stored in the in-app Notification Center and deferred for push.
- **FCM not configured in local dev:** `FcmPushClient` returns a `failed` result without crashing; notifications remain readable via `GET /api/v1/notifications`.
- **Android 13+ permission denied:** Open Profile -> `تنظیمات اعلان‌ها` -> tap `فعال‌سازی` on the permission banner.
