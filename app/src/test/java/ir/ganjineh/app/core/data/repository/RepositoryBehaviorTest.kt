package ir.ganjineh.app.core.data.repository

import ir.ganjineh.app.core.database.dao.FavoriteDao
import ir.ganjineh.app.core.database.dao.PropertyDao
import ir.ganjineh.app.core.database.dao.RecentlyViewedDao
import ir.ganjineh.app.core.database.dao.RecentlyViewedWithProperty
import ir.ganjineh.app.core.database.dao.SavedSearchDao
import ir.ganjineh.app.core.database.entity.FavoriteEntity
import ir.ganjineh.app.core.database.entity.PropertyEntity
import ir.ganjineh.app.core.database.entity.RecentlyViewedEntity
import ir.ganjineh.app.core.database.entity.SavedSearchEntity
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepositoryBehaviorTest {

    @Test
    fun `ensureSeeded populates sample properties and initial favorites once`() = runTest {
        val propertyDao = FakePropertyDao()
        val favoriteDao = FakeFavoriteDao(propertyDao)
        val repo = LocalPropertyRepository(propertyDao, favoriteDao)

        repo.ensureSeeded()
        val firstBatch = repo.observeProperties().first()
        assertTrue(firstBatch.isNotEmpty())
        assertTrue(firstBatch.all { it.isSampleData })
        assertTrue(favoriteDao.observeFavoriteIds().first().isNotEmpty())

        // Calling ensureSeeded again does not overwrite favorites
        favoriteDao.deleteByPropertyId("prop-2")
        repo.ensureSeeded()
        assertFalse(favoriteDao.isFavorite("prop-2"))
    }

    @Test
    fun `toggleFavorite adds and removes favorite persistently`() = runTest {
        val propertyDao = FakePropertyDao()
        val favoriteDao = FakeFavoriteDao(propertyDao)
        val propertyRepo = LocalPropertyRepository(propertyDao, favoriteDao)
        val favRepo = RoomFavoritesRepository(favoriteDao)

        propertyRepo.ensureSeeded()
        assertFalse(favRepo.observeFavoriteIds().first().contains("prop-1"))

        favRepo.toggleFavorite("prop-1")
        assertTrue(favRepo.observeFavoriteIds().first().contains("prop-1"))

        favRepo.toggleFavorite("prop-1")
        assertFalse(favRepo.observeFavoriteIds().first().contains("prop-1"))
    }

    @Test
    fun `recordView avoids duplicates and updates timestamp`() = runTest {
        val propertyDao = FakePropertyDao()
        val favoriteDao = FakeFavoriteDao(propertyDao)
        val rvDao = FakeRecentlyViewedDao(propertyDao)
        val propertyRepo = LocalPropertyRepository(propertyDao, favoriteDao)
        val rvRepo = RoomRecentlyViewedRepository(rvDao, favoriteDao)

        propertyRepo.ensureSeeded()
        rvRepo.recordView("prop-1", timestampMs = 100L)
        rvRepo.recordView("prop-2", timestampMs = 200L)
        rvRepo.recordView("prop-1", timestampMs = 300L)

        val history = rvRepo.observeRecentlyViewed().first()
        assertEquals(2, history.size)
        assertEquals("prop-1", history.first().property.id)
        assertEquals(300L, history.first().viewedAtEpochMs)
    }

    @Test
    fun `saved search saves, retrieves, and deletes filter combinations`() = runTest {
        val savedDao = FakeSavedSearchDao()
        val repo = RoomSavedSearchRepository(savedDao)

        val filter = PropertySearchFilter(
            query = "گلسار",
            category = PropertyCategory.APARTMENT,
            transactionType = TransactionType.SALE,
            maxPriceToman = 9_000_000_000L,
            minBedrooms = 2,
            sortOption = PropertySortOption.CHEAPEST,
        )

        val id = repo.saveSearch("آپارتمان گلسار", filter)
        val restored = repo.getSavedSearch(id)
        assertEquals("آپارتمان گلسار", restored?.title)
        assertEquals(filter, restored?.filter)

        repo.deleteSavedSearch(id)
        assertNull(repo.getSavedSearch(id))
    }
}

private class FakePropertyDao : PropertyDao {
    val store = MutableStateFlow<List<PropertyEntity>>(emptyList())

    override fun observeAll(): Flow<List<PropertyEntity>> =
        store.map { it.sortedByDescending { p -> p.publishedAtEpochMs } }

    override suspend fun getAll(): List<PropertyEntity> = store.value

    override suspend fun getById(id: String): PropertyEntity? = store.value.firstOrNull { it.id == id }

    override suspend fun count(): Int = store.value.size

    override suspend fun upsertAll(properties: List<PropertyEntity>) {
        val map = store.value.associateBy { it.id }.toMutableMap()
        properties.forEach { map[it.id] = it }
        store.value = map.values.toList()
    }
}

private class FakeFavoriteDao(private val propertyDao: FakePropertyDao) : FavoriteDao {
    private val favs = MutableStateFlow<Map<String, FavoriteEntity>>(emptyMap())

    override fun observeFavoriteIds(): Flow<List<String>> = favs.map { it.keys.toList() }

    override fun observeFavoriteProperties(): Flow<List<PropertyEntity>> =
        favs.map { map ->
            map.values
                .sortedByDescending { it.savedAtEpochMs }
                .mapNotNull { fav -> propertyDao.getById(fav.propertyId) }
        }

    override suspend fun isFavorite(propertyId: String): Boolean = favs.value.containsKey(propertyId)

    override suspend fun upsert(favorite: FavoriteEntity) {
        favs.value = favs.value + (favorite.propertyId to favorite)
    }

    override suspend fun deleteByPropertyId(propertyId: String) {
        favs.value = favs.value - propertyId
    }
}

private class FakeRecentlyViewedDao(private val propertyDao: FakePropertyDao) : RecentlyViewedDao {
    private val entries = MutableStateFlow<Map<String, RecentlyViewedEntity>>(emptyMap())

    override fun observeRecentlyViewed(limit: Int): Flow<List<RecentlyViewedWithProperty>> =
        entries.map { map ->
            map.values
                .sortedByDescending { it.viewedAtEpochMs }
                .take(limit)
                .mapNotNull { rv ->
                    propertyDao.getById(rv.propertyId)?.let { prop ->
                        RecentlyViewedWithProperty(property = prop, viewedAtEpochMs = rv.viewedAtEpochMs)
                    }
                }
        }

    override suspend fun upsert(entry: RecentlyViewedEntity) {
        entries.value = entries.value + (entry.propertyId to entry)
    }

    override suspend fun clearAll() {
        entries.value = emptyMap()
    }
}

private class FakeSavedSearchDao : SavedSearchDao {
    private var nextId = 1L
    private val entries = MutableStateFlow<List<SavedSearchEntity>>(emptyList())

    override fun observeAll(): Flow<List<SavedSearchEntity>> =
        entries.map { it.sortedByDescending { s -> s.createdAtEpochMs } }

    override suspend fun getById(id: Long): SavedSearchEntity? = entries.value.firstOrNull { it.id == id }

    override suspend fun insert(entity: SavedSearchEntity): Long {
        val assignedId = if (entity.id == 0L) nextId++ else entity.id
        val saved = entity.copy(id = assignedId)
        entries.value = entries.value.filterNot { it.id == assignedId } + saved
        return assignedId
    }

    override suspend fun deleteById(id: Long) {
        entries.value = entries.value.filterNot { it.id == id }
    }
}
