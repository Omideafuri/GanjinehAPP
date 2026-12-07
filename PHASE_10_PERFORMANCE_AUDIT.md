# Ganjineh — Phase 10, Step 6A.2: Initial Performance Audit & Baseline Measurements (`PHASE_10_PERFORMANCE_AUDIT.md`)

**Date:** `2026-12-07`  
**Reference Device:** Xiaomi POCO F3 (`M2012K11AG`), ADB Serial `3366d990`, Android `17` / SDK `37`, `1080x2400`  
**Build Measured:** `app-debug.apk` (debuggable, non-R8; noted honestly as debug baseline)  
**Mode:** Strictly read-only audit & baseline measurement (no source files modified).

---

## 1. Device Specifications & Active Refresh Rate
- **Active Display Mode (`dumpsys display`):** `1080x2400`, `modeId 1`, `renderFrameRate = 60.000004 Hz`, `presDeadline = 16,666,666 ns` (`16.67 ms` frame budget).
- **Supported Refresh Rates:** `[60.000004 Hz, 120.00001 Hz]` (`modeId 2` = `120.00001 Hz`, `presDeadline = 13.33 ms`).
- **CPU:** `6` active cores online, idle load `0.00 0.00 0.00`.
- **Baseline Memory (`dumpsys meminfo ir.ganjineh.app`):**
  - `TOTAL PSS`: `165,687 KB` (~161.8 MB)
  - `TOTAL RSS`: `270,408 KB`
  - `Native Heap`: `11,996 KB` | `Dalvik Heap`: `13,264 KB` | `Graphics`: `43,620 KB`

---

## 2. Baseline Measurements on POCO F3 (`3366d990`)

### A. Cold Startup (`am start -W`, 3 runs on `app-debug.apk`)
- Run 1: `1370 ms`
- Run 2: `1339 ms`
- Run 3: `1312 ms`
- **Average:** **`1340.3 ms`**

### B. Baseline Frame Timing (`dumpsys gfxinfo ir.ganjineh.app`, 60 Hz / 16.67 ms deadline)

| Journey | Total Frames | Janky Frames | Janky % | P50 | P90 | P95 | P99 | Slow UI Thread |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| **1. Home Scroll** | 216 | 41 | 18.98% | 12 ms | 36 ms | 44 ms | 57 ms | 38 |
| **2. Search + Filter + Scroll** | 122 | 7 | 5.74% | 8 ms | 10 ms | 32 ms | 150 ms | 7 |
| **3. Map + Pan + Tab Switch** | 28 | 16 | 57.14% | 57 ms | 150 ms | 150 ms | 150 ms | 15 |

*(Note: MapLibre renders inside its own GL surface; `gfxinfo` measures Android UI/Compose frames, where Map tab creation/re-entry and overlay updates caused the `150 ms` UI-thread spikes.)*

---

## 3. Identified Bottlenecks (Code & Runtime Audit)

1. **`SubcomposeAsyncImage` on Every Property Card (`GanjineNetworkImage.kt`):**
   - `SubcomposeAsyncImage` introduces a `SubcomposeLayout` pass inside every `PropertyFeaturedCard`, `PropertyCompactCard`, and avatar, directly inflating `Slow UI thread` frames during `Home` and `Search` scrolling (`18.98%` jank on Home).
   - Blank `imageUrl` strings still invoke Coil's subcompose pipeline instead of short-circuiting to the lightweight placeholder icon.
2. **Main-Thread Filtering, Mapping & GeoJSON Serialization (`HomeViewModel`, `SearchViewModel`, `MapViewModel`, `SavedViewModel`):**
   - None of the 4 ViewModels apply `.flowOn(Dispatchers.Default)` on `combine { ... }`. `PropertyFilterEngine.filterAndSort` (Persian normalization + sorting), `toPreviewUiModel()`, and `PropertyMarkerGeoJson.buildFeatureCollectionJson(...)` run synchronously on the Main thread.
3. **Redundant Map GeoJSON & Filter Recomputation (`MapViewModel.kt`):**
   - `MapViewModel.uiState` combines `selectedPropertyIdFlow` and `overlayStateFlow` (`isMapReady`, `cameraTarget`, `locationState`, `recenterNonce`) with `observeProperties()` in a single `combine`, causing `PropertyFilterEngine.filterAndSort(...)` and `PropertyMarkerGeoJson.buildFeatureCollectionJson(...)` to re-run whenever `selectedPropertyId`, `cameraTarget`, or `isMapReady` changes!
4. **Missing `key` Lambdas on Chip `LazyRow`s:**
   - `HomeRoute.kt:163` (`DevSampleFixtures.homeCategories`), `SavedRoute.kt:118` (`collections`), and `SearchRoute.kt:200` (`PropertySortOption.entries`) omit `key = { ... }` in `items(...)`.
5. **MapView Initialization & Tab-Switch Cost (`MapViewContainer.kt`):**
   - `MapLibreInitializer.ensureInitialized(context)` is called directly in composition rather than inside `remember {}`.
   - Switching to the Map tab creates a fresh `MapView` + parses style JSON on the main thread (`150 ms` P90/P95/P99 spike in Journey 3).
6. **Coil Image Sizing & Caching (`GanjineNetworkImage.kt`):**
   - Requests do not specify `crossfade(false)` or `Precision.INEXACT` / explicit `ImageRequest` configuration, and `GanjinehApplication` does not configure a bounded Coil `ImageLoader` memory/disk cache.
7. **Debug vs. Release & Baseline Profile:**
   - Debug builds lack R8 optimization; release builds currently rely only on AGP's default ART profile without `androidx.profileinstaller` or a custom Baseline Profile.

---

## 4. Proposed Optimization Plan (Awaiting Approval Before Editing)

1. **`GanjineNetworkImage.kt` + `GanjinehApplication.kt`:**
   - Replace `SubcomposeAsyncImage` with `AsyncImage` + `painterResource`/vector fallback or `rememberAsyncImagePainter` state, short-circuit `imageUrl.isBlank()` to the placeholder `Box`/`Icon`, and configure a bounded Coil `ImageLoader` (25% memory cache, 50 MB disk cache, `crossfade(false)` on scrolling cards).
2. **Offload Heavy Work to `Dispatchers.Default`:**
   - Add `.flowOn(Dispatchers.Default)` to the filtering/mapping/GeoJSON pipelines in `HomeViewModel`, `SearchViewModel`, `MapViewModel`, and `SavedViewModel`.
3. **Decouple `MapViewModel` Pipelines:**
   - Separate `filteredPropertiesFlow` (depends only on `observeProperties()` + filter/query/neighborhood) and `geoJsonFlow` (depends on `filteredPropertiesFlow` + `selectedId`, computed on `Dispatchers.Default`, or only updated when `filtered` / `selectedId` changes) from `overlayStateFlow` so `isMapReady`, `cameraTarget`, and `recenterNonce` never trigger filtering or GeoJSON serialization.
   - Move `MapLibreInitializer.ensureInitialized(context)` inside `remember { ... }` in `MapViewContainer.kt`.
4. **Add Stable `key` Lambdas to Chip `LazyRow`s:**
   - Add `key` parameters in `HomeRoute.kt:163`, `SavedRoute.kt:118`, and `SearchRoute.kt:200`.
5. **Optional `androidx.profileinstaller` / R8 Benchmark Comparison:**
   - Re-measure both `app-debug.apk` and R8-minified `app-release` (or `profileable` build) on `3366d990` using the exact same 3 `gfxinfo` journeys + `am start -W` startup runs to document true before/after P50/P90/P95/P99 numbers.

Awaiting your explicit approval before implementing these optimizations.
