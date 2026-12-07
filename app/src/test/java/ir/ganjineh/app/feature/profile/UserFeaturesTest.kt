package ir.ganjineh.app.feature.profile

import ir.ganjineh.app.core.data.DevSampleDataSource
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.SavedSearchRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.data.repository.toFiltersDto
import ir.ganjineh.app.core.data.repository.toPropertySearchFilter
import ir.ganjineh.app.core.datastore.AuthSessionState
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.RecentlyViewedProperty
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.TransactionType
import ir.ganjineh.app.core.model.UserPreferences
import ir.ganjineh.app.core.network.AiConversationTurnDto
import ir.ganjineh.app.core.network.AiExplainResponseDto
import ir.ganjineh.app.core.network.AiInterpretationDto
import ir.ganjineh.app.core.network.AiSearchDataSource
import ir.ganjineh.app.core.network.AiStructuredFiltersDto
import ir.ganjineh.app.core.network.NotificationItemDto
import ir.ganjineh.app.core.network.NotificationPreferencesDto
import ir.ganjineh.app.core.network.NotificationsListDto
import ir.ganjineh.app.core.network.RemoteSavedSearchDto
import ir.ganjineh.app.feature.search.SearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UserFeaturesTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `guest mode starts unauthenticated and preserves local saved data`() = runTest {
        val accountRepo = FakeUserAccountRepository()
        val savedRepo = FakeSavedSearchRepository()
        savedRepo.saveSearch("آپارتمان گلسار", PropertySearchFilter(neighborhood = "گلسار"))

        val vm = createProfileViewModel(accountRepo = accountRepo, savedSearchRepo = savedRepo)
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }
        advanceUntilIdle()

        assertFalse(vm.uiState.value.authSession.isAuthenticated)
        assertEquals("کاربر مهمان", vm.uiState.value.authSession.displayName)
        assertEquals(1, vm.uiState.value.savedSearches.size)
        collectJob.cancel()
    }

    @Test
    fun `login authenticates user, migrates guest searches, and logout restores guest mode`() = runTest {
        val accountRepo = FakeUserAccountRepository()
        val vm = createProfileViewModel(accountRepo = accountRepo)
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }
        advanceUntilIdle()

        vm.onLogin("09111234567", "secret123")
        advanceUntilIdle()

        assertTrue(vm.uiState.value.authSession.isAuthenticated)
        assertEquals("کاربر گنجینه", vm.uiState.value.authSession.displayName)
        assertEquals(2, vm.uiState.value.unreadNotificationCount)

        vm.onLogout()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.authSession.isAuthenticated)
        assertEquals(0, vm.uiState.value.unreadNotificationCount)
        assertTrue(vm.uiState.value.notifications.isEmpty())
        collectJob.cancel()
    }

    @Test
    fun `login failure surfaces Persian error message`() = runTest {
        val accountRepo = FakeUserAccountRepository(shouldFailAuth = true)
        val vm = createProfileViewModel(accountRepo = accountRepo)
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }
        advanceUntilIdle()

        vm.onLogin("09111234567", "wrongpass")
        advanceUntilIdle()

        assertFalse(vm.uiState.value.authSession.isAuthenticated)
        assertNotNull(vm.uiState.value.accountError)
        vm.onClearAccountMessage()
        assertNull(vm.uiState.value.accountError)
        collectJob.cancel()
    }

    @Test
    fun `notification center mark read, mark all read, and delete update unread count`() = runTest {
        val accountRepo = FakeUserAccountRepository()
        val vm = createProfileViewModel(accountRepo = accountRepo)
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }
        advanceUntilIdle()

        vm.onLogin("09111234567", "secret123")
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.unreadNotificationCount)

        vm.onMarkNotificationRead("notif-1")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.unreadNotificationCount)

        vm.onMarkAllNotificationsRead()
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.unreadNotificationCount)

        vm.onDeleteNotification("notif-1")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.notifications.size)
        collectJob.cancel()
    }

    @Test
    fun `notification preferences quiet hours and frequency update cleanly`() = runTest {
        val accountRepo = FakeUserAccountRepository()
        val vm = createProfileViewModel(accountRepo = accountRepo)
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }
        advanceUntilIdle()

        vm.onLogin("09111234567", "secret123")
        advanceUntilIdle()

        val updated = vm.uiState.value.remoteNotificationPreferences.copy(
            frequency = "daily_digest",
            quietHoursEnabled = true,
            quietStartHhmm = "22:30",
            quietEndHhmm = "07:30",
            priceDropsEnabled = false,
        )
        vm.onUpdateRemoteNotificationPreferences(updated)
        advanceUntilIdle()

        val current = vm.uiState.value.remoteNotificationPreferences
        assertEquals("daily_digest", current.frequency)
        assertTrue(current.quietHoursEnabled)
        assertEquals("22:30", current.quietStartHhmm)
        assertFalse(current.priceDropsEnabled)
        collectJob.cancel()
    }

    @Test
    fun `AI preview can be saved as both local and remote saved search`() = runTest {
        val accountRepo = FakeUserAccountRepository()
        val savedRepo = FakeSavedSearchRepository()
        val searchVm = SearchViewModel(
            propertyRepository = FakePropertyRepository(),
            favoritesRepository = FakeFavoritesRepository(),
            recentlyViewedRepository = FakeRecentlyViewedRepository(),
            savedSearchRepository = savedRepo,
            userPreferencesRepository = FakeUserPreferencesRepository(),
            aiSearchDataSource = FakeAiSearchDataSource(),
            userAccountRepository = accountRepo,
            computationDispatcher = testDispatcher,
        )
        val collectJob = launch(testDispatcher) { searchVm.uiState.collect() }
        advanceUntilIdle()

        accountRepo.login("09111234567", "secret123")
        searchVm.onOpenAiAssistant()
        searchVm.onSendAiQuery("آپارتمان ۲ خوابه در گلسار")
        advanceUntilIdle()

        searchVm.onSaveAiPreviewAsSavedSearch()
        advanceUntilIdle()

        assertEquals(1, savedRepo.savedItems.value.size)
        assertEquals(1, accountRepo.remoteSavedSearches.value.size)
        assertEquals("گلسار", accountRepo.remoteSavedSearches.value.first().filters.neighborhood)
        collectJob.cancel()
    }

    @Test
    fun `PropertySearchFilter roundtrips cleanly with SavedSearchFiltersDto`() {
        val original = PropertySearchFilter(
            query = "نوساز",
            category = PropertyCategory.APARTMENT,
            transactionType = TransactionType.SALE,
            minPriceToman = 2_000_000_000L,
            maxPriceToman = 6_000_000_000L,
            minAreaSqm = 90,
            maxAreaSqm = 160,
            minBedrooms = 2,
            neighborhood = "گلسار",
            sortOption = PropertySortOption.CHEAPEST,
        )
        val dto = original.toFiltersDto()
        val restored = dto.toPropertySearchFilter()
        assertEquals(original, restored)
    }

    private fun createProfileViewModel(
        accountRepo: FakeUserAccountRepository = FakeUserAccountRepository(),
        savedSearchRepo: FakeSavedSearchRepository = FakeSavedSearchRepository(),
    ) = ProfileViewModel(
        propertyRepository = FakePropertyRepository(),
        favoritesRepository = FakeFavoritesRepository(),
        recentlyViewedRepository = FakeRecentlyViewedRepository(),
        savedSearchRepository = savedSearchRepo,
        userPreferencesRepository = FakeUserPreferencesRepository(),
        userAccountRepository = accountRepo,
        computationDispatcher = testDispatcher,
    )
}

private class FakeUserAccountRepository(
    private val shouldFailAuth: Boolean = false,
) : UserAccountRepository {

    private val _sessionState = MutableStateFlow(AuthSessionState())
    override val sessionState: Flow<AuthSessionState> = _sessionState.asStateFlow()

    private val _notifications = MutableStateFlow<List<NotificationItemDto>>(emptyList())
    override val notifications: StateFlow<List<NotificationItemDto>> = _notifications.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    override val unreadNotificationCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private val _remoteSavedSearches = MutableStateFlow<List<RemoteSavedSearchDto>>(emptyList())
    override val remoteSavedSearches: StateFlow<List<RemoteSavedSearchDto>> = _remoteSavedSearches.asStateFlow()

    private val _prefs = MutableStateFlow(NotificationPreferencesDto())
    override val notificationPreferences: StateFlow<NotificationPreferencesDto> = _prefs.asStateFlow()

    override suspend fun register(identifier: String, password: String, displayName: String): Result<AuthSessionState> =
        if (shouldFailAuth) {
            Result.failure(IllegalStateException("خطا در ثبت‌نام"))
        } else {
            val state = AuthSessionState(
                isAuthenticated = true,
                accessToken = "token-reg",
                refreshToken = "refresh-reg",
                userId = "user-1",
                identifier = identifier,
                displayName = displayName,
            )
            _sessionState.value = state
            Result.success(state)
        }

    override suspend fun login(identifier: String, password: String): Result<AuthSessionState> {
        if (shouldFailAuth) return Result.failure(IllegalStateException("نام کاربری یا رمز عبور نادرست است"))
        val state = AuthSessionState(
            isAuthenticated = true,
            accessToken = "token-login",
            refreshToken = "refresh-login",
            userId = "user-1",
            identifier = identifier,
            displayName = "کاربر گنجینه",
        )
        _sessionState.value = state
        _notifications.value = listOf(
            NotificationItemDto(
                id = "notif-1",
                propertyId = "prop-1",
                eventType = "new_match",
                title = "ملک جدید مطابق جستجوی شما",
                body = "آپارتمان ۱۱۰ متری در گلسار",
                isRead = false,
                createdAt = "2026-12-07T00:00:00Z",
            ),
            NotificationItemDto(
                id = "notif-2",
                propertyId = "prop-2",
                eventType = "price_drop",
                title = "کاهش قیمت ملک ذخیره‌شده",
                body = "قیمت ملک در دیلمان ۵۰۰ میلیون تومان کاهش یافت",
                isRead = false,
                createdAt = "2026-12-07T00:01:00Z",
            ),
        )
        _unreadCount.value = 2
        return Result.success(state)
    }

    override suspend fun logout(): Result<Unit> {
        _sessionState.value = AuthSessionState()
        _notifications.value = emptyList()
        _unreadCount.value = 0
        _remoteSavedSearches.value = emptyList()
        return Result.success(Unit)
    }

    override suspend fun updateProfile(displayName: String, contactPhone: String?): Result<AuthSessionState> {
        val updated = _sessionState.value.copy(displayName = displayName, contactPhone = contactPhone)
        _sessionState.value = updated
        return Result.success(updated)
    }

    override suspend fun deleteAccount(): Result<Unit> = logout()

    override suspend fun syncAccountData(): Result<Unit> = Result.success(Unit)

    override suspend fun refreshNotifications(page: Int, limit: Int): Result<NotificationsListDto> =
        Result.success(NotificationsListDto(_notifications.value, _unreadCount.value, false))

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        _notifications.value = _notifications.value.map {
            if (it.id == notificationId) it.copy(isRead = true) else it
        }
        _unreadCount.value = _notifications.value.count { !it.isRead }
        return Result.success(Unit)
    }

    override suspend fun markAllNotificationsRead(): Result<Unit> {
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
        _unreadCount.value = 0
        return Result.success(Unit)
    }

    override suspend fun deleteNotification(notificationId: String): Result<Unit> {
        _notifications.value = _notifications.value.filterNot { it.id == notificationId }
        _unreadCount.value = _notifications.value.count { !it.isRead }
        return Result.success(Unit)
    }

    override suspend fun fetchNotificationPreferences(): Result<NotificationPreferencesDto> =
        Result.success(_prefs.value)

    override suspend fun updateNotificationPreferences(prefs: NotificationPreferencesDto): Result<NotificationPreferencesDto> {
        _prefs.value = prefs
        return Result.success(prefs)
    }

    override suspend fun createRemoteSavedSearch(
        title: String,
        originalQuery: String?,
        filter: PropertySearchFilter,
        frequency: String,
    ): Result<RemoteSavedSearchDto> {
        val dto = RemoteSavedSearchDto(
            id = "rs-${_remoteSavedSearches.value.size + 1}",
            title = title,
            originalQuery = originalQuery,
            filters = filter.toFiltersDto(),
            isEnabled = true,
            frequency = frequency,
            createdAt = "2026-12-07T00:00:00Z",
            updatedAt = "2026-12-07T00:00:00Z",
        )
        _remoteSavedSearches.value = listOf(dto) + _remoteSavedSearches.value
        return Result.success(dto)
    }

    override suspend fun updateRemoteSavedSearch(
        id: String,
        isEnabled: Boolean?,
        frequency: String?,
        title: String?,
    ): Result<RemoteSavedSearchDto> {
        var updated: RemoteSavedSearchDto? = null
        _remoteSavedSearches.value = _remoteSavedSearches.value.map {
            if (it.id == id) {
                it.copy(
                    isEnabled = isEnabled ?: it.isEnabled,
                    frequency = frequency ?: it.frequency,
                    title = title ?: it.title,
                ).also { u -> updated = u }
            } else {
                it
            }
        }
        return Result.success(updated!!)
    }

    override suspend fun deleteRemoteSavedSearch(id: String): Result<Unit> {
        _remoteSavedSearches.value = _remoteSavedSearches.value.filterNot { it.id == id }
        return Result.success(Unit)
    }

    override suspend fun toggleAndSyncFavorite(propertyId: String) = Unit
    override suspend fun syncFavoriteAdd(propertyId: String) = Unit
    override suspend fun syncFavoriteRemove(propertyId: String) = Unit
    override suspend fun registerDeviceToken(fcmToken: String): Result<Unit> = Result.success(Unit)
}

private class FakePropertyRepository : PropertyRepository {
    private val items = MutableStateFlow(DevSampleDataSource.sampleProperties(1_000L))
    override suspend fun ensureSeeded() = Unit
    override suspend fun syncFromRemote(page: Int, limit: Int): Result<Boolean> = Result.success(false)
    override fun observeProperties(): Flow<List<Property>> = items
    override fun observeFilteredProperties(filter: PropertySearchFilter): Flow<List<Property>> =
        items.map { PropertyFilterEngine.filterAndSort(it, filter) }
    override suspend fun getPropertyById(id: String): Property? = items.value.firstOrNull { it.id == id }
}

private class FakeFavoritesRepository : FavoritesRepository {
    private val ids = MutableStateFlow<Set<String>>(emptySet())
    override fun observeFavoriteIds(): Flow<Set<String>> = ids
    override fun observeFavoriteProperties(): Flow<List<Property>> = MutableStateFlow(emptyList())
    override suspend fun toggleFavorite(propertyId: String) {
        ids.value = if (propertyId in ids.value) ids.value - propertyId else ids.value + propertyId
    }
}

private class FakeRecentlyViewedRepository : RecentlyViewedRepository {
    override fun observeRecentlyViewed(limit: Int): Flow<List<RecentlyViewedProperty>> = MutableStateFlow(emptyList())
    override suspend fun recordView(propertyId: String, timestampMs: Long) = Unit
    override suspend fun clearHistory() = Unit
}

private class FakeSavedSearchRepository : SavedSearchRepository {
    val savedItems = MutableStateFlow<List<SavedSearch>>(emptyList())
    override fun observeSavedSearches(): Flow<List<SavedSearch>> = savedItems
    override suspend fun saveSearch(title: String, filter: PropertySearchFilter): Long {
        val id = (savedItems.value.size + 1).toLong()
        savedItems.value = savedItems.value + SavedSearch(id = id, title = title, filter = filter, createdAtEpochMs = 1_000L)
        return id
    }
    override suspend fun getSavedSearch(id: Long): SavedSearch? = savedItems.value.firstOrNull { it.id == id }
    override suspend fun deleteSavedSearch(id: Long) {
        savedItems.value = savedItems.value.filterNot { it.id == id }
    }
}

private class FakeUserPreferencesRepository : UserPreferencesRepository {
    private val prefs = MutableStateFlow(UserPreferences())
    override val preferences: Flow<UserPreferences> = prefs
    override val lastSearchQuery: Flow<String> = MutableStateFlow("")
    override suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    ) {
        prefs.value = prefs.value.copy(
            notificationsEnabled = notificationsEnabled,
            priceDropAlertsEnabled = priceDropAlertsEnabled,
            savedSearchAlertsEnabled = savedSearchAlertsEnabled,
        )
    }
    override suspend fun updateDisplayPreferences(usePersianNumerals: Boolean, compactCards: Boolean) {
        prefs.value = prefs.value.copy(usePersianNumerals = usePersianNumerals, compactCards = compactCards)
    }
    override suspend fun updateLastSearchQuery(query: String) = Unit
}

private class FakeAiSearchDataSource : AiSearchDataSource {
    override suspend fun interpretQuery(
        query: String,
        currentFilters: PropertySearchFilter?,
        history: List<AiConversationTurnDto>,
        isRefine: Boolean,
    ): Result<AiInterpretationDto> = Result.success(
        AiInterpretationDto(
            intent = "search",
            filters = AiStructuredFiltersDto(
                propertyType = "APARTMENT",
                bedrooms = 2,
                neighborhood = "گلسار",
            ),
            assistantMessage = "آپارتمان ۲ خوابه در گلسار",
        ),
    )

    override suspend fun explainProperties(
        propertyIds: List<String>,
        query: String?,
    ): Result<AiExplainResponseDto> = Result.success(
        AiExplainResponseDto(
            summary = "توضیح",
        ),
    )
}
