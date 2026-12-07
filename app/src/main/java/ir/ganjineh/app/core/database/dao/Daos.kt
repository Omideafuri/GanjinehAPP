package ir.ganjineh.app.core.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ir.ganjineh.app.core.database.entity.FavoriteEntity
import ir.ganjineh.app.core.database.entity.PropertyEntity
import ir.ganjineh.app.core.database.entity.RecentlyViewedEntity
import ir.ganjineh.app.core.database.entity.SavedSearchEntity
import kotlinx.coroutines.flow.Flow

data class RecentlyViewedWithProperty(
    @Embedded val property: PropertyEntity,
    val viewedAtEpochMs: Long,
)

@Dao
interface PropertyDao {
    @Query("SELECT * FROM properties ORDER BY publishedAtEpochMs DESC")
    fun observeAll(): Flow<List<PropertyEntity>>

    @Query("SELECT * FROM properties ORDER BY publishedAtEpochMs DESC")
    suspend fun getAll(): List<PropertyEntity>

    @Query("SELECT * FROM properties WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PropertyEntity?

    @Query("SELECT COUNT(*) FROM properties")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(properties: List<PropertyEntity>)
}

@Dao
interface FavoriteDao {
    @Query("SELECT propertyId FROM favorites")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query(
        """
        SELECT p.* FROM properties p
        INNER JOIN favorites f ON p.id = f.propertyId
        ORDER BY f.savedAtEpochMs DESC
        """,
    )
    fun observeFavoriteProperties(): Flow<List<PropertyEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE propertyId = :propertyId)")
    suspend fun isFavorite(propertyId: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE propertyId = :propertyId")
    suspend fun deleteByPropertyId(propertyId: String)
}

@Dao
interface RecentlyViewedDao {
    @Query(
        """
        SELECT p.*, rv.viewedAtEpochMs AS viewedAtEpochMs
        FROM properties p
        INNER JOIN recently_viewed rv ON p.id = rv.propertyId
        ORDER BY rv.viewedAtEpochMs DESC
        LIMIT :limit
        """,
    )
    fun observeRecentlyViewed(limit: Int = 20): Flow<List<RecentlyViewedWithProperty>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: RecentlyViewedEntity)

    @Query("DELETE FROM recently_viewed")
    suspend fun clearAll()
}

@Dao
interface SavedSearchDao {
    @Query("SELECT * FROM saved_searches ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<SavedSearchEntity>>

    @Query("SELECT * FROM saved_searches WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SavedSearchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SavedSearchEntity): Long

    @Query("DELETE FROM saved_searches WHERE id = :id")
    suspend fun deleteById(id: Long)
}
