package ir.ganjineh.app.feature.map

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import org.maplibre.android.style.expressions.Expression.all
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.toString as exprToString
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource

internal const val MAP_SOURCE_ID = "ganjineh-properties-source"
internal const val MAP_SELECTED_SOURCE_ID = "ganjineh-selected-property-source"
private const val LAYER_CLUSTER_CIRCLES = "ganjineh-cluster-circles"
private const val LAYER_CLUSTER_COUNT = "ganjineh-cluster-count"
private const val LAYER_APPROX_HALO = "ganjineh-approx-halo"
private const val LAYER_PROPERTY_PINS = "ganjineh-property-pins"
private const val LAYER_SELECTED_PIN = "ganjineh-selected-pin"
private const val LAYER_PROPERTY_LABELS = "ganjineh-property-labels"

data class MapCameraTarget(
    val latitude: Double,
    val longitude: Double,
    val zoom: Double,
    val nonce: Long,
)

@Composable
fun MapViewContainer(
    geoJson: String,
    selectedGeoJson: String,
    cameraTarget: MapCameraTarget?,
    recenterUserLocationNonce: Long,
    onMarkerClick: (String) -> Unit,
    onMapLoaded: () -> Unit,
    onMapLoadFailed: (String) -> Unit,
    onUserLocationResult: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = true,
) {
    val retainedHolder = LocalMapViewHolder.current
    if (retainedHolder != null) {
        retainedHolder.bindRouteState(
            visible = isActive,
            geoJson = geoJson,
            selectedGeoJson = selectedGeoJson,
            cameraTarget = cameraTarget,
            recenterUserLocationNonce = recenterUserLocationNonce,
            onMarkerClick = onMarkerClick,
            onMapLoaded = onMapLoaded,
            onMapLoadFailed = onMapLoadFailed,
            onUserLocationResult = onUserLocationResult,
        )
        DisposableEffect(retainedHolder) {
            onDispose {
                retainedHolder.setVisible(false)
            }
        }
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val holder = remember { MapViewHolder() }

    val mapLibreMap = holder.mapLibreMap
    val loadedStyle = holder.loadedStyle

    val currentGeoJson by rememberUpdatedState(geoJson)
    val currentSelectedGeoJson by rememberUpdatedState(selectedGeoJson)
    val currentOnMarkerClick by rememberUpdatedState(onMarkerClick)
    val currentOnMapLoaded by rememberUpdatedState(onMapLoaded)
    val currentOnMapLoadFailed by rememberUpdatedState(onMapLoadFailed)

    holder.onMarkerClickDelegate = { id -> currentOnMarkerClick(id) }
    holder.onMapLoadedDelegate = { currentOnMapLoaded() }
    holder.onMapLoadFailedDelegate = { msg -> currentOnMapLoadFailed(msg) }

    var attachedMapView by remember { mutableStateOf(holder.mapView) }

    DisposableEffect(lifecycleOwner, holder, attachedMapView) {
        val mapView = attachedMapView ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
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

    LaunchedEffect(loadedStyle, geoJson) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (holder.lastAppliedGeoJson == geoJson) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(MAP_SOURCE_ID)
        source?.setGeoJson(geoJson)
        holder.lastAppliedGeoJson = geoJson
    }

    LaunchedEffect(loadedStyle, selectedGeoJson) {
        val style = loadedStyle ?: return@LaunchedEffect
        if (holder.lastAppliedSelectedGeoJson == selectedGeoJson) return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(MAP_SELECTED_SOURCE_ID)
        source?.setGeoJson(selectedGeoJson)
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

    LaunchedEffect(mapLibreMap, loadedStyle, recenterUserLocationNonce) {
        if (recenterUserLocationNonce <= 0L) return@LaunchedEffect
        if (recenterUserLocationNonce == holder.lastHandledRecenterNonce) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = loadedStyle ?: return@LaunchedEffect
        holder.lastHandledRecenterNonce = recenterUserLocationNonce
        val ok = MapLocationManager.enableAndCenterOnce(context, map, style)
        onUserLocationResult(ok)
    }

    holder.bindRouteState(
        visible = isActive,
        geoJson = geoJson,
        selectedGeoJson = selectedGeoJson,
        cameraTarget = cameraTarget,
        recenterUserLocationNonce = recenterUserLocationNonce,
        onMarkerClick = currentOnMarkerClick,
        onMapLoaded = currentOnMapLoaded,
        onMapLoadFailed = currentOnMapLoadFailed,
        onUserLocationResult = onUserLocationResult,
    )

    AndroidView(
        factory = { viewContext ->
            holder.acquireOrCreateMapView(
                context = viewContext,
                onSetupLayers = ::setupPropertyLayers,
                onQueryRenderedPin = ::queryRenderedPinId,
                onQueryRenderedCluster = ::queryRenderedHasCluster,
            ).also { mv ->
                attachedMapView = mv
            }
        },
        modifier = modifier,
    )
}

internal fun queryRenderedPinId(map: org.maplibre.android.maps.MapLibreMap, point: LatLng): String? {
    val screenPoint = map.projection.toScreenLocation(point)
    return map.queryRenderedFeatures(
        screenPoint,
        LAYER_SELECTED_PIN,
        LAYER_PROPERTY_PINS,
        LAYER_APPROX_HALO,
    ).firstOrNull()?.getStringProperty("id")
}

internal fun queryRenderedHasCluster(map: org.maplibre.android.maps.MapLibreMap, point: LatLng): Boolean {
    val screenPoint = map.projection.toScreenLocation(point)
    return map.queryRenderedFeatures(screenPoint, LAYER_CLUSTER_CIRCLES).isNotEmpty()
}

internal fun setupPropertyLayers(
    style: Style,
    initialGeoJson: String,
    initialSelectedGeoJson: String,
) {
    if (style.getSource(MAP_SOURCE_ID) == null) {
        val options = GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(50)
            .withClusterMaxZoom(15)
        style.addSource(GeoJsonSource(MAP_SOURCE_ID, initialGeoJson, options))
    }

    if (style.getSource(MAP_SELECTED_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(MAP_SELECTED_SOURCE_ID, initialSelectedGeoJson))
    }

    if (style.getLayer(LAYER_CLUSTER_CIRCLES) == null) {
        val clusterCircles = CircleLayer(LAYER_CLUSTER_CIRCLES, MAP_SOURCE_ID).apply {
            setProperties(
                circleColor(Color.parseColor("#D8E0D2")),
                circleStrokeColor(Color.parseColor("#A7B89B")),
                circleStrokeWidth(2f),
                circleRadius(18f),
            )
            setFilter(has("point_count"))
        }
        style.addLayer(clusterCircles)
    }

    if (style.getLayer(LAYER_CLUSTER_COUNT) == null) {
        val clusterCount = SymbolLayer(LAYER_CLUSTER_COUNT, MAP_SOURCE_ID).apply {
            setProperties(
                textField(exprToString(get("point_count"))),
                textSize(13f),
                textColor(Color.parseColor("#171717")),
                textAllowOverlap(true),
                textIgnorePlacement(true),
            )
            setFilter(has("point_count"))
        }
        style.addLayer(clusterCount)
    }

    // Approximate location uncertainty halo (distinct from exact pin)
    if (style.getLayer(LAYER_APPROX_HALO) == null) {
        val approxHalo = CircleLayer(LAYER_APPROX_HALO, MAP_SOURCE_ID).apply {
            setProperties(
                circleColor(Color.parseColor("#A7B89B")),
                circleOpacity(0.28f),
                circleStrokeColor(Color.parseColor("#64896D")),
                circleStrokeWidth(2f),
                circleRadius(24f),
            )
            setFilter(
                all(
                    not(has("point_count")),
                    eq(get("precision"), literal("approximate")),
                ),
            )
        }
        style.addLayer(approxHalo)
    }

    // Verified property pins
    if (style.getLayer(LAYER_PROPERTY_PINS) == null) {
        val propertyPins = CircleLayer(LAYER_PROPERTY_PINS, MAP_SOURCE_ID).apply {
            setProperties(
                circleColor(Color.parseColor("#FFFFFF")),
                circleStrokeColor(Color.parseColor("#A7B89B")),
                circleStrokeWidth(2.5f),
                circleRadius(9f),
            )
            setFilter(not(has("point_count")))
        }
        style.addLayer(propertyPins)
    }

    // Selected property highlight pin (separate lightweight GeoJsonSource)
    if (style.getLayer(LAYER_SELECTED_PIN) == null) {
        val selectedPin = CircleLayer(LAYER_SELECTED_PIN, MAP_SELECTED_SOURCE_ID).apply {
            setProperties(
                circleColor(Color.parseColor("#171717")),
                circleStrokeColor(Color.parseColor("#171717")),
                circleStrokeWidth(2.5f),
                circleRadius(11f),
            )
        }
        style.addLayer(selectedPin)
    }

    // Price label above each unclustered property marker
    if (style.getLayer(LAYER_PROPERTY_LABELS) == null) {
        val labels = SymbolLayer(LAYER_PROPERTY_LABELS, MAP_SOURCE_ID).apply {
            setProperties(
                textField(get("priceLabel")),
                textSize(11f),
                textColor(Color.parseColor("#171717")),
                textOffset(arrayOf(0f, -1.7f)),
                textAllowOverlap(false),
            )
            setFilter(not(has("point_count")))
        }
        style.addLayer(labels)
    }
}
