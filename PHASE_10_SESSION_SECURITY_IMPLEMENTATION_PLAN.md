# Ganjineh — Phase 10, Step 5A (Revised): Android Session Security Implementation Plan (`PHASE_10_SESSION_SECURITY_IMPLEMENTATION_PLAN.md`)

**Revision Date:** `2026-12-07`
**Status:** Revised per Phase 10 Step 5A review corrections. Ready for implementation approval.

---

## 1. Dependencies
- **No new external Gradle dependencies required.**
  - Uses native Android SDK (`minSdk = 24`) `java.security.KeyStore` (`AndroidKeyStore`), `android.security.keystore.KeyGenParameterSpec`, and `javax.crypto.Cipher` (`AES/GCM/NoPadding`).
  - Avoids deprecated `androidx.security:security-crypto`.

---

## 2. Exact Files to Create / Modify

1. **Create `app/src/main/java/ir/ganjineh/app/core/datastore/SessionCrypto.kt`**
   - Interface `SessionCipher` (`encrypt(plaintext: String): String`, `decrypt(payload: String): String`) to allow deterministic JVM unit tests while keeping real `AndroidKeystoreSessionCipher` in production and `androidTest`.
   - **`AndroidKeystoreSessionCipher @Inject constructor()`:**
     - Keystore alias: `"ganjineh_session_aes_key_v1"` in `"AndroidKeyStore"`.
     - **Key Separation Safeguard:**
       - `encrypt(...)`: retrieves key or generates `AES-256-GCM` key via `KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)` (`BLOCK_MODE_GCM`, `ENCRYPTION_PADDING_NONE`, `keySize = 256`, hardware-backed when supported, software Keystore fallback when unsupported).
       - `decrypt(...)`: **only retrieves** an existing key (`keyStore.getKey(alias, null) as? SecretKey`). It **never** silently regenerates a missing/lost Keystore key while encrypted credentials still exist; if the key is missing or `KeyPermanentlyInvalidatedException` occurs, it throws `GeneralSecurityException`.
     - **Payload Structure & Validation:**
       - Format: `"v1:<iv_base64>:<ciphertext_base64>"` (NO_WRAP Base64).
       - Fresh 12-byte random IV per encryption (`Cipher.iv`), 128-bit GCM auth tag (`GCMParameterSpec(128, iv)`), AAD `"ganjineh_session_v1"`.
       - Before decrypting, validates: exact 3 parts, version `"v1"`, valid Base64 decoding, `iv.size == 12`, and `ciphertext.size >= 16` (GCM tag minimum). Rejects invalid Base64 and GCM tag failures (`AEADBadTagException`).
       - Never falls back to plaintext and never logs keys, IVs, ciphertext, or tokens.

2. **Modify `app/src/main/java/ir/ganjineh/app/core/datastore/SessionDataStore.kt`**
   - Inject `SessionCipher`.
   - Store encrypted JSON `{ "accessToken": "...", "refreshToken": "..." }` under `Keys.ENCRYPTED_TOKENS` (`"encrypted_tokens_v1"`).
   - **Concurrency-Safe Migration (`migrationMutex` — No Side Effects in Flow):**
     - Dedicated `private val migrationMutex = Mutex()`.
     - **`sessionFlow` is strictly read-only** (no `edit {}` calls inside `.map {}`). When reading, if `ENCRYPTED_TOKENS` exists, it decrypts; on `GeneralSecurityException` / `IllegalArgumentException` / JSON corruption, it emits `AuthSessionState(isAuthenticated = false)` (and `ensureMigrated()` / repository cleanup clears the corrupted blob).
     - **`suspend fun ensureMigrated()`** (called at repository startup, `getCurrentSession()`, `saveSession()`, and `updateProfileFields()`) runs under `migrationMutex.withLock`:
       1. Re-reads `context.sessionStore.data.first()` inside the lock.
       2. **Case A — `ENCRYPTED_TOKENS` exists:** Decrypts and validates `(accessToken, refreshToken)`.
          - If valid AND legacy `ACCESS_TOKEN`/`REFRESH_TOKEN` keys still remain, removes **only** those legacy keys in `edit {}` while preserving `USER_ID`, `IDENTIFIER`, `DISPLAY_NAME`, `CONTACT_PHONE`, and all unrelated DataStore preferences.
          - If decryption/validation fails (corrupted ciphertext, invalid Base64/version, GCM tag failure, or lost Keystore key), clears `ENCRYPTED_TOKENS` and legacy token keys in `edit {}` (forcing clean re-authentication in Guest Mode).
       3. **Case B — `ENCRYPTED_TOKENS` absent, legacy `ACCESS_TOKEN` / `REFRESH_TOKEN` present:**
          - Encrypts `(accessToken, refreshToken)` via `sessionCipher.encrypt(...)` **before** modifying DataStore.
          - If encryption fails, aborts without editing DataStore (preserving existing credentials for safe retry or caller handling).
          - If encryption succeeds, atomically writes `ENCRYPTED_TOKENS` and removes `ACCESS_TOKEN` + `REFRESH_TOKEN` in a single `edit {}` transaction.
   - `clearSession()` clears `ENCRYPTED_TOKENS` and legacy token/profile keys, resetting to Guest Mode.

3. **Create `app/src/main/java/ir/ganjineh/app/core/network/TokenRefreshAuthenticator.kt`**
   - Implements `okhttp3.Authenticator` (using `synchronized(refreshLock)`).
   - Injects `SessionDataStore`, `@Named("refresh") GanjinehApiService`, and `Json`.
   - **Loop & Header Protection (No Custom Wire Headers):**
     - Excludes `/api/v1/auth/login`, `/api/v1/auth/register`, `/api/v1/auth/refresh`, and `/api/v1/auth/logout`.
     - Skips requests without an `Authorization: Bearer ` header (`return null`).
     - Uses both OkHttp response-chain counting (`responseCount(response) >= 2`) **and** an internal in-memory OkHttp `Request.tag(AuthRetryMarker::class.java)` (never sent as an HTTP header to the backend) to guarantee at most **1** retry per original request.
     - Preserves original HTTP method, body, and all other headers when rebuilding the retried request.
   - **Serialized Refresh & Token Reuse Prevention:**
     - Inside `synchronized(refreshLock)` via `runBlocking`:
       1. Calls `sessionDataStore.ensureMigrated()` and reads current `AuthSessionState`.
       2. If `current.accessToken != null && current.accessToken != failedBearerToken`, another concurrent request already rotated the session — returns rebuilt request with `Bearer ${current.accessToken}` and `AuthRetryMarker` tag without calling `/auth/refresh`.
       3. If `current.refreshToken.isNullOrBlank()`, clears session and returns `null`.
       4. Calls `refreshApi.refreshSession(RefreshRequestDto(current.refreshToken))` on the non-authenticated refresh client.
   - **Strict Refresh Failure Classification:**
     - **Success (`200` + `ok == true` + `data != null`):** Persists rotated `(accessToken, refreshToken, ...)` via `sessionDataStore.saveSession(...)` **before** returning the retried request.
     - **Definitive Session Invalidity (`HttpException` `401`, or `ApiResponse` with `ok == false` and HTTP `401` / `INVALID_SESSION` / `UNAUTHORIZED` / confirmed reuse detection):** Clears credentials (`sessionDataStore.clearSession()`) and returns `null` (transitions to Guest Mode).
     - **Transient / Non-Definitive Failures (SocketTimeoutException, ConnectException, `IOException`, HTTP `5xx`, temporary unavailability, or unexpected parsing/serialization error):** **Preserves stored credentials** and returns `null` so a temporary outage never logs out a valid session.

4. **Modify `app/src/main/java/ir/ganjineh/app/core/di/NetworkModule.kt` & `DataModule.kt`**
   - **Acyclic Hilt Dependency Graph:**
     1. `@Named("refresh") OkHttpClient` (timeouts + debug basic logging, **no `Authenticator`**)
     2. `@Named("refresh") Retrofit` -> `@Named("refresh") GanjinehApiService`
     3. `SessionCipher` (`AndroidKeystoreSessionCipher`) -> `SessionDataStore`
     4. `TokenRefreshAuthenticator` (depends on `SessionDataStore` + `@Named("refresh") GanjinehApiService`)
     5. Main `OkHttpClient` (attaches `TokenRefreshAuthenticator`) -> Main `Retrofit` -> Main `GanjinehApiService` -> `RemoteUserAccountRepository`
   - Zero circular dependencies; `@Named("refresh") GanjinehApiService` cannot recursively invoke `TokenRefreshAuthenticator`.

5. **Modify `app/src/main/java/ir/ganjineh/app/core/data/repository/UserAccountRepository.kt`**
   - Call `sessionDataStore.ensureMigrated()` during `syncAccountData()` / `requireBearer()` startup flows.

---

## 3. Verification & Test Plan

### A. JVM Unit Tests (Explicitly Labeled as Fake-Cipher / Mock-Transport Tests)
1. `app/src/test/java/ir/ganjineh/app/core/datastore/SessionSecurityTest.kt`:
   - AES-GCM fake/JVM cipher roundtrip, random IV uniqueness, version/IV/Base64/tag validation.
   - `saveSession`, `updateProfileFields`, and restart reload persistence.
   - `logout` (`clearSession()`) removes encrypted & legacy keys.
   - Legacy plaintext migration (atomic write + legacy key removal, preserving profile fields).
   - Concurrent migration collectors under `migrationMutex` + leftover legacy key cleanup when `ENCRYPTED_TOKENS` already exists.
   - Interrupted/failed encryption preserves plaintext without corrupting DataStore.
   - Corrupted ciphertext & missing-key failure fail closed to Guest Mode without regenerating key.
2. `app/src/test/java/ir/ganjineh/app/core/network/TokenRefreshAuthenticatorTest.kt`:
   - `401` triggers `POST /api/v1/auth/refresh`, persists rotated tokens before retry, and retries once preserving original method/body/headers without `X-Ganjineh-Auth-Retry` wire header.
   - Concurrent `401` calls serialize and trigger **only one** refresh call; second request reuses rotated access token.
   - Definitive `401` refresh failure clears credentials; `IOException`/timeout/HTTP `500`/malformed response **preserves** stored credentials.
   - Auth endpoints (`/login`, `/register`, `/refresh`, `/logout`) and second `401` retry are never retried.

### B. Real Android Keystore Instrumentation Tests (`androidTest` on Physical Device `3366d990`)
`app/src/androidTest/java/ir/ganjineh/app/core/datastore/AndroidKeystoreSessionCipherInstrumentedTest.kt`:
1. Real `AndroidKeyStore` AES-256-GCM encryption & decryption roundtrip.
2. Random 12-byte IV generation across repeated encryptions.
3. Key persistence across cipher instances and simulated process/DataStore reload.
4. Corrupted ciphertext / GCM auth-tag failure (`AEADBadTagException`) & invalid Base64 handling.
5. Deleted/missing Keystore key while encrypted credentials exist (verifies no silent key regeneration and clean fail-closed recovery).

---

## 4. Security Safeguards Checklist
- [x] Definitive `401` / reuse detection clears session; timeout/connection/`5xx`/parse failures preserve credentials.
- [x] No `X-Ganjineh-Auth-Retry` wire header; uses OkHttp response-chain count + internal request tag; preserves method/body/headers.
- [x] Dedicated `migrationMutex`, no writes inside Flow operators, rechecks state inside lock, cleans up leftover legacy keys after validating `ENCRYPTED_TOKENS`.
- [x] Real Android Keystore `androidTest` suite planned for physical device verification, kept separate from JVM fake-cipher unit tests.
- [x] Acyclic Hilt graph with separate `@Named("refresh")` client without `Authenticator`.
- [x] Version/IV/Base64/GCM-tag validation, no silent key regeneration on decrypt, no plaintext fallback, profile/unrelated preferences preserved, logout clears encrypted session.
