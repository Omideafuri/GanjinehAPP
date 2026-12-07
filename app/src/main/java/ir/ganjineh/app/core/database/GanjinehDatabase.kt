package ir.ganjineh.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import ir.ganjineh.app.core.database.dao.FavoriteDao
import ir.ganjineh.app.core.database.dao.PropertyDao
import ir.ganjineh.app.core.database.dao.RecentlyViewedDao
import ir.ganjineh.app.core.database.dao.SavedSearchDao
import ir.ganjineh.app.core.database.entity.FavoriteEntity
import ir.ganjineh.app.core.database.entity.PropertyEntity
import ir.ganjineh.app.core.database.entity.RecentlyViewedEntity
import ir.ganjineh.app.core.database.entity.SavedSearchEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun fromStringList(value: List<String>): String = json.encodeToString(value)

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isBlank()) emptyList() else json.decodeFromString(value)
}

object GanjinehDatabaseMigrations {
    val ALL: Array<Migration> = emptyArray()
}

@Database(
    entities = [
        PropertyEntity::class,
        FavoriteEntity::class,
        RecentlyViewedEntity::class,
        SavedSearchEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(RoomTypeConverters::class)
abstract class GanjinehDatabase : RoomDatabase() {
    abstract fun propertyDao(): PropertyDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun recentlyViewedDao(): RecentlyViewedDao
    abstract fun savedSearchDao(): SavedSearchDao
}
