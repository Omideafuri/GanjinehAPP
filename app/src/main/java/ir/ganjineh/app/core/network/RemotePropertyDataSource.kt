package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.TransactionType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RemotePropertyDataSource @Inject constructor(
    private val apiService: GanjinehApiService,
) {
    suspend fun fetchProperties(
        filter: PropertySearchFilter = PropertySearchFilter(),
        page: Int = 1,
        limit: Int = 20,
    ): Result<PaginatedPropertiesDto> = runCatching {
        val response = apiService.getProperties(
            page = page,
            limit = limit,
            query = filter.query.takeIf { it.isNotBlank() },
            category = filter.category.takeIf { it != PropertyCategory.ALL }?.name,
            transactionType = filter.transactionType.takeIf { it != TransactionType.ALL }?.name,
            minPrice = filter.minPriceToman,
            maxPrice = filter.maxPriceToman,
            minArea = filter.minAreaSqm,
            maxArea = filter.maxAreaSqm,
            bedrooms = filter.minBedrooms,
            neighborhood = filter.neighborhood?.takeIf { it.isNotBlank() },
            sort = filter.sortOption.name,
        )
        if (!response.ok || response.data == null) {
            throw IllegalStateException(response.error?.message ?: "Remote API error")
        }
        response.data
    }

    suspend fun fetchPropertyById(id: String): Result<PropertyRemoteDto> = runCatching {
        val response = apiService.getPropertyById(id)
        if (!response.ok || response.data == null) {
            throw IllegalStateException(response.error?.message ?: "Property not found")
        }
        response.data
    }

    suspend fun fetchNeighborhoods(): Result<List<NeighborhoodRemoteDto>> = runCatching {
        val response = apiService.getNeighborhoods()
        if (!response.ok || response.data == null) {
            throw IllegalStateException(response.error?.message ?: "Neighborhoods unavailable")
        }
        response.data
    }
}
