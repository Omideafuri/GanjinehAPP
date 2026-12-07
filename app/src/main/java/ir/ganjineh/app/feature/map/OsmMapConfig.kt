package ir.ganjineh.app.feature.map

import android.content.Context
import ir.ganjineh.app.BuildConfig
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.module.http.HttpRequestUtil
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Standard OpenStreetMap Carto raster tile configuration.
 * Kept configurable so a compliant alternative tile provider can be swapped later.
 */
object OsmTileConfig {
    const val STANDARD_TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    const val ATTRIBUTION_TEXT = "© OpenStreetMap contributors"
    const val ATTRIBUTION_URL = "https://www.openstreetmap.org/copyright"
    val USER_AGENT: String =
        "GanjinehAndroid/${BuildConfig.VERSION_NAME} (ir.ganjineh.app; Rasht Real Estate)"

    fun buildStandardOsmStyleJson(tileUrlTemplate: String = STANDARD_TILE_URL): String =
        """
        {
          "version": 8,
          "name": "OSM Standard",
          "sources": {
            "osm-tiles": {
              "type": "raster",
              "tiles": ["$tileUrlTemplate"],
              "tileSize": 256,
              "minzoom": 0,
              "maxzoom": 19,
              "attribution": "$ATTRIBUTION_TEXT"
            }
          },
          "layers": [
            {
              "id": "osm-raster-layer",
              "type": "raster",
              "source": "osm-tiles"
            }
          ]
        }
        """.trimIndent()
}

object RashtMapDefaults {
    val CENTER = LatLng(37.2808, 49.5832)
    const val INITIAL_ZOOM = 12.8
    const val NEIGHBORHOOD_ZOOM = 14.2
    const val PROPERTY_ZOOM = 15.2
    const val MIN_ZOOM = 10.5
    const val MAX_ZOOM = 18.0

    val BOUNDS: LatLngBounds = LatLngBounds.Builder()
        .include(LatLng(37.16, 49.45))
        .include(LatLng(37.40, 49.72))
        .build()
}

data class NeighborhoodCameraRef(
    val id: String,
    val nameFa: String,
    val latitude: Double,
    val longitude: Double,
)

/**
 * Documented Rasht neighborhood reference centroids matching backend D1 migration 0002.
 */
object RashtNeighborhoodRefs {
    val ALL = listOf(
        NeighborhoodCameraRef("golsar", "گلسار", 37.2952, 49.5753),
        NeighborhoodCameraRef("manzarieh", "منظریه", 37.2665, 49.5892),
        NeighborhoodCameraRef("moallem", "بلوار معلم", 37.2798, 49.5764),
        NeighborhoodCameraRef("deylaman", "دیلمان", 37.3025, 49.5890),
        NeighborhoodCameraRef("rashtian", "رشتیان", 37.2830, 49.5585),
        NeighborhoodCameraRef("lakani", "لاکانی", 37.2735, 49.5830),
        NeighborhoodCameraRef("bistoon", "بیستون", 37.2810, 49.5715),
        NeighborhoodCameraRef("motahari", "مطهری", 37.2762, 49.5880),
    )

    fun findByName(name: String): NeighborhoodCameraRef? =
        ALL.firstOrNull { it.nameFa == name || name.contains(it.nameFa) }
}

/**
 * Initializes MapLibre once and configures its OkHttpClient with an identifiable
 * Ganjineh User-Agent and standard HTTP caching (respecting Cache-Control / ETag).
 */
object MapLibreInitializer {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appContext = context.applicationContext
            val cacheDir = File(appContext.cacheDir, "osm_tiles_http")
            val tileHttpClient = OkHttpClient.Builder()
                .cache(Cache(cacheDir, 16L * 1024L * 1024L))
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("User-Agent", OsmTileConfig.USER_AGENT)
                        .build()
                    chain.proceed(request)
                }
                .build()

            MapLibre.getInstance(appContext)
            HttpRequestUtil.setOkHttpClient(tileHttpClient)
            initialized = true
        }
    }
}
