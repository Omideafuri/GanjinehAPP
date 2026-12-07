# Ganjineh — Phase 10, Step 5A Implementation Report (`PHASE_10_STEP_5A_IMPLEMENTATION_REPORT.md`)

**Date:** `2026-12-07`
**Scope:** Android Session Security Implementation (Android Keystore AES-256-GCM token encryption, concurrency-safe DataStore migration, and synchronous race-free `401` token refresh).
**Status:** Complete & Verified (no commits/pushes made; no Cloudflare resources created or deployed).

---

## 1. Files Created & Modified

### Created
- [SessionCrypto.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/datastore/SessionCrypto.kt) — `SessionCipher` interface and `AndroidKeystoreSessionCipher` (`AndroidKeyStore`, `AES/GCM/NoPadding`, 256-bit key, random 12-byte IV, 128-bit GCM auth tag, AAD `"ganjineh_session_v1"`, strict `"v1:<iv>:<ct>"` validation, never regenerates a missing Keystore key on `decrypt()`).
- [TokenRefreshAuthenticator.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/network/TokenRefreshAuthenticator.kt) — Synchronous OkHttp `Authenticator` using `refreshApi.refreshSessionCall(...).execute()` on a dedicated non-authenticated client (avoiding coroutine dispatcher deadlocks), `synchronized(refreshLock)` serialization, rotated-token reuse for concurrent `401`s, single-retry guard via `responseCount` + internal `AuthRetryMarker` tag (no wire header), complete `AuthSessionDto` validation, and strict failure classification (clears session only on definitive `401`/`INVALID_SESSION`/`UNAUTHORIZED`; preserves credentials on `IOException`/timeout/`5xx`/malformed JSON).
- [SessionSecurityTest.kt](file:///d:/Antigravity/Ganjineh/app/src/test/java/ir/ganjineh/app/core/datastore/SessionSecurityTest.kt) — 7 JVM unit tests (explicitly using `JvmAesGcmSessionCipher`).
- [TokenRefreshAuthenticatorTest.kt](file:///d:/Antigravity/Ganjineh/app/src/test/java/ir/ganjineh/app/core/network/TokenRefreshAuthenticatorTest.kt) — 4 JVM unit tests (using local `ServerSocket` + real `OkHttpClient`/`Retrofit`).
- [AndroidKeystoreSessionCipherInstrumentedTest.kt](file:///d:/Antigravity/Ganjineh/app/src/androidTest/java/ir/ganjineh/app/core/datastore/AndroidKeystoreSessionCipherInstrumentedTest.kt) — 2 real physical-device instrumentation tests exercising `AndroidKeyStore`.

### Modified
- [SessionDataStore.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/datastore/SessionDataStore.kt) — Encrypted token-pair storage (`encrypted_tokens_v1`), read-only `sessionFlow`, `migrationMutex`-guarded `ensureMigrated()`, atomic plaintext migration, incomplete legacy pair rejection, leftover legacy key cleanup, fail-closed recovery on corrupted ciphertext/missing Keystore key, and profile/unrelated preference preservation.
- [GanjinehApiService.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/network/GanjinehApiService.kt) — Added synchronous `refreshSessionCall(@Body request: RefreshRequestDto): Call<ApiResponse<AuthSessionDto>>`.
- [NetworkModule.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/di/NetworkModule.kt) — Added `@Named("refresh")` `OkHttpClient`/`Retrofit`/`GanjinehApiService` (without `Authenticator`) and attached `TokenRefreshAuthenticator` to the main `OkHttpClient` (acyclic Hilt graph).
- [DataModule.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/di/DataModule.kt) — Bound `SessionCipher` to `AndroidKeystoreSessionCipher`.
- [UserAccountRepository.kt](file:///d:/Antigravity/Ganjineh/app/src/main/java/ir/ganjineh/app/core/data/repository/UserAccountRepository.kt) — Ensured `ensureMigrated()` runs before `syncAccountData()` and `requireBearer()`.

---

## 2. Exact Build & Verification Results

Command executed:
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SERIAL = "3366d990"
$env:GRADLE_OPTS = "-Djava.net.preferIPv4Stack=true"
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug connectedDebugAndroidTest --no-daemon --no-watch-fs --console=plain
```

| Check | Passed | Failed | Skipped | Environment & Notes |
|---|---:|---:|---:|---|
| Android JVM Unit Tests (`testDebugUnitTest`) | **42** | **0** | **0** | Local JVM (10 suites: 31 existing + 7 `SessionSecurityTest` + 4 `TokenRefreshAuthenticatorTest`; fake JVM cipher) |
| Physical Device Instrumentation (`connectedDebugAndroidTest`) | **2** | **0** | **0** | Physical phone `M2012K11AG` (`3366d990`, Android `17` / SDK `37`) — real `AndroidKeyStore` AES-256-GCM, random IVs, key persistence, tamper/missing-key fail-closed recovery |
| Android Lint (`lintDebug`) | **1** | **0** | **0** | Local AGP 8.7.3 Lint (0 errors) |
| Android Debug Build (`assembleDebug`) | **1** | **0** | **0** | `BUILD SUCCESSFUL` |

---

## 3. Unresolved Issues / Limitations
- **Live End-to-End `/api/v1/auth/refresh` Against Cloudflare Worker:** Verified locally against a real `ServerSocket` HTTP/1.1 server (`TokenRefreshAuthenticatorTest`); live physical-device refresh against the deployed Cloudflare Worker awaits Step 5B/6 staging Worker deployment.
- **No New External Dependencies:** Implemented entirely with Android SDK `AndroidKeyStore` (`minSdk = 24`) and `java.net.ServerSocket` in unit tests.
