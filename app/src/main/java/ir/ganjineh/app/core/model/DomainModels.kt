package ir.ganjineh.app.core.model

import androidx.compose.runtime.Immutable

enum class PropertyCategory(val labelFa: String) {
    ALL("همه"),
    APARTMENT("آپارتمان"),
    HOUSE_VILLA("خانه و ویلا"),
    LAND("زمین"),
    SHOP_COMMERCIAL("مغازه"),
    OFFICE("دفتر کار"),
    OTHER("سایر"),
    ;

    companion object {
        fun fromLabel(label: String): PropertyCategory =
            entries.firstOrNull { it.labelFa == label } ?: ALL
    }
}

enum class TransactionType(val labelFa: String) {
    ALL("همه"),
    SALE("فروش"),
    RENT("اجاره"),
    PRE_SALE("پیش‌فروش"),
    ;

    companion object {
        fun fromLabel(label: String): TransactionType =
            entries.firstOrNull { it.labelFa == label } ?: ALL
    }
}

enum class PropertySortOption(val labelFa: String) {
    NEWEST("جدیدترین"),
    CHEAPEST("ارزان‌ترین"),
    MOST_EXPENSIVE("گران‌ترین"),
    LARGEST_AREA("بیشترین متراژ"),
    ;

    companion object {
        fun fromLabel(label: String): PropertySortOption =
            entries.firstOrNull { it.labelFa == label } ?: NEWEST
    }
}

@Immutable
data class Property(
    val id: String,
    val source: String,
    val externalId: String?,
    val title: String,
    val description: String,
    val category: PropertyCategory,
    val transactionType: TransactionType,
    val priceToman: Long,
    val depositToman: Long? = null,
    val rentToman: Long? = null,
    val areaSqm: Int,
    val bedrooms: Int,
    val constructionYear: Int? = null,
    val neighborhood: String,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isApproximateLocation: Boolean = false,
    val imageUrls: List<String> = emptyList(),
    val features: List<String> = emptyList(),
    val relativeDateLabel: String = "امروز",
    val publishedAtEpochMs: Long,
    val isSampleData: Boolean = false,
    val verificationStatus: String = "تأییدنشده",
    val isFavorite: Boolean = false,
    val isComparable: Boolean = false,
)

@Immutable
data class PropertySearchFilter(
    val query: String = "",
    val category: PropertyCategory = PropertyCategory.ALL,
    val transactionType: TransactionType = TransactionType.ALL,
    val minPriceToman: Long? = null,
    val maxPriceToman: Long? = null,
    val minAreaSqm: Int? = null,
    val maxAreaSqm: Int? = null,
    val minBedrooms: Int? = null,
    val neighborhood: String? = null,
    val sortOption: PropertySortOption = PropertySortOption.NEWEST,
)

@Immutable
data class SavedSearch(
    val id: Long = 0L,
    val title: String,
    val filter: PropertySearchFilter,
    val createdAtEpochMs: Long,
)

@Immutable
data class RecentlyViewedProperty(
    val property: Property,
    val viewedAtEpochMs: Long,
)

@Immutable
data class PropertyComparisonResult(
    val properties: List<Property>,
    val minPricePerSqmPropertyId: String?,
    val largestAreaPropertyId: String?,
    val lowestPricePropertyId: String?,
    val priceDifferenceToman: Long,
    val areaDifferenceSqm: Int,
)

@Immutable
data class UserPreferences(
    val userName: String = "آرمان رضایی",
    val phoneNumber: String = "۰۹۱۱۴۸۲۱۹۰۴",
    val cityLabel: String = "رشت، گیلان",
    val favoriteNeighborhoods: List<String> = listOf("گلسار", "دیلمان"),
    val notificationsEnabled: Boolean = true,
    val priceDropAlertsEnabled: Boolean = true,
    val savedSearchAlertsEnabled: Boolean = true,
    val usePersianNumerals: Boolean = true,
    val compactCards: Boolean = false,
)

/**
 * Maps a domain [Property] into the Phase 2 Stitch [PropertyPreviewUiModel].
 */
fun Property.toPreviewUiModel(): PropertyPreviewUiModel {
    val shortPrice = when {
        priceToman >= 1_000_000_000L -> {
            val billions = priceToman / 1_000_000_000.0
            val formatted = if (billions % 1.0 == 0.0) {
                billions.toInt().toString()
            } else {
                String.format(java.util.Locale.US, "%.1f", billions)
            }
            "${formatted.toPersianDigits()} میلیارد"
        }
        priceToman >= 1_000_000L -> {
            val millions = priceToman / 1_000_000L
            "${millions.toString().toPersianDigits()} میلیون"
        }
        else -> "${priceToman.toString().toPersianDigits()} تومان"
    }

    return PropertyPreviewUiModel(
        id = id,
        title = title,
        neighborhood = neighborhood,
        category = category.labelFa,
        transactionType = transactionType.labelFa,
        priceToman = priceToman,
        areaSqm = areaSqm,
        bedrooms = bedrooms,
        relativeDate = relativeDateLabel,
        imageUrl = imageUrls.firstOrNull().orEmpty(),
        isFavorite = isFavorite,
        isComparable = isComparable,
        shortPriceLabel = shortPrice,
        locationPrecisionLabel = when {
            latitude == null || longitude == null -> "مکان نامشخص"
            isApproximateLocation -> "مکان تقریبی"
            else -> "مکان دقیق"
        },
        isApproximateLocation = isApproximateLocation,
        latitude = latitude,
        longitude = longitude,
    )
}

private fun String.toPersianDigits(): String {
    val digits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    val sb = StringBuilder(length)
    for (ch in this) {
        if (ch in '0'..'9') sb.append(digits[ch - '0']) else sb.append(ch)
    }
    return sb.toString()
}
