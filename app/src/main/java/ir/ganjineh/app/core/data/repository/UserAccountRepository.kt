package ir.ganjineh.app.core.data.repository

import ir.ganjineh.app.core.database.dao.FavoriteDao
import ir.ganjineh.app.core.database.entity.FavoriteEntity
import ir.ganjineh.app.core.datastore.AuthSessionState
import ir.ganjineh.app.core.datastore.SessionDataStore
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.TransactionType
import ir.ganjineh.app.core.network.AddFavoriteRequestDto
import ir.ganjineh.app.core.network.ApiResponse
import ir.ganjineh.app.core.network.AuthSessionDto
import ir.ganjineh.app.core.network.CreateSavedSearchRequestDto
import ir.ganjineh.app.core.network.GanjinehApiService
import ir.ganjineh.app.core.network.GuestMigrateRequestDto
import ir.ganjineh.app.core.network.LoginRequestDto
import ir.ganjineh.app.core.network.NotificationItemDto
import ir.ganjineh.app.core.network.NotificationPreferencesDto
import ir.ganjineh.app.core.network.NotificationsListDto
import ir.ganjineh.app.core.network.RegisterDeviceRequestDto
import ir.ganjineh.app.core.network.RegisterRequestDto
import ir.ganjineh.app.core.network.RemoteSavedSearchDto
import ir.ganjineh.app.core.network.SavedSearchFiltersDto
import ir.ganjineh.app.core.network.UpdateProfileRequestDto
import ir.ganjineh.app.core.network.UpdateSavedSearchRequestDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

interface UserAccountRepository {
    val sessionState: Flow<AuthSessionState>
    val notifications: StateFlow<List<NotificationItemDto>>
    val unreadNotificationCount: StateFlow<Int>
    val remoteSavedSearches: StateFlow<List<RemoteSavedSearchDto>>
    val notificationPreferences: StateFlow<NotificationPreferencesDto>

    suspend fun register(identifier: String, password: String, displayName: String): Result<AuthSessionState>
    suspend fun login(identifier: String, password: String): Result<AuthSessionState>
    suspend fun logout(): Result<Unit>
    suspend fun updateProfile(displayName: String, contactPhone: String?): Result<AuthSessionState>
    suspend fun deleteAccount(): Result<Unit>
    suspend fun syncAccountData(): Result<Unit>

    suspend fun refreshNotifications(page: Int = 1, limit: Int = 30): Result<NotificationsListDto>
    suspend fun markNotificationRead(notificationId: String): Result<Unit>
    suspend fun markAllNotificationsRead(): Result<Unit>
    suspend fun deleteNotification(notificationId: String): Result<Unit>

    suspend fun fetchNotificationPreferences(): Result<NotificationPreferencesDto>
    suspend fun updateNotificationPreferences(prefs: NotificationPreferencesDto): Result<NotificationPreferencesDto>

    suspend fun createRemoteSavedSearch(
        title: String,
        originalQuery: String?,
        filter: PropertySearchFilter,
        frequency: String = "instant",
    ): Result<RemoteSavedSearchDto>

    suspend fun updateRemoteSavedSearch(
        id: String,
        isEnabled: Boolean? = null,
        frequency: String? = null,
        title: String? = null,
    ): Result<RemoteSavedSearchDto>

    suspend fun deleteRemoteSavedSearch(id: String): Result<Unit>

    suspend fun toggleAndSyncFavorite(propertyId: String)
    suspend fun syncFavoriteAdd(propertyId: String)
    suspend fun syncFavoriteRemove(propertyId: String)
    suspend fun registerDeviceToken(fcmToken: String): Result<Unit>
}

@Singleton
class RemoteUserAccountRepository @Inject constructor(
    private val apiService: GanjinehApiService,
    private val sessionDataStore: SessionDataStore,
    private val favoritesRepository: FavoritesRepository,
    private val favoriteDao: FavoriteDao,
    private val savedSearchRepository: SavedSearchRepository,
) : UserAccountRepository {

    override val sessionState: Flow<AuthSessionState> = sessionDataStore.sessionFlow

    private val _notifications = MutableStateFlow<List<NotificationItemDto>>(emptyList())
    override val notifications: StateFlow<List<NotificationItemDto>> = _notifications.asStateFlow()

    private val _unreadNotificationCount = MutableStateFlow(0)
    override val unreadNotificationCount: StateFlow<Int> = _unreadNotificationCount.asStateFlow()

    private val _remoteSavedSearches = MutableStateFlow<List<RemoteSavedSearchDto>>(emptyList())
    override val remoteSavedSearches: StateFlow<List<RemoteSavedSearchDto>> = _remoteSavedSearches.asStateFlow()

    private val _notificationPreferences = MutableStateFlow(NotificationPreferencesDto())
    override val notificationPreferences: StateFlow<NotificationPreferencesDto> = _notificationPreferences.asStateFlow()

    private var pendingFcmToken: String? = null

    override suspend fun register(
        identifier: String,
        password: String,
        displayName: String,
    ): Result<AuthSessionState> = runCatching {
        val response = apiService.register(
            RegisterRequestDto(
                identifier = identifier.trim(),
                password = password,
                displayName = displayName.trim(),
            ),
        )
        val session = unwrap(response)
        persistAndBootstrapSession(session)
    }

    override suspend fun login(
        identifier: String,
        password: String,
    ): Result<AuthSessionState> = runCatching {
        val response = apiService.login(
            LoginRequestDto(
                identifier = identifier.trim(),
                password = password,
            ),
        )
        val session = unwrap(response)
        persistAndBootstrapSession(session)
    }

    private suspend fun persistAndBootstrapSession(session: AuthSessionDto): AuthSessionState {
        sessionDataStore.saveSession(
            accessToken = session.accessToken,
            refreshToken = session.refreshToken,
            userId = session.user.id,
            identifier = session.user.identifier,
            displayName = session.user.displayName,
            contactPhone = session.user.contactPhone,
        )
        val bearer = "Bearer ${session.accessToken}"
        migrateGuestDataInternal(bearer)
        pendingFcmToken?.let { token ->
            runCatching {
                apiService.registerDevice(bearer, RegisterDeviceRequestDto(fcmToken = token))
            }
        }
        runCatching { syncAccountDataInternal(bearer) }
        return sessionDataStore.sessionFlow.first()
    }

    private suspend fun migrateGuestDataInternal(bearer: String) {
        val localFavoriteIds = favoritesRepository.observeFavoriteIds().first().toList()
        val localSavedSearches = savedSearchRepository.observeSavedSearches().first()
        if (localFavoriteIds.isEmpty() && localSavedSearches.isEmpty()) return

        val request = GuestMigrateRequestDto(
            favoritePropertyIds = localFavoriteIds,
            savedSearches = localSavedSearches.map { saved ->
                CreateSavedSearchRequestDto(
                    title = saved.title,
                    originalQuery = saved.filter.query.ifBlank { null },
                    filters = saved.filter.toFiltersDto(),
                    frequency = "instant",
                )
            },
        )
        runCatching { apiService.migrateGuestData(bearer, request) }
    }

    override suspend fun logout(): Result<Unit> = runCatching {
        val current = sessionDataStore.sessionFlow.first()
        if (!current.accessToken.isNullOrBlank()) {
            runCatching { apiService.logout("Bearer ${current.accessToken}") }
        }
        sessionDataStore.clearSession()
        _notifications.value = emptyList()
        _unreadNotificationCount.value = 0
        _remoteSavedSearches.value = emptyList()
        _notificationPreferences.value = NotificationPreferencesDto()
    }

    override suspend fun updateProfile(
        displayName: String,
        contactPhone: String?,
    ): Result<AuthSessionState> = runCatching {
        val bearer = requireBearer()
        val updatedUser = unwrap(
            apiService.updateProfile(
                bearer = bearer,
                request = UpdateProfileRequestDto(
                    displayName = displayName.trim(),
                    contactPhone = contactPhone?.trim()?.ifBlank { null },
                ),
            ),
        )
        sessionDataStore.updateProfileFields(
            displayName = updatedUser.displayName,
            contactPhone = updatedUser.contactPhone,
        )
        sessionDataStore.sessionFlow.first()
    }

    override suspend fun deleteAccount(): Result<Unit> = runCatching {
        val bearer = requireBearer()
        unwrap(apiService.deleteProfile(bearer))
        sessionDataStore.clearSession()
        _notifications.value = emptyList()
        _unreadNotificationCount.value = 0
        _remoteSavedSearches.value = emptyList()
        _notificationPreferences.value = NotificationPreferencesDto()
    }

    override suspend fun syncAccountData(): Result<Unit> = runCatching {
        sessionDataStore.ensureMigrated()
        val bearer = requireBearer()
        syncAccountDataInternal(bearer)
    }

    private suspend fun syncAccountDataInternal(bearer: String) {
        val remoteFavorites = unwrap(apiService.getRemoteFavorites(bearer))
        val now = System.currentTimeMillis()
        remoteFavorites.items.forEach { prop ->
            favoriteDao.upsert(FavoriteEntity(propertyId = prop.id, savedAtEpochMs = now))
        }
        val remoteSearches = unwrap(apiService.getRemoteSavedSearches(bearer))
        _remoteSavedSearches.value = remoteSearches

        val prefs = unwrap(apiService.getNotificationPreferences(bearer))
        _notificationPreferences.value = prefs

        val notifs = unwrap(apiService.getNotifications(bearer, page = 1, limit = 30))
        _notifications.value = notifs.items
        _unreadNotificationCount.value = notifs.unreadCount
    }

    override suspend fun refreshNotifications(page: Int, limit: Int): Result<NotificationsListDto> = runCatching {
        val bearer = requireBearer()
        val result = unwrap(apiService.getNotifications(bearer, page = page, limit = limit))
        _notifications.value = result.items
        _unreadNotificationCount.value = result.unreadCount
        result
    }

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> = runCatching {
        val bearer = requireBearer()
        unwrap(apiService.markNotificationRead(bearer, notificationId))
        _notifications.value = _notifications.value.map { item ->
            if (item.id == notificationId) item.copy(isRead = true) else item
        }
        _unreadNotificationCount.value = _notifications.value.count { !it.isRead }
    }

    override suspend fun markAllNotificationsRead(): Result<Unit> = runCatching {
        val bearer = requireBearer()
        unwrap(apiService.markAllNotificationsRead(bearer))
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
        _unreadNotificationCount.value = 0
    }

    override suspend fun deleteNotification(notificationId: String): Result<Unit> = runCatching {
        val bearer = requireBearer()
        unwrap(apiService.deleteNotification(bearer, notificationId))
        _notifications.value = _notifications.value.filterNot { it.id == notificationId }
        _unreadNotificationCount.value = _notifications.value.count { !it.isRead }
    }

    override suspend fun fetchNotificationPreferences(): Result<NotificationPreferencesDto> = runCatching {
        val bearer = requireBearer()
        val prefs = unwrap(apiService.getNotificationPreferences(bearer))
        _notificationPreferences.value = prefs
        prefs
    }

    override suspend fun updateNotificationPreferences(
        prefs: NotificationPreferencesDto,
    ): Result<NotificationPreferencesDto> = runCatching {
        val bearer = requireBearer()
        val updated = unwrap(apiService.updateNotificationPreferences(bearer, prefs))
        _notificationPreferences.value = updated
        updated
    }

    override suspend fun createRemoteSavedSearch(
        title: String,
        originalQuery: String?,
        filter: PropertySearchFilter,
        frequency: String,
    ): Result<RemoteSavedSearchDto> = runCatching {
        val bearer = requireBearer()
        val payload = unwrap(
            apiService.createRemoteSavedSearch(
                bearer = bearer,
                request = CreateSavedSearchRequestDto(
                    title = title,
                    originalQuery = originalQuery,
                    filters = filter.toFiltersDto(),
                    frequency = frequency,
                ),
            ),
        )
        val created = payload["savedSearch"]
            ?: payload.values.firstOrNull()
            ?: throw IllegalStateException("پاسخ نامعتبر از سرور")
        _remoteSavedSearches.value = listOf(created) + _remoteSavedSearches.value.filterNot { it.id == created.id }
        created
    }

    override suspend fun updateRemoteSavedSearch(
        id: String,
        isEnabled: Boolean?,
        frequency: String?,
        title: String?,
    ): Result<RemoteSavedSearchDto> = runCatching {
        val bearer = requireBearer()
        val updated = unwrap(
            apiService.updateRemoteSavedSearch(
                bearer = bearer,
                id = id,
                request = UpdateSavedSearchRequestDto(
                    title = title,
                    isEnabled = isEnabled,
                    frequency = frequency,
                ),
            ),
        )
        _remoteSavedSearches.value = _remoteSavedSearches.value.map {
            if (it.id == id) updated else it
        }
        updated
    }

    override suspend fun deleteRemoteSavedSearch(id: String): Result<Unit> = runCatching {
        val bearer = requireBearer()
        unwrap(apiService.deleteRemoteSavedSearch(bearer, id))
        _remoteSavedSearches.value = _remoteSavedSearches.value.filterNot { it.id == id }
    }

    override suspend fun toggleAndSyncFavorite(propertyId: String) {
        val wasFavorite = propertyId in favoritesRepository.observeFavoriteIds().first()
        favoritesRepository.toggleFavorite(propertyId)
        if (wasFavorite) {
            syncFavoriteRemove(propertyId)
        } else {
            syncFavoriteAdd(propertyId)
        }
    }

    override suspend fun syncFavoriteAdd(propertyId: String) {
        val current = sessionDataStore.getCurrentSession()
        if (!current.isAuthenticated || current.accessToken.isNullOrBlank()) return
        runCatching {
            apiService.addRemoteFavorite("Bearer ${current.accessToken}", AddFavoriteRequestDto(propertyId))
        }
    }

    override suspend fun syncFavoriteRemove(propertyId: String) {
        val current = sessionDataStore.getCurrentSession()
        if (!current.isAuthenticated || current.accessToken.isNullOrBlank()) return
        runCatching {
            apiService.removeRemoteFavorite("Bearer ${current.accessToken}", propertyId)
        }
    }

    override suspend fun registerDeviceToken(fcmToken: String): Result<Unit> = runCatching {
        pendingFcmToken = fcmToken
        val current = sessionDataStore.sessionFlow.first()
        if (current.isAuthenticated && !current.accessToken.isNullOrBlank()) {
            unwrap(
                apiService.registerDevice(
                    bearer = "Bearer ${current.accessToken}",
                    request = RegisterDeviceRequestDto(fcmToken = fcmToken),
                ),
            )
        }
    }

    private suspend fun requireBearer(): String {
        val current = sessionDataStore.getCurrentSession()
        val token = current.accessToken
        if (!current.isAuthenticated || token.isNullOrBlank()) {
            throw IllegalStateException("برای این عملیات ابتدا وارد حساب کاربری خود شوید.")
        }
        return "Bearer $token"
    }

    private fun <T> unwrap(response: ApiResponse<T>): T {
        if (response.ok && response.data != null) {
            return response.data
        }
        val msg = response.error?.message ?: "خطا در ارتباط با سرور گنجینه"
        throw IllegalStateException(msg)
    }
}

fun PropertySearchFilter.toFiltersDto(): SavedSearchFiltersDto = SavedSearchFiltersDto(
    query = query.ifBlank { null },
    category = category.takeIf { it != PropertyCategory.ALL }?.name,
    transactionType = transactionType.takeIf { it != TransactionType.ALL }?.name,
    minPrice = minPriceToman,
    maxPrice = maxPriceToman,
    minArea = minAreaSqm,
    maxArea = maxAreaSqm,
    minBedrooms = minBedrooms,
    neighborhood = neighborhood?.ifBlank { null },
    sort = when (sortOption) {
        PropertySortOption.NEWEST -> "newest"
        PropertySortOption.CHEAPEST -> "cheapest"
        PropertySortOption.MOST_EXPENSIVE -> "most_expensive"
        PropertySortOption.LARGEST_AREA -> "largest_area"
    },
)

fun SavedSearchFiltersDto.toPropertySearchFilter(): PropertySearchFilter = PropertySearchFilter(
    query = query.orEmpty(),
    category = category?.let { name -> PropertyCategory.entries.firstOrNull { it.name == name } }
        ?: PropertyCategory.ALL,
    transactionType = transactionType?.let { name -> TransactionType.entries.firstOrNull { it.name == name } }
        ?: TransactionType.ALL,
    minPriceToman = minPrice,
    maxPriceToman = maxPrice,
    minAreaSqm = minArea,
    maxAreaSqm = maxArea,
    minBedrooms = minBedrooms,
    neighborhood = neighborhood,
    sortOption = when (sort) {
        "cheapest" -> PropertySortOption.CHEAPEST
        "most_expensive" -> PropertySortOption.MOST_EXPENSIVE
        "largest_area" -> PropertySortOption.LARGEST_AREA
        else -> PropertySortOption.NEWEST
    },
)
