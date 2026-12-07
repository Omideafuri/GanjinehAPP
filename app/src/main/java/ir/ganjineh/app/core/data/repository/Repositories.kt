package ir.ganjineh.app.core.data.repository

import ir.ganjineh.app.core.data.DevSampleDataSource
import ir.ganjineh.app.core.data.mapper.toDomain
import ir.ganjineh.app.core.data.mapper.toEntity
import ir.ganjineh.app.core.database.dao.FavoriteDao
import ir.ganjineh.app.core.database.dao.PropertyDao
import ir.ganjineh.app.core.database.dao.RecentlyViewedDao
import ir.ganjineh.app.core.database.dao.SavedSearchDao
import ir.ganjineh.app.core.database.entity.FavoriteEntity
import ir.ganjineh.app.core.database.entity.RecentlyViewedEntity
import ir.ganjineh.app.core.datastore.UserPreferencesDataStore
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.RecentlyViewedProperty
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.UserPreferences
import ir.ganjineh.app.core.network.RemotePropertyDataSource
import ir.ganjineh.app.core.network.toDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

interface PropertyRepository {
    suspend fun ensureSeeded()
    suspend fun syncFromRemote(page: Int = 1, limit: Int = 20): Result<Boolean>
    fun observeProperties(): Flow<List<Property>>
    fun observeFilteredProperties(filter: PropertySearchFilter): Flow<List<Property>>
    suspend fun getPropertyById(id: String): Property?
}

interface FavoritesRepository {
    fun observeFavoriteIds(): Flow<Set<String>>
    fun observeFavoriteProperties(): Flow<List<Property>>
    suspend fun toggleFavorite(propertyId: String)
}

interface RecentlyViewedRepository {
    fun observeRecentlyViewed(limit: Int = 20): Flow<List<RecentlyViewedProperty>>
    suspend fun recordView(propertyId: String, timestampMs: Long = System.currentTimeMillis())
    suspend fun clearHistory()
}

interface SavedSearchRepository {
    fun observeSavedSearches(): Flow<List<SavedSearch>>
    suspend fun saveSearch(title: String, filter: PropertySearchFilter): Long
    suspend fun getSavedSearch(id: Long): SavedSearch?
    suspend fun deleteSavedSearch(id: Long)
}

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    val lastSearchQuery: Flow<String>
    suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    )
    suspend fun updateDisplayPreferences(
        usePersianNumerals: Boolean,
        compactCards: Boolean,
    )
    suspend fun updateLastSearchQuery(query: String)
}

@Singleton
class LocalPropertyRepository @Inject constructor(
    private val propertyDao: PropertyDao,
    private val favoriteDao: FavoriteDao,
    private val remoteDataSource: RemotePropertyDataSource? = null,
) : PropertyRepository {

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    override suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            if (propertyDao.count() == 0) {
                val now = System.currentTimeMillis()
                val entities = DevSampleDataSource.sampleProperties(now).map { it.toEntity() }
                propertyDao.upsertAll(entities)
                DevSampleDataSource.initialFavoriteIds.forEachIndexed { index, id ->
                    favoriteDao.upsert(FavoriteEntity(propertyId = id, savedAtEpochMs = now - index * 1000L))
                }
            }
            seeded = true
        }
    }

    override suspend fun syncFromRemote(page: Int, limit: Int): Result<Boolean> {
        val remote = remoteDataSource ?: return Result.failure(IllegalStateException("Remote source unavailable"))
        return remote.fetchProperties(page = page, limit = limit).map { paginated ->
            if (paginated.items.isNotEmpty()) {
                val entities = paginated.items.map { it.toDomain().toEntity() }
                propertyDao.upsertAll(entities)
            }
            paginated.hasMore
        }
    }

    override fun observeProperties(): Flow<List<Property>> =
        combine(
            propertyDao.observeAll(),
            favoriteDao.observeFavoriteIds(),
        ) { properties, favoriteIds ->
            val favSet = favoriteIds.toSet()
            properties.map { it.toDomain(isFavorite = it.id in favSet) }
        }

    override fun observeFilteredProperties(filter: PropertySearchFilter): Flow<List<Property>> =
        observeProperties().map { list ->
            PropertyFilterEngine.filterAndSort(list, filter)
        }

    override suspend fun getPropertyById(id: String): Property? {
        val entity = propertyDao.getById(id) ?: return null
        val isFav = favoriteDao.isFavorite(id)
        return entity.toDomain(isFavorite = isFav)
    }
}

@Singleton
class RoomFavoritesRepository @Inject constructor(
    private val favoriteDao: FavoriteDao,
) : FavoritesRepository {

    override fun observeFavoriteIds(): Flow<Set<String>> =
        favoriteDao.observeFavoriteIds().map { it.toSet() }

    override fun observeFavoriteProperties(): Flow<List<Property>> =
        favoriteDao.observeFavoriteProperties().map { entities ->
            entities.map { it.toDomain(isFavorite = true) }
        }

    override suspend fun toggleFavorite(propertyId: String) {
        if (favoriteDao.isFavorite(propertyId)) {
            favoriteDao.deleteByPropertyId(propertyId)
        } else {
            favoriteDao.upsert(
                FavoriteEntity(
                    propertyId = propertyId,
                    savedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }
}

@Singleton
class RoomRecentlyViewedRepository @Inject constructor(
    private val recentlyViewedDao: RecentlyViewedDao,
    private val favoriteDao: FavoriteDao,
) : RecentlyViewedRepository {

    override fun observeRecentlyViewed(limit: Int): Flow<List<RecentlyViewedProperty>> =
        combine(
            recentlyViewedDao.observeRecentlyViewed(limit),
            favoriteDao.observeFavoriteIds(),
        ) { entries, favoriteIds ->
            val favSet = favoriteIds.toSet()
            entries.map { row ->
                RecentlyViewedProperty(
                    property = row.property.toDomain(isFavorite = row.property.id in favSet),
                    viewedAtEpochMs = row.viewedAtEpochMs,
                )
            }
        }

    override suspend fun recordView(propertyId: String, timestampMs: Long) {
        recentlyViewedDao.upsert(
            RecentlyViewedEntity(
                propertyId = propertyId,
                viewedAtEpochMs = timestampMs,
            ),
        )
    }

    override suspend fun clearHistory() {
        recentlyViewedDao.clearAll()
    }
}

@Singleton
class RoomSavedSearchRepository @Inject constructor(
    private val savedSearchDao: SavedSearchDao,
) : SavedSearchRepository {

    override fun observeSavedSearches(): Flow<List<SavedSearch>> =
        savedSearchDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun saveSearch(title: String, filter: PropertySearchFilter): Long {
        val search = SavedSearch(
            title = title,
            filter = filter,
            createdAtEpochMs = System.currentTimeMillis(),
        )
        return savedSearchDao.insert(search.toEntity())
    }

    override suspend fun getSavedSearch(id: Long): SavedSearch? =
        savedSearchDao.getById(id)?.toDomain()

    override suspend fun deleteSavedSearch(id: Long) {
        savedSearchDao.deleteById(id)
    }
}

@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: UserPreferencesDataStore,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = dataStore.preferencesFlow
    override val lastSearchQuery: Flow<String> = dataStore.lastSearchQueryFlow

    override suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    ) {
        dataStore.updateNotificationPreferences(
            notificationsEnabled = notificationsEnabled,
            priceDropAlertsEnabled = priceDropAlertsEnabled,
            savedSearchAlertsEnabled = savedSearchAlertsEnabled,
        )
    }

    override suspend fun updateDisplayPreferences(
        usePersianNumerals: Boolean,
        compactCards: Boolean,
    ) {
        dataStore.updateDisplayPreferences(
            usePersianNumerals = usePersianNumerals,
            compactCards = compactCards,
        )
    }

    override suspend fun updateLastSearchQuery(query: String) {
        dataStore.updateLastSearchQuery(query)
    }
}
