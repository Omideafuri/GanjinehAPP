# Ganjineh — Phase 9 Deployment & Rollback Guide (`PHASE_9_DEPLOYMENT_GUIDE.md`)

**Important:** Do not run production deployment or production D1 migrations without explicit owner authorization. Always validate in **staging (`development`)** first.

---

## 1. Required Software & Accounts
- **Accounts:** Cloudflare account (Workers, D1, Workers AI), Firebase project (Cloud Messaging HTTP v1), Google Play Console account.
- **Tools:**
  - Node.js 22+ & npm
  - Wrangler CLI (`npx wrangler`, included in `backend/package.json`)
  - Eclipse Temurin JDK 17 (`JAVA_HOME`)
  - Android SDK (`ANDROID_HOME`, API 34) & `apksigner` / `keytool`

---

## 2. Environment Separation
| Environment | Worker Name | D1 Database | API Base URL |
|---|---|---|---|
| **Local** | `ganjineh-api` | Local Wrangler D1 (`--local`) | `http://10.0.2.2:8787/` (Android debug) |
| **Staging (`development`)** | `ganjineh-api-dev` | `ganjineh-db-dev` | Staging Worker URL |
| **Production (`production`)** | `ganjineh-api-prod` | `ganjineh-db-prod` | `https://api.ganjineh.ir/` (Android release) |

---

## 3. Local Development Setup
```powershell
# Backend
Push-Location "d:\Antigravity\Ganjineh\backend"
npm install
npx wrangler d1 migrations apply ganjineh-db-dev --local --env development
npx wrangler dev --env development
Pop-Location
```

---

## 4. Cloudflare Staging & Production Setup

### 4.1 Create D1 Databases & Update `backend/wrangler.toml`
```powershell
npx wrangler d1 create ganjineh-db-dev
npx wrangler d1 create ganjineh-db-prod
```
Replace the placeholder `database_id = "00000000-0000-0000-0000-000000000000"` in `backend/wrangler.toml` under `[[env.development.d1_databases]]` and `[[env.production.d1_databases]]`.

### 4.2 Configure Worker Secrets (Never Commit)
```powershell
# Staging
npx wrangler secret put ADMIN_API_KEY --env development
npx wrangler secret put FCM_PROJECT_ID --env development
npx wrangler secret put FCM_ACCESS_TOKEN --env development

# Production
npx wrangler secret put ADMIN_API_KEY --env production
npx wrangler secret put FCM_PROJECT_ID --env production
npx wrangler secret put FCM_ACCESS_TOKEN --env production
```
> **Note on `FCM_ACCESS_TOKEN`:** Google OAuth2 access tokens expire after 60 minutes. For sustained production push delivery, automate token refresh via a scheduled OAuth2 service-account token issuer or upgrade `FcmPushClient` to mint JWTs from a `FCM_SERVICE_ACCOUNT_JSON` secret.

### 4.3 Workers AI Binding
Both `[env.development.ai]` and `[env.production.ai]` bind `AI` with:
- `AI_MODEL = "@cf/meta/llama-3.1-8b-instruct-fp8"`
- `AI_FALLBACK_MODEL = "@cf/meta/llama-3.3-70b-instruct-fp8-fast"`
- `AI_TIMEOUT_MS = "8000"`

---

## 5. D1 Migration & Backup / Restore Procedure

### 5.1 Migration Sequence
1. `0001_initial_schema.sql`
2. `0002_seed_rasht_neighborhoods.sql`
3. `0003_ingestion_pipeline.sql`
4. `0004_user_features_notifications.sql`

### 5.2 Export Backup Before Migrating
```powershell
npx wrangler d1 export ganjineh-db-prod --remote --env production --output "backup-$(Get-Date -Format 'yyyyMMdd-HHmmss').sql"
```

### 5.3 Apply Migrations
```powershell
# Staging
npx wrangler d1 migrations apply ganjineh-db-dev --remote --env development

# Production (after staging verification & backup)
npx wrangler d1 migrations apply ganjineh-db-prod --remote --env production
```

### 5.4 Restore & Recovery Limitations
```powershell
npx wrangler d1 execute ganjineh-db-prod --remote --env production --file ".\backup-YYYYMMDD-HHmmss.sql"
```
- **Limitation:** D1 SQL exports reflect a point-in-time snapshot; writes between export and restore are lost. Always pause scheduled ingestion before major schema changes. Use `wrangler d1 time-travel` (if enabled on your Cloudflare plan) for point-in-time recovery.

---

## 6. Worker Deployment & Post-Deploy Verification
```powershell
Push-Location "d:\Antigravity\Ganjineh\backend"
npx tsc --noEmit
npm test
npx wrangler deploy --dry-run --env production
# Deploy staging first:
npx wrangler deploy --env development
# Deploy production (when authorized):
npx wrangler deploy --env production
Pop-Location
```
Verify:
- `GET https://api.ganjineh.ir/api/v1/health` returns `{"ok":true,"data":{"status":"ok","database":true,...}}`.
- `POST /api/v1/ai/interpret` with `{"query":"آپارتمان دو خوابه در گلسار"}` returns `200` with `aiGenerated: true`.

---

## 7. Android Release Signing & Build

### 7.1 Generate Release Keystore (Owner Action — Store Outside Repo)
```powershell
keytool -genkeypair -v -keystore "C:\secure\ganjineh-release.jks" -alias ganjineh -keyalg RSA -keysize 2048 -validity 10000
```

### 7.2 Build Signed Release APK & AAB
```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:GRADLE_OPTS = "-Djava.net.preferIPv4Stack=true"
$env:GANJINEH_KEYSTORE_PATH = "C:\secure\ganjineh-release.jks"
$env:GANJINEH_KEYSTORE_PASSWORD = "<prompted-password>"
$env:GANJINEH_KEY_ALIAS = "ganjineh"
$env:GANJINEH_KEY_PASSWORD = "<prompted-password>"

.\gradlew.bat clean testDebugUnitTest lintDebug assembleRelease bundleRelease --no-daemon --no-watch-fs --console=plain
```

### 7.3 Verify AAB / APK Signature
```powershell
& "$env:ANDROID_HOME\build-tools\34.0.0\apksigner.bat" verify --verbose ".\app\build\outputs\apk\release\app-release.apk"
```

---

## 8. Versioning Procedure
1. Increment `versionCode` (integer) and `versionName` (`MAJOR.MINOR.PATCH`) in `app/build.gradle.kts`.
2. Tag the release in Git after initializing the repository.

---

## 9. Rollback Procedure
- **Backend Worker:**
  ```powershell
  npx wrangler rollback --env production
  ```
- **D1 Database:** Restore from pre-migration `wrangler d1 export` backup or Cloudflare D1 Time Travel.
- **Android Play Store:** Halt staged rollout in Google Play Console and re-promote the previous `versionCode` release on the internal/production track.
