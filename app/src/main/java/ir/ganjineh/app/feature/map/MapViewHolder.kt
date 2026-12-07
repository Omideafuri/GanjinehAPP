package ir.ganjineh.app.feature.map

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/**
 * Activity-scoped, lazily initialized MapView host that keeps a single [MapView] and its
 * GL/SurfaceView attached to the window once the Map tab is first visited, pausing rendering
 * when offscreen and destroying only when the host Activity finishes.
 */
@Stable
class MapViewHolder {
    var hasRequestedMap by mutableStateOf(false)
        private set

    var isMapVisible by mutableStateOf(false)
        private set

    var geoJson by mutableStateOf("""{"type":"FeatureCollection","features":[]}""")
        private set

    var selectedGeoJson by mutableStateOf("""{"type":"FeatureCollection","features":[]}""")
        private set

    var cameraTarget by mutableStateOf<MapCameraTarget?>(null)
        private set

    var recenterUserLocationNonce by mutableLongStateOf(0L)
        private set

    var mapView: MapView? = null
        private set

    var mapLibreMap by mutableStateOf<MapLibreMap?>(null)
        private set

    var loadedStyle by mutableStateOf<Style?>(null)
        private set

    var lastAppliedGeoJson: String? = null
    var lastAppliedSelectedGeoJson: String? = null
    var lastHandledCameraNonce: Long = 0L
    var lastHandledRecenterNonce: Long = 0L

    var onMarkerClickDelegate: ((String) -> Unit)? = null
    var onMapLoadedDelegate: (() -> Unit)? = null
    var onMapLoadFailedDelegate: ((String) -> Unit)? = null
    var onUserLocationResultDelegate: ((Boolean) -> Unit)? = null

    private var isDestroyed = false

    fun bindRouteState(
        visible: Boolean,
        geoJson: String,
        selectedGeoJson: String,
        cameraTarget: MapCameraTarget?,
        recenterUserLocationNonce: Long,
        onMarkerClick: (String) -> Unit,
        onMapLoaded: () -> Unit,
        onMapLoadFailed: (String) -> Unit,
        onUserLocationResult: (Boolean) -> Unit,
    ) {
        if (visible) {
            hasRequestedMap = true
        }
        isMapVisible = visible
        this.geoJson = geoJson
        this.selectedGeoJson = selectedGeoJson
        this.cameraTarget = cameraTarget
        this.recenterUserLocationNonce = recenterUserLocationNonce
        onMarkerClickDelegate = onMarkerClick
        onMapLoadedDelegate = onMapLoaded
        onMapLoadFailedDelegate = onMapLoadFailed
        onUserLocationResultDelegate = onUserLocationResult
        if (visible && loadedStyle != null) {
            onMapLoaded()
        }
    }

    fun setVisible(visible: Boolean) {
        isMapVisible = visible
    }

    fun acquireOrCreateMapView(
        context: Context,
        onSetupLayers: (Style, String, String) -> Unit,
        onQueryRenderedPin: (MapLibreMap, LatLng) -> String?,
        onQueryRenderedCluster: (MapLibreMap, LatLng) -> Boolean,
    ): MapView {
        isDestroyed = false
        val existing = mapView
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }

        val hostContext = context.findActivity() ?: context.applicationContext
        MapLibreInitializer.ensureInitialized(hostContext)

        return MapView(hostContext).also { created ->
            mapView = created
            created.onStart()
            created.addOnDidFailLoadingMapListener { errorMsg ->
                onMapLoadFailedDelegate?.invoke(errorMsg.ifBlank { "خطا در دریافت نقشه" })
            }
            created.getMapAsync { map ->
                if (isDestroyed) return@getMapAsync
                mapLibreMap = map
                map.setMinZoomPreference(RashtMapDefaults.MIN_ZOOM)
                map.setMaxZoomPreference(RashtMapDefaults.MAX_ZOOM)
                map.setLatLngBoundsForCameraTarget(RashtMapDefaults.BOUNDS)
                map.uiSettings.isAttributionEnabled = false // Rendered via clickable Compose MapAttribution
                map.uiSettings.isLogoEnabled = false

                map.cameraPosition = CameraPosition.Builder()
                    .target(RashtMapDefaults.CENTER)
                    .zoom(RashtMapDefaults.INITIAL_ZOOM)
                    .build()

                val styleJson = OsmTileConfig.buildStandardOsmStyleJson()
                map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
                    if (isDestroyed) return@setStyle
                    val initialGeo = geoJson
                    val initialSel = selectedGeoJson
                    onSetupLayers(style, initialGeo, initialSel)
                    lastAppliedGeoJson = initialGeo
                    lastAppliedSelectedGeoJson = initialSel
                    loadedStyle = style
                    onMapLoadedDelegate?.invoke()
                }

                map.addOnMapClickListener { point ->
                    val propId = onQueryRenderedPin(map, point)
                    if (!propId.isNullOrBlank()) {
                        onMarkerClickDelegate?.invoke(propId)
                        return@addOnMapClickListener true
                    }
                    if (onQueryRenderedCluster(map, point)) {
                        val nextZoom = (map.cameraPosition.zoom + 1.8).coerceAtMost(RashtMapDefaults.MAX_ZOOM)
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, nextZoom))
                        return@addOnMapClickListener true
                    }
                    false
                }
            }
        }
    }

    fun destroy() {
        isDestroyed = true
        val mv = mapView
        mapView = null
        mapLibreMap = null
        loadedStyle = null
        lastAppliedGeoJson = null
        lastAppliedSelectedGeoJson = null
        onMarkerClickDelegate = null
        onMapLoadedDelegate = null
        onMapLoadFailedDelegate = null
        onUserLocationResultDelegate = null
        if (mv != null) {
            (mv.parent as? ViewGroup)?.removeView(mv)
            mv.onPause()
            mv.onStop()
            mv.onDestroy()
        }
    }
}

val LocalMapViewHolder = compositionLocalOf<MapViewHolder?> { null }

@Composable
fun rememberActivityMapViewHolder(): MapViewHolder {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember(context.findActivity() ?: context) { MapViewHolder() }

    DisposableEffect(lifecycleOwner, holder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> holder.mapView?.onStart()
                Lifecycle.Event.ON_RESUME -> if (holder.isMapVisible) holder.mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> holder.mapView?.onPause()
                Lifecycle.Event.ON_STOP -> holder.mapView?.onStop()
                Lifecycle.Event.ON_DESTROY -> holder.destroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            holder.destroy()
        }
    }

    return holder
}

@Composable
fun PersistentMapHost(
    holder: MapViewHolder,
    modifier: Modifier = Modifier,
) {
    if (!holder.hasRequestedMap) return

    val context = LocalContext.current
    val mapLibreMap = holder.mapLibreMap
    val loadedStyle = holder.loadedStyle
    val visible = holder.isMapVisible
    val geoJson = holder.geoJson
    val selectedGeoJson = holder.selectedGeoJson
    val cameraTarget = holder.cameraTarget
    val recenterNonce = holder.recenterUserLocationNonce

    LaunchedEffect(holder.mapView, visible) {
        val mv = holder.mapView ?: return@LaunchedEffect
        if (visible) {
            mv.onResume()
        } else {
            mv.onPause()
        }
    }

    LaunchedEffect(loadedStyle, geoJson) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (holder.lastAppliedGeoJson == geoJson) return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(MAP_SOURCE_ID)?.setGeoJson(geoJson)
        holder.lastAppliedGeoJson = geoJson
    }

    LaunchedEffect(loadedStyle, selectedGeoJson) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (holder.lastAppliedSelectedGeoJson == selectedGeoJson) return@LaunchedEffect
        style.getSourceAs<GeoJsonSource>(MAP_SELECTED_SOURCE_ID)?.setGeoJson(selectedGeoJson)
        holder.lastAppliedSelectedGeoJson = selectedGeoJson
    }

    LaunchedEffect(mapLibreMap, cameraTarget?.nonce) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val target = cameraTarget ?: return@LaunchedEffect
        if (target.nonce == holder.lastHandledCameraNonce) return@LaunchedEffect
        holder.lastHandledCameraNonce = target.nonce
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(target.latitude, target.longitude),
                target.zoom,
            ),
        )
    }

    LaunchedEffect(mapLibreMap, loadedStyle, recenterNonce) {
        if (recenterNonce <= 0L) return@LaunchedEffect
        if (recenterNonce == holder.lastHandledRecenterNonce) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = loadedStyle ?: return@LaunchedEffect
        holder.lastHandledRecenterNonce = recenterNonce
        val ok = MapLocationManager.enableAndCenterOnce(context, map, style)
        holder.onUserLocationResultDelegate?.invoke(ok)
    }

    AndroidView(
        factory = { viewContext ->
            holder.acquireOrCreateMapView(
                context = viewContext,
                onSetupLayers = ::setupPropertyLayers,
                onQueryRenderedPin = ::queryRenderedPinId,
                onQueryRenderedCluster = ::queryRenderedHasCluster,
            )
        },
        modifier = modifier,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
