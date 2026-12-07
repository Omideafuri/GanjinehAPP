package ir.ganjineh.app.core.network

import kotlinx.serialization.Serializable

@Serializable
data class RegisterRequestDto(
    val identifier: String,
    val password: String,
    val displayName: String,
)

@Serializable
data class LoginRequestDto(
    val identifier: String,
    val password: String,
)

@Serializable
data class RefreshRequestDto(
    val refreshToken: String,
)

@Serializable
data class AuthUserDto(
    val id: String,
    val identifier: String,
    val identifierType: String,
    val displayName: String,
    val contactPhone: String? = null,
    val createdAt: String,
)

@Serializable
data class AuthSessionDto(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: String,
    val user: AuthUserDto,
)

@Serializable
data class UpdateProfileRequestDto(
    val displayName: String? = null,
    val contactPhone: String? = null,
)

@Serializable
data class AddFavoriteRequestDto(
    val propertyId: String,
)

@Serializable
data class RemoteFavoritesDto(
    val items: List<PropertyRemoteDto> = emptyList(),
    val missingPropertyIds: List<String> = emptyList(),
)

@Serializable
data class SavedSearchFiltersDto(
    val query: String? = null,
    val category: String? = null,
    val transactionType: String? = null,
    val minPrice: Long? = null,
    val maxPrice: Long? = null,
    val minArea: Int? = null,
    val maxArea: Int? = null,
    val minBedrooms: Int? = null,
    val neighborhood: String? = null,
    val sort: String? = null,
)

@Serializable
data class CreateSavedSearchRequestDto(
    val title: String,
    val originalQuery: String? = null,
    val filters: SavedSearchFiltersDto,
    val frequency: String = "instant",
)

@Serializable
data class UpdateSavedSearchRequestDto(
    val title: String? = null,
    val isEnabled: Boolean? = null,
    val frequency: String? = null,
)

@Serializable
data class RemoteSavedSearchDto(
    val id: String,
    val title: String,
    val originalQuery: String? = null,
    val filters: SavedSearchFiltersDto,
    val isEnabled: Boolean = true,
    val frequency: String = "instant",
    val lastEvaluatedAt: String? = null,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class GuestMigrateRequestDto(
    val favoritePropertyIds: List<String>,
    val savedSearches: List<CreateSavedSearchRequestDto>,
)

@Serializable
data class GuestMigrateResponseDto(
    val favoritesMigrated: Int,
    val savedSearchesMigrated: Int,
)

@Serializable
data class RegisterDeviceRequestDto(
    val fcmToken: String,
    val platform: String = "android",
)

@Serializable
data class RegisterDeviceResponseDto(
    val deviceId: String,
    val registered: Boolean,
)

@Serializable
data class NotificationPreferencesDto(
    val newMatchesEnabled: Boolean = true,
    val priceDropsEnabled: Boolean = true,
    val statusUpdatesEnabled: Boolean = true,
    val generalEnabled: Boolean = true,
    val frequency: String = "instant",
    val quietHoursEnabled: Boolean = false,
    val quietStartHhmm: String = "23:00",
    val quietEndHhmm: String = "08:00",
    val timezone: String = "Asia/Tehran",
    val updatedAt: String = "",
)

@Serializable
data class NotificationItemDto(
    val id: String,
    val propertyId: String? = null,
    val savedSearchId: String? = null,
    val eventType: String,
    val title: String,
    val body: String,
    val isRead: Boolean = false,
    val deliveryStatus: String = "created",
    val createdAt: String,
    val readAt: String? = null,
)

@Serializable
data class NotificationsListDto(
    val items: List<NotificationItemDto> = emptyList(),
    val unreadCount: Int = 0,
    val hasMore: Boolean = false,
)
