package ir.ganjineh.app.feature.map

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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

private const val SOURCE_ID = "ganjineh-properties-source"
private const val LAYER_CLUSTER_CIRCLES = "ganjineh-cluster-circles"
private const val LAYER_CLUSTER_COUNT = "ganjineh-cluster-count"
private const val LAYER_APPROX_HALO = "ganjineh-approx-halo"
private const val LAYER_PROPERTY_PINS = "ganjineh-property-pins"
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
    cameraTarget: MapCameraTarget?,
    recenterUserLocationNonce: Long,
    onMarkerClick: (String) -> Unit,
    onMapLoaded: () -> Unit,
    onMapLoadFailed: (String) -> Unit,
    onUserLocationResult: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    MapLibreInitializer.ensureInitialized(context)

    val mapView = remember { MapView(context) }
    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyle by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDestroy()
        }
    }

    LaunchedEffect(loadedStyle, geoJson) {
        val style = loadedStyle ?: return@LaunchedEffect
        val source = style.getSourceAs<GeoJsonSource>(SOURCE_ID)
        source?.setGeoJson(geoJson)
    }

    LaunchedEffect(mapLibreMap, cameraTarget?.nonce) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val target = cameraTarget ?: return@LaunchedEffect
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(target.latitude, target.longitude),
                target.zoom,
            ),
        )
    }

    LaunchedEffect(mapLibreMap, loadedStyle, recenterUserLocationNonce) {
        if (recenterUserLocationNonce <= 0L) return@LaunchedEffect
        val map = mapLibreMap ?: return@LaunchedEffect
        val style = loadedStyle ?: return@LaunchedEffect
        val ok = MapLocationManager.enableAndCenterOnce(context, map, style)
        onUserLocationResult(ok)
    }

    AndroidView(
        factory = {
            mapView.apply {
                addOnDidFailLoadingMapListener { errorMsg ->
                    onMapLoadFailed(errorMsg.ifBlank { "خطا در دریافت نقشه" })
                }
                getMapAsync { map ->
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
                        setupPropertyLayers(style, geoJson)
                        loadedStyle = style
                        onMapLoaded()
                    }

                    map.addOnMapClickListener { point ->
                        val screenPoint = map.projection.toScreenLocation(point)

                        // 1. Check unclustered property pins first
                        val propFeatures = map.queryRenderedFeatures(
                            screenPoint,
                            LAYER_PROPERTY_PINS,
                            LAYER_APPROX_HALO,
                        )
                        val propId = propFeatures.firstOrNull()?.getStringProperty("id")
                        if (!propId.isNullOrBlank()) {
                            onMarkerClick(propId)
                            return@addOnMapClickListener true
                        }

                        // 2. Check cluster circles -> zoom in naturally
                        val clusterFeatures = map.queryRenderedFeatures(screenPoint, LAYER_CLUSTER_CIRCLES)
                        val cluster = clusterFeatures.firstOrNull()
                        if (cluster != null) {
                            val nextZoom = (map.cameraPosition.zoom + 1.8).coerceAtMost(RashtMapDefaults.MAX_ZOOM)
                            map.animateCamera(CameraUpdateFactory.newLatLngZoom(point, nextZoom))
                            return@addOnMapClickListener true
                        }

                        false
                    }
                }
            }
        },
        modifier = modifier,
    )
}

private fun setupPropertyLayers(style: Style, initialGeoJson: String) {
    if (style.getSource(SOURCE_ID) == null) {
        val options = GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(50)
            .withClusterMaxZoom(15)
        style.addSource(GeoJsonSource(SOURCE_ID, initialGeoJson, options))
    }

    if (style.getLayer(LAYER_CLUSTER_CIRCLES) == null) {
        val clusterCircles = CircleLayer(LAYER_CLUSTER_CIRCLES, SOURCE_ID).apply {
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
        val clusterCount = SymbolLayer(LAYER_CLUSTER_COUNT, SOURCE_ID).apply {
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
        val approxHalo = CircleLayer(LAYER_APPROX_HALO, SOURCE_ID).apply {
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

    // Verified property pin (and selected highlight)
    if (style.getLayer(LAYER_PROPERTY_PINS) == null) {
        val propertyPins = CircleLayer(LAYER_PROPERTY_PINS, SOURCE_ID).apply {
            setProperties(
                circleColor(
                    switchCase(
                        eq(get("selected"), literal(true)),
                        literal("#171717"),
                        literal("#FFFFFF"),
                    ),
                ),
                circleStrokeColor(
                    switchCase(
                        eq(get("selected"), literal(true)),
                        literal("#171717"),
                        literal("#A7B89B"),
                    ),
                ),
                circleStrokeWidth(2.5f),
                circleRadius(
                    switchCase(
                        eq(get("selected"), literal(true)),
                        literal(11f),
                        literal(9f),
                    ),
                ),
            )
            setFilter(not(has("point_count")))
        }
        style.addLayer(propertyPins)
    }

    // Price label above each unclustered property marker
    if (style.getLayer(LAYER_PROPERTY_LABELS) == null) {
        val labels = SymbolLayer(LAYER_PROPERTY_LABELS, SOURCE_ID).apply {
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
