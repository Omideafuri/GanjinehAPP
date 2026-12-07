# Ganjineh — Phase 10, Step 5A: Android Session Security Audit (`PHASE_10_SESSION_SECURITY_AUDIT.md`)

**Audit Date:** `2026-12-07`
**Git Baseline:** `7035f1122f97dd8f1dca817cdba6a6e7f669a35c` (`main`)
**Mode:** Read-only inspection (no source, Gradle, or credential changes made).

---

## 1. Current Storage Audit (Part A)

| Question | Observed Finding | Source Reference |
|---|---|---|
| Where are access tokens stored? | Jetpack Preferences DataStore (`ganjineh_auth_session.preferences_pb`), key `access_token` | `SessionDataStore.kt:19-45` |
| Where are refresh tokens stored? | Same Preferences DataStore, key `refresh_token` | `SessionDataStore.kt:40, 73` |
| Are tokens stored in plaintext? | **Yes.** `preferencesDataStore` writes unencrypted protobuf preferences. | `SessionDataStore.kt:19-21, 71-78` |
| Are tokens logged or exposed? | **No.** `HttpLoggingInterceptor` is `BuildConfig.DEBUG`-only at `Level.BASIC` (no headers/bodies). No code logs tokens. | `NetworkModule.kt:37-42` |
| How do sessions survive restarts? | `SessionDataStore.sessionFlow` restores `AuthSessionState` from DataStore; `ProfileViewModel` triggers `syncAccountData()`. | `SessionDataStore.kt:47-61`, `ProfileViewModel.kt:78-83` |
| What happens on invalid/expired credentials? | Endpoints return HTTP `401`; Retrofit throws `HttpException` or returns error. No automatic refresh or session cleanup occurs. | `UserAccountRepository.kt:375-391` |
| Are concurrent refresh races possible? | **Yes.** No `Authenticator` or lock exists; simultaneous `401` refreshes would trigger backend refresh-token reuse detection and revoke all sessions. | `authService.ts:239-246`, `NetworkModule.kt` |

---

## 2. Backend Refresh Contract Audit (Part D Reference)

From `backend/src/routes/auth.ts` and `backend/src/auth/authService.ts`:
- **Endpoint:** `POST /api/v1/auth/refresh`
- **Request Body:** `{ "refreshToken": "<string 16..256>" }` (`RefreshRequestDto`)
- **Success Response (`200`):** `ApiResponse<AuthSessionDto>` -> `{ "ok": true, "data": { "accessToken", "refreshToken", "expiresAt", "user": { ... } } }`
- **Rotation & Reuse Semantics:**
  - `refreshSession` marks the presented session's `revoked_at = nowIso` and creates a brand-new `(accessToken, refreshToken)` pair.
  - Presenting an already-revoked `refreshToken` triggers **reuse detection**, revoking **all** active sessions for `user_id` and returning `401` (`INVALID_SESSION`).
- **Implication:** Android **must** serialize refresh calls and check whether another in-flight call already rotated `accessToken` before calling `/api/v1/auth/refresh`.

---

## 3. Android SDK, Dependencies & Startup Audit

- `minSdk = 24`, `targetSdk = 34`, `compileSdk = 34` (`app/build.gradle.kts`).
- `GanjinehApplication` uses `@HiltAndroidApp` (`GanjinehApplication.kt`); `NetworkModule` provides `OkHttpClient`, `Retrofit`, and `GanjinehApiService` (`NetworkModule.kt`).
- `DataModule` binds `UserAccountRepository` to `RemoteUserAccountRepository`, which injects `SessionDataStore` (`DataModule.kt`, `UserAccountRepository.kt`).
- `androidx.security:security-crypto` is deprecated by Google and is **not** needed: Android API 24+ natively includes `AndroidKeyStore` + `KeyGenParameterSpec` + `AES/GCM/NoPadding` in `javax.crypto`, which integrates directly with `SessionDataStore` with zero extra Gradle dependencies.

---

## 4. Key Risks Identified

1. **Plaintext Token Persistence (Medium):** `access_token` and `refresh_token` sit unencrypted in `ganjineh_auth_session.preferences_pb`.
2. **Missing Automatic Refresh & Session Recovery (High):** Expired access tokens leave the user stuck in a broken authenticated state instead of silently rotating via `/api/v1/auth/refresh` or falling back to Guest Mode on `401`.
3. **Refresh Race Hazard (High):** Unsynchronized refresh calls would trip backend refresh-token reuse detection and terminate all user sessions.
