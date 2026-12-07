package ir.ganjineh.app.feature.search

import ir.ganjineh.app.core.data.DevSampleDataSource
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.SavedSearchRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.AiStatus
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.RecentlyViewedProperty
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.TransactionType
import ir.ganjineh.app.core.model.UserPreferences
import ir.ganjineh.app.core.network.AiConversationTurnDto
import ir.ganjineh.app.core.network.AiExplainResponseDto
import ir.ganjineh.app.core.network.AiInterpretationDto
import ir.ganjineh.app.core.network.AiSearchDataSource
import ir.ganjineh.app.core.network.AiStructuredFiltersDto
import ir.ganjineh.app.core.network.toDomainFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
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
class SearchAiTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `toDomainFilter maps validated AI DTO to PropertySearchFilter`() {
        val dto = AiStructuredFiltersDto(
            transactionType = "SALE",
            propertyType = "APARTMENT",
            city = "رشت",
            neighborhood = "گلسار",
            maxPrice = 8_000_000_000L,
            bedrooms = 2,
        )
        val domain = dto.toDomainFilter()
        assertEquals(TransactionType.SALE, domain.transactionType)
        assertEquals(PropertyCategory.APARTMENT, domain.category)
        assertEquals("گلسار", domain.neighborhood)
        assertEquals(8_000_000_000L, domain.maxPriceToman)
        assertEquals(2, domain.minBedrooms)
    }

    @Test
    fun `SearchViewModel interprets query, edits preview chips, applies filters, and refines`() = runTest {
        val sample = DevSampleDataSource.sampleProperties(nowMs = 1_700_000_000_000L)
        val fakeAi = FakeAiSearchDataSource()
        val vm = SearchViewModel(
            propertyRepository = FakeSearchPropertyRepo(sample),
            favoritesRepository = FakeSearchFavRepo(),
            recentlyViewedRepository = FakeSearchRvRepo(),
            savedSearchRepository = FakeSavedSearchRepo(),
            userPreferencesRepository = FakePrefsRepo(),
            aiSearchDataSource = fakeAi,
            computationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.onOpenAiAssistant()
        vm.onSendAiQuery("یه آپارتمان دو خوابه تو گلسار زیر ۹ میلیارد می‌خوام")
        advanceUntilIdle()

        assertEquals(AiStatus.PREVIEW_READY, vm.uiState.value.aiStatus)
        assertNotNull(vm.uiState.value.aiPreview)
        assertTrue(vm.uiState.value.aiPreview!!.chips.any { it.key == "neighborhood" })

        // Remove bedrooms chip before applying
        vm.onRemovePreviewChip("bedrooms")
        advanceUntilIdle()
        assertNull(vm.uiState.value.aiPreview!!.filter.minBedrooms)

        // Apply preview -> updates deterministic filter & results
        vm.onApplyAiPreview()
        advanceUntilIdle()
        assertEquals(AiStatus.RESULTS_RETRIEVED, vm.uiState.value.aiStatus)
        assertFalse(vm.uiState.value.isAiSheetOpen)
        assertEquals("گلسار", vm.uiState.value.filter.neighborhood)
        assertTrue(vm.uiState.value.results.all { it.neighborhood.contains("گلسار") })

        // Conversational refinement preserves existing filter
        vm.onOpenAiAssistant()
        vm.onSendAiQuery("قیمت رو تا ۶ میلیارد کم کن")
        advanceUntilIdle()
        assertTrue(fakeAi.lastIsRefine == true)
        assertEquals(6_000_000_000L, vm.uiState.value.aiPreview!!.filter.maxPriceToman)
        assertEquals("گلسار", vm.uiState.value.aiPreview!!.filter.neighborhood)
    }

    @Test
    fun `SearchViewModel preserves deterministic filters when AI fails`() = runTest {
        val sample = DevSampleDataSource.sampleProperties(nowMs = 1_700_000_000_000L)
        val failingAi = FakeAiSearchDataSource(shouldFail = true)
        val vm = SearchViewModel(
            propertyRepository = FakeSearchPropertyRepo(sample),
            favoritesRepository = FakeSearchFavRepo(),
            recentlyViewedRepository = FakeSearchRvRepo(),
            savedSearchRepository = FakeSavedSearchRepo(),
            userPreferencesRepository = FakePrefsRepo(),
            aiSearchDataSource = failingAi,
            computationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        vm.onQueryChanged("گلسار")
        advanceUntilIdle()
        val countBefore = vm.uiState.value.results.size

        vm.onSendAiQuery("آپارتمان ارزون")
        advanceUntilIdle()

        assertEquals(AiStatus.UNAVAILABLE, vm.uiState.value.aiStatus)
        assertNotNull(vm.uiState.value.aiErrorMessage)
        assertEquals("گلسار", vm.uiState.value.filter.query)
        assertEquals(countBefore, vm.uiState.value.results.size)
    }
}

private class FakeAiSearchDataSource(
    private val shouldFail: Boolean = false,
) : AiSearchDataSource {
    var lastIsRefine: Boolean? = null

    override suspend fun interpretQuery(
        query: String,
        currentFilters: PropertySearchFilter?,
        history: List<AiConversationTurnDto>,
        isRefine: Boolean,
    ): Result<AiInterpretationDto> {
        lastIsRefine = isRefine
        if (shouldFail) {
            return Result.failure(IllegalStateException("سرویس هوشمند در دسترس نیست"))
        }
        return if (!isRefine) {
            Result.success(
                AiInterpretationDto(
                    intent = "property_search",
                    filters = AiStructuredFiltersDto(
                        transactionType = "SALE",
                        propertyType = "APARTMENT",
                        city = "رشت",
                        neighborhood = "گلسار",
                        maxPrice = 9_000_000_000L,
                        bedrooms = 2,
                    ),
                    assistantMessage = "فیلتر آپارتمان در گلسار آماده شد.",
                ),
            )
        } else {
            Result.success(
                AiInterpretationDto(
                    intent = "refine_search",
                    filters = AiStructuredFiltersDto(
                        transactionType = currentFilters?.transactionType?.name,
                        propertyType = currentFilters?.category?.name,
                        city = "رشت",
                        neighborhood = currentFilters?.neighborhood ?: "گلسار",
                        maxPrice = 6_000_000_000L,
                        bedrooms = currentFilters?.minBedrooms,
                    ),
                    assistantMessage = "سقف قیمت به ۶ میلیارد کاهش یافت.",
                ),
            )
        }
    }

    override suspend fun explainProperties(
        propertyIds: List<String>,
        query: String?,
    ): Result<AiExplainResponseDto> = Result.failure(UnsupportedOperationException())
}

private class FakeSearchPropertyRepo(initial: List<Property>) : PropertyRepository {
    private val flow = MutableStateFlow(initial)
    override suspend fun ensureSeeded() = Unit
    override suspend fun syncFromRemote(page: Int, limit: Int): Result<Boolean> = Result.success(false)
    override fun observeProperties(): Flow<List<Property>> = flow
    override fun observeFilteredProperties(filter: PropertySearchFilter): Flow<List<Property>> =
        flow.map { PropertyFilterEngine.filterAndSort(it, filter) }
    override suspend fun getPropertyById(id: String): Property? = flow.value.firstOrNull { it.id == id }
}

private class FakeSearchFavRepo : FavoritesRepository {
    private val ids = MutableStateFlow<Set<String>>(emptySet())
    override fun observeFavoriteIds(): Flow<Set<String>> = ids
    override fun observeFavoriteProperties(): Flow<List<Property>> = MutableStateFlow(emptyList())
    override suspend fun toggleFavorite(propertyId: String) = Unit
}

private class FakeSearchRvRepo : RecentlyViewedRepository {
    override fun observeRecentlyViewed(limit: Int): Flow<List<RecentlyViewedProperty>> = MutableStateFlow(emptyList())
    override suspend fun recordView(propertyId: String, timestampMs: Long) = Unit
    override suspend fun clearHistory() = Unit
}

private class FakeSavedSearchRepo : SavedSearchRepository {
    override fun observeSavedSearches(): Flow<List<SavedSearch>> = MutableStateFlow(emptyList())
    override suspend fun saveSearch(title: String, filter: PropertySearchFilter): Long = 1L
    override suspend fun getSavedSearch(id: Long): SavedSearch? = null
    override suspend fun deleteSavedSearch(id: Long) = Unit
}

private class FakePrefsRepo : UserPreferencesRepository {
    override val preferences: Flow<UserPreferences> = MutableStateFlow(UserPreferences())
    override val lastSearchQuery: Flow<String> = MutableStateFlow("")
    override suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    ) = Unit
    override suspend fun updateDisplayPreferences(usePersianNumerals: Boolean, compactCards: Boolean) = Unit
    override suspend fun updateLastSearchQuery(query: String) = Unit
}
