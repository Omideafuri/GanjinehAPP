package ir.ganjineh.app.feature.map

import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Builds a GeoJSON FeatureCollection for MapLibre clustering and marker rendering.
 * Properties with unavailable coordinates (latitude == null or longitude == null) are excluded.
 */
object PropertyMarkerGeoJson {

    fun buildFeatureCollectionJson(
        properties: List<PropertyPreviewUiModel>,
        selectedPropertyId: String?,
    ): String {
        val features: JsonArray = buildJsonArray {
            for (property in properties) {
                val lat = property.latitude ?: continue
                val lng = property.longitude ?: continue
                val precision = if (property.isApproximateLocation) "approximate" else "verified"
                val isSelected = property.id == selectedPropertyId

                add(
                    buildJsonObject {
                        put("type", "Feature")
                        put(
                            "geometry",
                            buildJsonObject {
                                put("type", "Point")
                                put(
                                    "coordinates",
                                    buildJsonArray {
                                        add(JsonPrimitive(lng))
                                        add(JsonPrimitive(lat))
                                    },
                                )
                            },
                        )
                        put(
                            "properties",
                            buildJsonObject {
                                put("id", property.id)
                                put("priceLabel", property.shortPriceLabel)
                                put("precision", precision)
                                put("selected", isSelected)
                                put("category", property.category)
                                put("transactionType", property.transactionType)
                            },
                        )
                    },
                )
            }
        }

        val root: JsonObject = buildJsonObject {
            put("type", "FeatureCollection")
            put("features", features)
        }
        return root.toString()
    }
}
