package ir.ganjineh.app.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "properties",
    indices = [
        Index(value = ["category"]),
        Index(value = ["transactionType"]),
        Index(value = ["neighborhood"]),
        Index(value = ["priceToman"]),
        Index(value = ["areaSqm"]),
        Index(value = ["publishedAtEpochMs"]),
    ],
)
data class PropertyEntity(
    @PrimaryKey val id: String,
    val source: String,
    val externalId: String?,
    val title: String,
    val description: String,
    val category: String,
    val transactionType: String,
    val priceToman: Long,
    val depositToman: Long?,
    val rentToman: Long?,
    val areaSqm: Int,
    val bedrooms: Int,
    val constructionYear: Int?,
    val neighborhood: String,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val isApproximateLocation: Boolean,
    val imageUrls: List<String>,
    val features: List<String>,
    val relativeDateLabel: String,
    val publishedAtEpochMs: Long,
    val isSampleData: Boolean,
    val verificationStatus: String,
    val isComparable: Boolean,
)

@Entity(
    tableName = "favorites",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["propertyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["savedAtEpochMs"]),
    ],
)
data class FavoriteEntity(
    @PrimaryKey val propertyId: String,
    val savedAtEpochMs: Long,
)

@Entity(
    tableName = "recently_viewed",
    foreignKeys = [
        ForeignKey(
            entity = PropertyEntity::class,
            parentColumns = ["id"],
            childColumns = ["propertyId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["viewedAtEpochMs"]),
    ],
)
data class RecentlyViewedEntity(
    @PrimaryKey val propertyId: String,
    val viewedAtEpochMs: Long,
)

@Entity(
    tableName = "saved_searches",
    indices = [
        Index(value = ["createdAtEpochMs"]),
    ],
)
data class SavedSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val query: String,
    val category: String,
    val transactionType: String,
    val minPriceToman: Long?,
    val maxPriceToman: Long?,
    val minAreaSqm: Int?,
    val maxAreaSqm: Int?,
    val minBedrooms: Int?,
    val neighborhood: String?,
    val sortOption: String,
    val createdAtEpochMs: Long,
)
