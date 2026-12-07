package ir.ganjineh.app.core.domain

import ir.ganjineh.app.core.common.PersianNormalizer
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertyComparisonResult
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.TransactionType
import javax.inject.Inject

/**
 * Deterministic filtering and sorting engine for Rasht properties.
 * Uses [PersianNormalizer] so Persian/Arabic variants and digits match reliably.
 */
object PropertyFilterEngine {

    fun filterAndSort(
        properties: List<Property>,
        filter: PropertySearchFilter,
    ): List<Property> {
        val filtered = properties.filter { property ->
            matchesFilter(property, filter)
        }

        return when (filter.sortOption) {
            PropertySortOption.NEWEST -> filtered.sortedByDescending { it.publishedAtEpochMs }
            PropertySortOption.CHEAPEST -> filtered.sortedBy { it.priceToman }
            PropertySortOption.MOST_EXPENSIVE -> filtered.sortedByDescending { it.priceToman }
            PropertySortOption.LARGEST_AREA -> filtered.sortedByDescending { it.areaSqm }
        }
    }

    fun matchesFilter(property: Property, filter: PropertySearchFilter): Boolean {
        if (filter.query.isNotBlank()) {
            val searchable = "${property.title} ${property.description} ${property.neighborhood} ${property.category.labelFa}"
            if (!PersianNormalizer.matchesTokens(searchable, filter.query)) {
                return false
            }
        }

        if (filter.category != PropertyCategory.ALL && property.category != filter.category) {
            return false
        }

        if (filter.transactionType != TransactionType.ALL && property.transactionType != filter.transactionType) {
            return false
        }

        if (filter.minPriceToman != null && property.priceToman < filter.minPriceToman) {
            return false
        }

        if (filter.maxPriceToman != null && property.priceToman > filter.maxPriceToman) {
            return false
        }

        if (filter.minAreaSqm != null && property.areaSqm < filter.minAreaSqm) {
            return false
        }

        if (filter.maxAreaSqm != null && property.areaSqm > filter.maxAreaSqm) {
            return false
        }

        if (filter.minBedrooms != null && property.bedrooms < filter.minBedrooms) {
            return false
        }

        if (!filter.neighborhood.isNullOrBlank()) {
            if (!PersianNormalizer.matchesTokens(property.neighborhood, filter.neighborhood)) {
                return false
            }
        }

        return true
    }
}

/**
 * Computes underlying comparison metrics for selected properties.
 */
class PropertyComparisonUseCase @Inject constructor() {
    operator fun invoke(properties: List<Property>): PropertyComparisonResult {
        if (properties.isEmpty()) {
            return PropertyComparisonResult(
                properties = emptyList(),
                minPricePerSqmPropertyId = null,
                largestAreaPropertyId = null,
                lowestPricePropertyId = null,
                priceDifferenceToman = 0L,
                areaDifferenceSqm = 0,
            )
        }

        val withValidArea = properties.filter { it.areaSqm > 0 }
        val minPricePerSqm = withValidArea.minByOrNull { it.priceToman.toDouble() / it.areaSqm }?.id
        val largestArea = properties.maxByOrNull { it.areaSqm }?.id
        val lowestPrice = properties.minByOrNull { it.priceToman }?.id
        val maxPrice = properties.maxOf { it.priceToman }
        val minPrice = properties.minOf { it.priceToman }
        val maxArea = properties.maxOf { it.areaSqm }
        val minArea = properties.minOf { it.areaSqm }

        return PropertyComparisonResult(
            properties = properties,
            minPricePerSqmPropertyId = minPricePerSqm,
            largestAreaPropertyId = largestArea,
            lowestPricePropertyId = lowestPrice,
            priceDifferenceToman = maxPrice - minPrice,
            areaDifferenceSqm = maxArea - minArea,
        )
    }
}
