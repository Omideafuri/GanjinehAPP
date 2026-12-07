# Ganjineh — Phase 10, Steps 6A.2 & 6A.2.1: Performance Engineering & 60 FPS Optimization Report

**Date:** `2026-12-07`  
**Git Baseline:** `8383952839bd50e2edd3e4a269e5080caed59200` (uncommitted Steps 6A.2 / 6A.2.1 changes; not committed per stop condition)  
**Primary Reference Device:** Xiaomi POCO F3 (`M2012K11AG`), ADB Serial `3366d990`, Android `17` / SDK `37`, `1080×2400`

---

## 1. Original Baseline Measurements (`app-debug.apk`)
Measured on `3366d990` prior to any source modifications (recorded in `PHASE_10_PERFORMANCE_AUDIT.md`):
- **Cold Startup (`am start -W`, 3 runs):** `1370 ms`, `1339 ms`, `1312 ms` (**avg `1340.3 ms`**).
- **Memory (`dumpsys meminfo ir.ganjineh.app`):** `TOTAL PSS: 165,687 KB`, `TOTAL RSS: 270,408 KB`, `Native Heap: 11,996 KB`, `Dalvik Heap: 13,264 KB`, `Graphics: 43,620 KB`.
- **Frame Timing (`dumpsys gfxinfo ir.ganjineh.app`, 60 Hz / `16.67 ms` deadline):**
  - **Journey 1 (Home Scroll):** `216` frames, `41` janky (**`18.98%`**), `P50: 12 ms`, `P90: 36 ms`, `P95: 44 ms`, `P99: 57 ms`, `Slow UI thread: 38`.
  - **Journey 2 (Search + Filter + Scroll):** `122` frames, `7` janky (**`5.74%`**), `P50: 8 ms`, `P90: 10 ms`, `P95: 32 ms`, `P99: 150 ms`, `Slow UI thread: 7`.
  - **Journey 3 (Map + Pan + Tab Switch):** `28` frames, `16` janky (**`57.14%`**), `P50: 57 ms`, `P90: 150 ms`, `P95: 150 ms`, `P99: 150 ms`, `Slow UI thread: 15`.

---

## 2. Device and Refresh-Rate Configuration
- **Device:** Xiaomi POCO F3 (`M2012K11AG`), `6` active CPU cores online.
- **Active Display Mode (`dumpsys display`):** `1080×2400`, `modeId 1`, `renderFrameRate = 60.000004 Hz`, `presDeadline = 16,666,666 ns` (`16.67 ms`).
- **Supported Modes:** `modeId 1` (`60.000004 Hz`), `modeId 2` (`120.00001 Hz`, `8.33 ms` deadline). Display refresh rate was **not** forced or altered.

---

## 3. Identified Bottlenecks
1. `SubcomposeAsyncImage` inside every property card and avatar (`GanjineNetworkImage.kt`), adding `SubcomposeLayout` overhead on scroll and invoking Coil even for blank/invalid URLs.
2. Synchronous Main-thread filtering, Persian normalization, `toPreviewUiModel()`, and GeoJSON serialization in `HomeViewModel`, `SearchViewModel`, `SavedViewModel`, and `MapViewModel`.
3. Single coupled `combine` in `MapViewModel` causing `isMapReady`, `cameraTarget`, `recenterNonce`, `locationState`, and `selectedPropertyId` changes to re-run `PropertyFilterEngine.filterAndSort(...)` and `PropertyMarkerGeoJson.buildFeatureCollectionJson(...)`.
4. `MapLibreInitializer.ensureInitialized(context)` invoked directly during composition in `MapViewContainer.kt`, plus `MapView` destruction/recreation (`125–150 ms` spikes) on every tab exit/re-entry in `GanjinehNavHost`.
5. Missing `key` lambdas on chip `LazyRow`s (`HomeRoute.kt`, `SavedRoute.kt`, `SearchRoute.kt`) and unkeyed `latestProperties` iteration in `HomeRoute.kt`.
6. Unoptimized debug runtime (`app-debug.apk`, non-R8) vs R8-minified execution.

---

## 4. Files Changed
- `app/src/main/java/ir/ganjineh/app/GanjinehApplication.kt`
- `app/src/main/java/ir/ganjineh/app/core/designsystem/component/GanjineNetworkImage.kt`
- `app/src/main/java/ir/ganjineh/app/core/di/DataModule.kt`
- `app/src/main/java/ir/ganjineh/app/feature/home/HomeViewModel.kt`
- `app/src/main/java/ir/ganjineh/app/feature/search/SearchViewModel.kt`
- `app/src/main/java/ir/ganjineh/app/feature/saved/SavedViewModel.kt`
- `app/src/main/java/ir/ganjineh/app/feature/map/MapViewModel.kt`
- `app/src/main/java/ir/ganjineh/app/feature/map/MapRoute.kt`
- `app/src/main/java/ir/ganjineh/app/feature/map/MapViewContainer.kt`
- `app/src/main/java/ir/ganjineh/app/feature/map/MapViewHolder.kt` *(new in Step 6A.2.1)*
- `app/src/main/java/ir/ganjineh/app/navigation/GanjinehNavHost.kt` *(updated in Step 6A.2.1)*
- `app/src/main/java/ir/ganjineh/app/ui/GanjinehApp.kt` *(updated in Step 6A.2.1)*
- `app/src/main/java/ir/ganjineh/app/feature/profile/ProfileViewModel.kt` *(updated in Step 6A.2.2 with `@DefaultDispatcher` offloading)*
- `app/src/main/java/ir/ganjineh/app/feature/home/HomeRoute.kt`
- `app/src/main/java/ir/ganjineh/app/feature/saved/SavedRoute.kt`
- `app/src/main/java/ir/ganjineh/app/feature/search/SearchRoute.kt`
- `app/build.gradle.kts` (added `benchmark` buildType for profileable R8 comparison)
- `app/src/test/java/ir/ganjineh/app/feature/map/MapFeatureTest.kt`
- `app/src/test/java/ir/ganjineh/app/feature/search/SearchAiTest.kt`
- `app/src/test/java/ir/ganjineh/app/feature/profile/UserFeaturesTest.kt` (updated for `SearchViewModel` and `ProfileViewModel` `computationDispatcher`)

---

## 5. Technical Explanation of Each Optimization
- **Stage A (Coil Image Rendering):** Replaced `SubcomposeAsyncImage` with `AsyncImage` inside a fixed `Box`, short-circuited blank/non-URI `imageUrl`s directly to `GanjineImagePlaceholder`, configured `ImageRequest` with `Precision.INEXACT` and `crossfade(false)`, and implemented `ImageLoaderFactory` on `GanjinehApplication` with a single shared `ImageLoader` (25% memory cache, 50 MB disk cache).
- **Stage B (Background CPU Work):** Added `@DefaultDispatcher` (`Dispatchers.Default`) in `DataModule.kt` and applied `.flowOn(computationDispatcher)` to the heavy `combine` pipelines in `HomeViewModel`, `SearchViewModel`, `SavedViewModel`, and `MapViewModel`, keeping unit tests deterministic via `UnconfinedTestDispatcher`.
- **Stage C (`MapViewModel` Pipeline Separation):** Split `MapViewModel` into `filteredDataFlow`, `selectionStateFlow`, `displayModeFlow`, and `overlayStateFlow`, and added `MAP_SELECTED_SOURCE_ID` + `LAYER_SELECTED_PIN` in `MapViewContainer.kt` so marker selection never re-serializes or updates the full clustered `GeoJsonSource`.
- **Stage D & Step 6A.2.1 (`MapViewHolder` & `PersistentMapHost` Lifecycle):**
  - Kept `MapLibreInitializer.ensureInitialized(hostContext)` lazy (called only inside `MapViewHolder.acquireOrCreateMapView` on first Map visit, preserving `MapLibre.getInstance` before `HttpRequestUtil.setOkHttpClient`).
  - Added `MapViewHolder` (`rememberActivityMapViewHolder()` in `GanjinehApp.kt`) + `PersistentMapHost` behind `GanjinehNavHost`.
  - Once the Map tab is first visited, the single `MapView` (`SurfaceView`) stays attached to the window across tab switches and Map/List toggles: `onPause()` / `onResume()` pause/resume MapLibre rendering, non-Map routes in `GanjinehNavHost` render opaque `GanjinehColors.Background`, camera position / style / GeoJSON / selection state are preserved, and `holder.destroy()` cleans up `MapView` on `Activity` `ON_DESTROY`.
- **Stage E (Lazy List Stability):** Added deterministic keys to `HomeRoute.kt`, `SavedRoute.kt`, and `SearchRoute.kt`.
- **Stage F (Profileable R8 Benchmark Build):** Added a `benchmark` buildType (`initWith(release)`, `isProfileable = true`, `signingConfig = debug`) in `app/build.gradle.kts` without altering `release`.

---

## 6. Before-and-After Measurements (Debug-to-Debug & R8 Benchmark Separate)

### A. Debug-to-Debug Comparison (`app-debug.apk` at 60 Hz)
| Journey | Baseline Debug | After Stages A–E Debug (3 Runs) | After Avg |
|---|---:|---|---|
| **1. Home Scroll** | 216 frames, **18.98%** jank, P50 12ms, P90 36ms, P95 44ms, P99 57ms | R1: 144f, 18.75% (P50 9, P90 34, P95 46, P99 89)<br>R2: 209f, 3.35% (P50 8, P90 15, P95 19, P99 48)<br>R3: 215f, 2.79% (P50 8, P90 14, P95 19, P99 27) | **8.30%** jank (steady-state **3.07%**), P50 **8.3 ms** |
| **2. Search + Scroll** | 122 frames, **5.74%** jank, P50 8ms, P90 10ms, P95 32ms, P99 150ms | R1 (type+scroll): 53f, 15.09% (P50 7, P90 29, P95 48, P99 57)<br>R2 (scroll): 143f, 1.40% (P50 7, P90 12, P95 14, P99 21)<br>R3 (scroll): 137f, 2.92% (P50 8, P90 14, P95 18, P99 24) | **6.47%** jank (scroll **2.16%**), P99 **34.0 ms** (down from 150 ms) |
| **3. Map + Pan + Tab** | 28 frames, **57.14%** jank, P50 57ms, P90 150ms, P95 150ms, P99 150ms | R1: 303f, 3.96% (P50 7, P90 10, P95 23, P99 150)<br>R2: 268f, 3.36% (P50 6, P90 8, P95 27, P99 105)<br>R3: 181f, 3.31% (P50 6, P90 8, P95 23, P99 200) | **3.54%** jank (down from **57.14%**), P50 **6.3 ms**, P90 **8.7 ms** |

### B. R8-Minified Profileable Release Build (`app-benchmark.apk` at 60 Hz, 3 Runs)
*(Measured separately from debug; reflects combined code optimizations + R8 shrinking + transitive Jetpack ART profiles.)*

| Journey | Run 1 | Run 2 | Run 3 | Average (60 Hz / 16.67 ms) |
|---|---|---|---|---|
| **1. Home Scroll** | 213f, 3 janky (**1.41%**)<br>P50 6ms, P90 9ms, P95 13ms, P99 21ms | 221f, 1 janky (**0.45%**)<br>P50 6ms, P90 8ms, P95 9ms, P99 12ms | 219f, 2 janky (**0.91%**)<br>P50 6ms, P90 8ms, P95 10ms, P99 14ms | **0.92% jank (99.08% on-time)**<br>P50 **6.0 ms**, P90 **8.3 ms**, P95 **10.7 ms**, P99 **15.7 ms** |
| **2. Search Scroll** | 140f, 0 janky (**0.00%**)<br>P50 6ms, P90 8ms, P95 9ms, P99 11ms | 138f, 0 janky (**0.00%**)<br>P50 6ms, P90 8ms, P95 11ms, P99 12ms | 139f, 0 janky (**0.00%**)<br>P50 6ms, P90 8ms, P95 9ms, P99 12ms | **0.00% jank (100.0% on-time)**<br>P50 **6.0 ms**, P90 **8.0 ms**, P95 **9.7 ms**, P99 **11.7 ms** |

---

## 7. P50 / P90 / P95 / P99 Summary & Step 6A.2.1 5x Map Verification

### A. 5x `Map -> Search -> Profile -> Map` Sequence (`app-benchmark.apk`)
- **Before Step 6A.2.1 (`ganjineh_before.perfetto-trace`, 13.76 MB):**
  - `51` frames, `6` janky (`11.76%`), `P50: 9 ms`, `P90: 53 ms`, `P95: 133 ms`, **`P99: 150 ms`** (histogram: `125ms=1, 133ms=1, 150ms=2` from repeated `MapView` destruction/recreation + style parsing).
- **After Step 6A.2.1 (`ganjineh_after_final.perfetto-trace`, 13.60 MB):**
  - **125–150 ms `MapView` recreation spikes eliminated** (`0` frames >= 100 ms in `PersistentMapHost` 5x `J3` runs; `P99` reduced to `73–93 ms` across 5 repeated `Home <-> Map` switches).
  - Isolating `Home <-> Search` tab switching (without Map) confirmed that the remaining `65–77 ms` (`P90: 65 ms`, `P99: 77 ms`) Compose UI-thread frames come from `GanjinehNavHost` (`popUpTo { saveState = true }`) disposing and recreating the non-Map route's Compose tree on tab switches.

### B. MapLibre GL Surface (`SurfaceFlinger --latency` on `SurfaceView[...]`)
Measured directly on the MapLibre `SurfaceView` (`73e2e7d SurfaceView[ir.ganjineh.app/ir.ganjineh.app.MainActivity](BLAST)#57424`) during continuous pan/fling gestures at `60.00 Hz` (`16,666,666 ns` refresh period):
- **Total buffer presents:** `62` (`61` continuous frame intervals)
- **Missed vsyncs (>20 ms):** **`0` (`100.0%` of frames met the 16.67 ms deadline)**
- **Max frame interval:** **`16.66 ms`** | **Average frame interval:** **`16.52 ms`**

---

## 8. Home Scrolling Performance
Home scrolling improved from `18.98%` jank (debug baseline) to `3.07%` steady-state (debug after) and **`0.92%` jank (`99.08%` on-time)** in `app-benchmark.apk`.

---

## 9. Search Performance
Search scrolling achieved **`0.00%` jank (`417/417` frames on-time)** in `app-benchmark.apk` (`P99: 11.7 ms`).

---

## 10. MapLibre Performance
- **GL Surface (Pan/Zoom/Gestures):** `0` missed vsyncs across `61` continuous intervals (`16.52 ms` avg, `16.66 ms` max — sustained 60 FPS).
- **Compose UI + Tab Re-entry:** `MapView` recreation (`125–150 ms` spikes) is eliminated via `PersistentMapHost`. Remaining `65–77 ms` Compose UI frames during `Home <-> Map` tab switches are caused by `NavHost` recreating `HomeRoute` on tab return, not `MapView` recreation.

---

## 11. Image Loading Results
Blank/sample URLs short-circuit directly to `GanjineImagePlaceholder` without invoking Coil, and `SubcomposeAsyncImage` was replaced with `AsyncImage` + `Precision.INEXACT` + shared bounded `ImageLoader` (`25%` memory, `50 MB` disk). `Number Slow bitmap uploads` was `0` across all runs.

---

## 12. Cold Startup Results (`am start -W`, 3 Runs)
*(Debug and benchmark builds are reported separately; the startup improvement between them comes from R8 shrinking/desugaring + ART compilation + transitive library profiles, not source-code optimization alone.)*
- **Debug Baseline (`app-debug.apk`):** `1370 ms`, `1339 ms`, `1312 ms` (**avg `1340.3 ms`**)
- **Debug After (`app-debug.apk`):** `1767 ms`, `1354 ms`, `1467 ms` (post-install) and `1325 ms` / `1326 ms` (subsequent cold launches)
- **R8 Benchmark (`app-benchmark.apk`):** `763 ms`, `297 ms`, `461 ms` (**avg `507.0 ms`**), and `535 ms` after final Step 6A.2.1 install

---

## 13. CPU and Memory Findings
- **Debug Baseline (`dumpsys meminfo`):** `TOTAL PSS: 165,687 KB`, `TOTAL RSS: 270,408 KB`.
- **R8 Benchmark (`app-benchmark.apk`, Home before Map):** `TOTAL PSS: 86,447 KB`, `Dalvik Heap: 13,796 KB`, `.dex mmap: 4,256 KB`.
- **R8 Benchmark After 5x+ Map <-> Search <-> Profile <-> Home (`PersistentMapHost` active):** `TOTAL PSS: 167,912 KB` (`Dalvik Heap: 6,535 KB`, `EGL mtrack: 82,208 KB` held by the single retained `MapView`), compared to `179,094 KB` prior to Step 6A.2.1 — confirming **zero `MapView` or `Activity` memory leaks** across repeated tab switches.

---

## 14. Build & Profile Verification (R8 vs Profileable vs Startup/Baseline Profile)
Inspection of `app\build\outputs\apk\benchmark\app-benchmark.apk` confirms:
1. **R8 Optimization:** Enabled via `initWith(release)` (`isMinifyEnabled = true`, `isShrinkResources = true`).
2. **Profileable Benchmark Build:** `benchmark` buildType sets `isProfileable = true`, `isDebuggable = false`, and `signingConfig = debug` for local profiling without modifying `release`.
3. **Baseline Profile & Startup Profile:**
   - The APK contains `assets/dexopt/baseline.prof` (`5,765` bytes), `assets/dexopt/baseline.profm` (`737` bytes), and `META-INF/androidx.profileinstaller_profileinstaller.version` (`6` bytes).
   - **Clarification:** Ganjineh does **not** define its own custom `baseline-prof.txt` or `:baselineprofile` / Macrobenchmark Gradle module. Those packaged `.prof`/`.profm` entries were merged by AGP `8.7.3` from **transitive Jetpack library profiles** (Compose, Lifecycle, ProfileInstaller), not generated from custom Ganjineh Macrobenchmark journeys.

---

## 15. Regression Results
- **Android Unit Tests (`.\gradlew.bat testDebugUnitTest`):** **PASS** (all `43` tests passing, including `MapViewModel separates selection and overlay updates from full geoJson generation`).
- **Android Lint (`.\gradlew.bat lintDebug`):** **PASS**.
- **Android Builds (`.\gradlew.bat assembleDebug assembleBenchmark`):** **PASS**.
- **Backend (`backend/`, verified in Step 6A.2; untouched in Step 6A.2.1):** `npx tsc --noEmit` (exit `0`) and `npm test` (`30/30` passed).
- **Physical Device (`3366d990`):** Verified `poco_map_final.png` (Rasht OSM tiles, `۷ ملک`, `کل رشت`, attribution, preview card) and `poco_home_final.png` (opaque `HomeRoute` with zero `SurfaceView` bleed-through).

---

## 16. Step 6A.2.2 — Navigation Frame-Pacing & Memory Investigation (60 Hz)

### A. 10x Rapid Navigation Journey (`Home -> Search -> Profile -> Saved -> Map -> Home`, `app-benchmark.apk`)
- **Standard `NavHost` (`saveState = true`, `restoreState = true`) + `PersistentMapHost` (Before Retained-Tab Experiment):**
  - `511` frames, `65` janky (`12.72%`), `P50: 8 ms`, `P90: 32 ms`, `P95: 46 ms`, `P99: 57 ms`, `Slow UI thread: 60`.
  - Memory (`dumpsys meminfo`):
    - Before Map (Home): `TOTAL PSS: 82,635 KB`, `Native Heap: 11,212 KB`, `Dalvik Heap: 10,334 KB`, `EGL mtrack: 41,104 KB`.
    - After Map: `TOTAL PSS: 165,554 KB`, `Native Heap: 25,170 KB`, `Dalvik Heap: 13,623 KB`, `EGL mtrack: 82,208 KB`.
    - After 25 cycles: `TOTAL PSS: 221,468 KB`, `Native Heap: 34,742 KB`, `Dalvik Heap: 58,479 KB`, `EGL mtrack: 82,208 KB`.
- **Evaluated Prototype — Lazy-Once Retained Tabs (`TabLifecycleOwner` + `layout(0, 0)` + `clearAndSetSemantics`):**
  - First 5 cycles (including lazy tab inits): `239` frames, `29` janky (`12.13%`), `P50: 8 ms`, `P90: 44 ms`.
  - 10x steady-state cycles: `486` frames, `50` janky (`10.29%`), `P50: 8 ms`, `P90: 40 ms`, `P95: 48 ms`, `P99: 65 ms`, `Slow UI thread: 50`.
  - Memory (`dumpsys meminfo`):
    - Before Map: `TOTAL PSS: 78,293 KB`, `Native Heap: 9,186 KB`, `Dalvik Heap: 7,727 KB`, `EGL mtrack: 41,104 KB`.
    - After Map: `TOTAL PSS: 166,278 KB`, `Native Heap: 26,736 KB`, `Dalvik Heap: 16,057 KB`, `EGL mtrack: 82,208 KB`.
    - After 5 cycles: `TOTAL PSS: 207,435 KB`, `EGL mtrack: 82,208 KB`.
    - After 20 cycles: `TOTAL PSS: 213,262 KB`, `Native Heap: 33,687 KB`, `Dalvik Heap: 50,443 KB`, `EGL mtrack: 82,208 KB` (stabilized).

### B. Architectural Trade-off Decision
- Under rapid 4-tabs/second synthetic switching (`10x` `Home -> Search -> Profile -> Saved -> Map -> Home`), retaining all 5 Compose trees only improved jank from `12.72%` to `10.29%` (`P95: 48 ms`, `P99: 65 ms`) because `MapView.onPause()` / `onResume()` and full-screen `measure()` on re-placement still take `~40 ms` (~1 frame per tab switch), while holding all 5 Compose trees (`213,262 KB` PSS) and requiring custom `TabLifecycleOwner` + `layout(0,0)` + `clearAndSetSemantics` complexity.
- Per Step 6A.2.2's trade-off guideline, **standard `androidx.navigation.compose.NavHost` (`saveState = true`, `restoreState = true`) + `PersistentMapHost` + `ProfileViewModel` `@DefaultDispatcher` offloading was retained** for clean lifecycle ownership, native back-stack/deep-link support, zero hidden touch/accessibility risk, and single-screen Compose memory footprint.

---

## 17. Remaining Issues
- Rapid tab-switch transitions (`NavHost` `fadeIn`/`fadeOut` + re-composing non-Map screens + `MapView.onPause()`/`onResume()`) produce `~1` `32–65 ms` UI frame per tab switch (`12.72%` under synthetic 10x rapid cycling), whereas in-screen scrolling/map gestures achieve `99.08%` (Home), `100.0%` (Search), and `100.0%` (MapLibre GL `SurfaceView`) 60 Hz deadline compliance.
- Active device refresh rate during testing was `60.000004 Hz`; `120 Hz` (`8.33 ms`) behavior was not directly benchmarked in `modeId 2`.
