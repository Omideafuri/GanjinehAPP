package ir.ganjineh.app.core.data.mapper

import ir.ganjineh.app.core.database.entity.PropertyEntity
import ir.ganjineh.app.core.database.entity.SavedSearchEntity
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.TransactionType

fun PropertyEntity.toDomain(isFavorite: Boolean = false): Property = Property(
    id = id,
    source = source,
    externalId = externalId,
    title = title,
    description = description,
    category = runCatching { PropertyCategory.valueOf(category) }.getOrDefault(PropertyCategory.OTHER),
    transactionType = runCatching { TransactionType.valueOf(transactionType) }.getOrDefault(TransactionType.SALE),
    priceToman = priceToman,
    depositToman = depositToman,
    rentToman = rentToman,
    areaSqm = areaSqm,
    bedrooms = bedrooms,
    constructionYear = constructionYear,
    neighborhood = neighborhood,
    address = address,
    latitude = latitude,
    longitude = longitude,
    isApproximateLocation = isApproximateLocation,
    imageUrls = imageUrls,
    features = features,
    relativeDateLabel = relativeDateLabel,
    publishedAtEpochMs = publishedAtEpochMs,
    isSampleData = isSampleData,
    verificationStatus = verificationStatus,
    isFavorite = isFavorite,
    isComparable = isComparable,
)

fun Property.toEntity(): PropertyEntity = PropertyEntity(
    id = id,
    source = source,
    externalId = externalId,
    title = title,
    description = description,
    category = category.name,
    transactionType = transactionType.name,
    priceToman = priceToman,
    depositToman = depositToman,
    rentToman = rentToman,
    areaSqm = areaSqm,
    bedrooms = bedrooms,
    constructionYear = constructionYear,
    neighborhood = neighborhood,
    address = address,
    latitude = latitude,
    longitude = longitude,
    isApproximateLocation = isApproximateLocation,
    imageUrls = imageUrls,
    features = features,
    relativeDateLabel = relativeDateLabel,
    publishedAtEpochMs = publishedAtEpochMs,
    isSampleData = isSampleData,
    verificationStatus = verificationStatus,
    isComparable = isComparable,
)

fun SavedSearchEntity.toDomain(): SavedSearch = SavedSearch(
    id = id,
    title = title,
    filter = PropertySearchFilter(
        query = query,
        category = runCatching { PropertyCategory.valueOf(category) }.getOrDefault(PropertyCategory.ALL),
        transactionType = runCatching { TransactionType.valueOf(transactionType) }.getOrDefault(TransactionType.ALL),
        minPriceToman = minPriceToman,
        maxPriceToman = maxPriceToman,
        minAreaSqm = minAreaSqm,
        maxAreaSqm = maxAreaSqm,
        minBedrooms = minBedrooms,
        neighborhood = neighborhood,
        sortOption = runCatching { PropertySortOption.valueOf(sortOption) }.getOrDefault(PropertySortOption.NEWEST),
    ),
    createdAtEpochMs = createdAtEpochMs,
)

fun SavedSearch.toEntity(): SavedSearchEntity = SavedSearchEntity(
    id = id,
    title = title,
    query = filter.query,
    category = filter.category.name,
    transactionType = filter.transactionType.name,
    minPriceToman = filter.minPriceToman,
    maxPriceToman = filter.maxPriceToman,
    minAreaSqm = filter.minAreaSqm,
    maxAreaSqm = filter.maxAreaSqm,
    minBedrooms = filter.minBedrooms,
    neighborhood = filter.neighborhood,
    sortOption = filter.sortOption.name,
    createdAtEpochMs = createdAtEpochMs,
)
