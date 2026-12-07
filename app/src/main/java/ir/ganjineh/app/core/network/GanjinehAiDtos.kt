package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.TransactionType
import kotlinx.serialization.Serializable

@Serializable
data class AiStructuredFiltersDto(
    val transactionType: String? = null,
    val propertyType: String? = null,
    val city: String? = null,
    val neighborhood: String? = null,
    val minPrice: Long? = null,
    val maxPrice: Long? = null,
    val minArea: Int? = null,
    val maxArea: Int? = null,
    val bedrooms: Int? = null,
    val sort: String? = null,
)

@Serializable
data class AiConversationTurnDto(
    val role: String,
    val content: String,
)

@Serializable
data class AiInterpretRequestDto(
    val query: String,
    val currentFilters: AiStructuredFiltersDto? = null,
    val history: List<AiConversationTurnDto>? = null,
)

@Serializable
data class AiInterpretationDto(
    val schemaVersion: Int = 1,
    val intent: String,
    val filters: AiStructuredFiltersDto,
    val removedFilters: List<String> = emptyList(),
    val missingInformation: List<String> = emptyList(),
    val unsupportedRequirements: List<String> = emptyList(),
    val clarificationNeeded: Boolean = false,
    val clarificationQuestion: String? = null,
    val assistantMessage: String,
    val aiGenerated: Boolean = true,
    val modelUsed: String = "",
)

@Serializable
data class AiExplainRequestDto(
    val query: String? = null,
    val propertyIds: List<String>,
)

@Serializable
data class AiExplainResponseDto(
    val summary: String,
    val highlights: List<String> = emptyList(),
    val verifiedProperties: List<PropertyRemoteDto> = emptyList(),
    val aiGenerated: Boolean = true,
    val modelUsed: String = "",
)

fun AiStructuredFiltersDto.toDomainFilter(
    baseQuery: String = "",
    fallbackSort: PropertySortOption = PropertySortOption.NEWEST,
): PropertySearchFilter = PropertySearchFilter(
    query = baseQuery,
    category = propertyType?.let {
        runCatching { PropertyCategory.valueOf(it) }.getOrDefault(PropertyCategory.ALL)
    } ?: PropertyCategory.ALL,
    transactionType = transactionType?.let {
        runCatching { TransactionType.valueOf(it) }.getOrDefault(TransactionType.ALL)
    } ?: TransactionType.ALL,
    minPriceToman = minPrice,
    maxPriceToman = maxPrice,
    minAreaSqm = minArea,
    maxAreaSqm = maxArea,
    minBedrooms = bedrooms,
    neighborhood = neighborhood,
    sortOption = sort?.let {
        runCatching { PropertySortOption.valueOf(it) }.getOrDefault(fallbackSort)
    } ?: fallbackSort,
)

fun PropertySearchFilter.toAiDto(): AiStructuredFiltersDto = AiStructuredFiltersDto(
    transactionType = transactionType.takeIf { it != TransactionType.ALL }?.name,
    propertyType = category.takeIf { it != PropertyCategory.ALL }?.name,
    city = "رشت",
    neighborhood = neighborhood,
    minPrice = minPriceToman,
    maxPrice = maxPriceToman,
    minArea = minAreaSqm,
    maxArea = maxAreaSqm,
    bedrooms = minBedrooms,
    sort = sortOption.name,
)
