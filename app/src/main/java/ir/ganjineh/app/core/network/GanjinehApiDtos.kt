package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.TransactionType
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Serializable
data class ApiResponse<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: ApiErrorDto? = null,
)

@Serializable
data class ApiErrorDto(
    val code: String,
    val message: String,
)

@Serializable
data class HealthDto(
    val status: String,
    val database: Boolean,
    val environment: String,
    val timestamp: String,
)

@Serializable
data class PaginatedPropertiesDto(
    val items: List<PropertyRemoteDto>,
    val page: Int,
    val limit: Int,
    val total: Int,
    val hasMore: Boolean,
)

@Serializable
data class NeighborhoodRemoteDto(
    val id: String,
    val city: String,
    val nameFa: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val imageUrl: String? = null,
    val listingCount: Int = 0,
)

@Serializable
data class PropertyRemoteDto(
    val id: String,
    val source: String,
    val externalId: String? = null,
    val title: String,
    val description: String = "",
    val category: String,
    val transactionType: String,
    val priceToman: Long? = null,
    val depositToman: Long? = null,
    val rentToman: Long? = null,
    val areaSqm: Int,
    val bedrooms: Int = 0,
    val constructionYear: Int? = null,
    val floor: Int? = null,
    val totalFloors: Int? = null,
    val neighborhoodId: String? = null,
    val neighborhoodName: String = "",
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationPrecision: String = "unavailable",
    val images: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    val publishedAt: String,
    val firstSeenAt: String,
    val lastSeenAt: String,
    val verificationStatus: String = "unverified",
    val isSampleData: Boolean = false,
    val isFeatured: Boolean = false,
    val isComparable: Boolean = false,
)

fun PropertyRemoteDto.toDomain(isFavorite: Boolean = false): Property {
    val parsedPublishedMs = parseIso8601Millis(publishedAt) ?: System.currentTimeMillis()

    val isApprox = locationPrecision == "approximate"
    val safeLat = if (locationPrecision == "unavailable") null else latitude
    val safeLng = if (locationPrecision == "unavailable") null else longitude

    return Property(
        id = id,
        source = source,
        externalId = externalId,
        title = title,
        description = description,
        category = runCatching { PropertyCategory.valueOf(category) }.getOrDefault(PropertyCategory.OTHER),
        transactionType = runCatching { TransactionType.valueOf(transactionType) }.getOrDefault(TransactionType.SALE),
        priceToman = priceToman ?: 0L,
        depositToman = depositToman,
        rentToman = rentToman,
        areaSqm = areaSqm,
        bedrooms = bedrooms,
        constructionYear = constructionYear,
        neighborhood = neighborhoodName,
        address = address,
        latitude = safeLat,
        longitude = safeLng,
        isApproximateLocation = isApprox,
        imageUrls = images,
        features = features,
        relativeDateLabel = "جدید",
        publishedAtEpochMs = parsedPublishedMs,
        isSampleData = isSampleData,
        verificationStatus = verificationStatus,
        isFavorite = isFavorite,
        isComparable = isComparable,
    )
}

private fun parseIso8601Millis(iso: String): Long? = runCatching {
    val patterns = arrayOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
    )
    for (pattern in patterns) {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val parsed = runCatching { sdf.parse(iso) }.getOrNull()
        if (parsed != null) return@runCatching parsed.time
    }
    null
}.getOrNull()
