# Ganjineh — Phase 7 AI Integration Guide

## 1. Architecture
`USER QUERY → AI INTERPRETATION → ZOD VALIDATION → DETERMINISTIC FILTER ENGINE → VERIFIED PROPERTY RESULTS`

- **AI (`CloudflareWorkersAiProvider` + `AiInterpreterService`):** Interprets Persian natural-language queries (formal, conversational, colloquial) into strict structured JSON filters.
- **Backend Validation (`src/ai/schemas.ts`):** Strict Zod schemas (`schemaVersion: 1`, `.strict()`, range checks, Rasht neighborhood validation against D1 `neighborhoods`).
- **Database & Filter Engine:** `PropertyFilterEngine` (Android) and `PropertyRepository` (D1) remain the sole source of truth for property records.

## 2. Cloudflare AI Model Selection
- **Primary Model:** `@cf/meta/llama-3.1-8b-instruct-fp8` — supports Workers AI JSON Mode (`response_format: { type: "json_schema" }`), low latency, and low Neuron consumption.
- **Fallback Model:** `@cf/meta/llama-3.3-70b-instruct-fp8-fast` (configurable via `AI_FALLBACK_MODEL`).
- **Provider Abstraction:** `AiInferenceProvider` in `src/ai/types.ts` allows swapping providers without modifying routes or Android.

## 3. Cloudflare Configuration & Environment Variables
In `backend/wrangler.toml`:
- Binding: `[ai] binding = "AI"`
- Vars: `AI_MODEL`, `AI_FALLBACK_MODEL`, `AI_TIMEOUT_MS` (`8000` ms)
- No AI API keys or tokens are stored in Android.

## 4. Backend API Contracts
- `POST /api/v1/ai/interpret` — `{ query, currentFilters?, history? }` → `AiInterpretationResult`
- `POST /api/v1/ai/refine` — `{ query, currentFilters, history? }` → `AiInterpretationResult` (preserves existing filters unless changed or listed in `removedFilters`)
- `POST /api/v1/ai/explain` — `{ propertyIds, query? }` → `{ summary, highlights, verifiedProperties, aiGenerated: true }`

## 5. Android Integration
- `GanjinehAiDtos.kt`, `GanjinehApiService.kt`, `RemoteAiDataSource.kt`
- `AiModels.kt`: `AiStatus`, `AiChatMessage`, `AiInterpretationPreview`, chip removal helpers
- `SearchViewModel.kt` + `AiAssistantSheet.kt` + `SearchRoute.kt`: conversational assistant sheet with interpreted filter preview (`جستجوی شما`), individual chip removal, apply/cancel, and automatic fallback to deterministic search when AI is unavailable.

## 6. Testing & Deployment Commands (Windows PowerShell)
```powershell
# Backend typecheck & deterministic tests (mocked AI provider)
Push-Location d:\Antigravity\Ganjineh\backend
npx tsc --noEmit
npm test
Pop-Location

# Android build & unit tests
.\gradlew.bat assembleDebug testDebugUnitTest --no-daemon --no-watch-fs --console=plain
```

## 7. Cost Considerations
- Cloudflare Workers AI provides **10,000 Neurons/day free** (resets 00:00 UTC) across Workers Free and Paid plans; overages on Workers Paid are billed at **$0.011 per 1,000 Neurons**.
- Token usage is bounded via short system prompts, 450 `max_tokens`, 500-char query limit, 16 KB body limit, 6-turn history cap, max 1 retry on malformed JSON, and IP rate limiting.

## 8. Known Limitations & Rollback
- Workers AI requires a Cloudflare account/remote binding (`wrangler dev --remote` or deployed Worker); local offline mode returns `503 AI_UNAVAILABLE` and Android falls back to deterministic search.
- **Rollback:** Remove/disable `/api/v1/ai/*` in `src/index.ts` or hide the AI button in `SearchRoute.kt`; deterministic search and MapLibre remain unaffected.
