package ir.ganjineh.app.feature.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.SavedSearchRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.AiChatMessage
import ir.ganjineh.app.core.model.AiInterpretationPreview
import ir.ganjineh.app.core.model.AiStatus
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.TransactionType
import ir.ganjineh.app.core.model.toPreviewChips
import ir.ganjineh.app.core.model.toPreviewUiModel
import ir.ganjineh.app.core.model.withoutChipKey
import ir.ganjineh.app.core.network.AiConversationTurnDto
import ir.ganjineh.app.core.network.AiSearchDataSource
import ir.ganjineh.app.core.network.toDomainFilter
import ir.ganjineh.app.core.di.DefaultDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SearchUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val filter: PropertySearchFilter = PropertySearchFilter(),
    val results: List<PropertyPreviewUiModel> = emptyList(),
    val savedSearches: List<SavedSearch> = emptyList(),
    val activeFilterSummary: String = "فیلتر فعال: همه آگهی‌های رشت",
    val isAiSheetOpen: Boolean = false,
    val aiStatus: AiStatus = AiStatus.IDLE,
    val aiMessages: List<AiChatMessage> = emptyList(),
    val aiPreview: AiInterpretationPreview? = null,
    val aiErrorMessage: String? = null,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val propertyRepository: PropertyRepository,
    private val favoritesRepository: FavoritesRepository,
    private val recentlyViewedRepository: RecentlyViewedRepository,
    private val savedSearchRepository: SavedSearchRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val aiSearchDataSource: AiSearchDataSource,
    private val userAccountRepository: UserAccountRepository? = null,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val filterFlow = MutableStateFlow(PropertySearchFilter())
    private val isAiSheetOpenFlow = MutableStateFlow(false)
    private val aiStatusFlow = MutableStateFlow(AiStatus.IDLE)
    private val aiMessagesFlow = MutableStateFlow<List<AiChatMessage>>(emptyList())
    private val aiPreviewFlow = MutableStateFlow<AiInterpretationPreview?>(null)
    private val aiErrorFlow = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            propertyRepository.ensureSeeded()
        }
    }

    private data class AiUiBundle(
        val isOpen: Boolean,
        val status: AiStatus,
        val messages: List<AiChatMessage>,
        val preview: AiInterpretationPreview?,
        val error: String?,
    )

    private val aiBundleFlow = combine(
        isAiSheetOpenFlow,
        aiStatusFlow,
        aiMessagesFlow,
        aiPreviewFlow,
        aiErrorFlow,
    ) { isOpen, status, messages, preview, error ->
        AiUiBundle(isOpen, status, messages, preview, error)
    }

    val uiState: StateFlow<SearchUiState> = combine(
        propertyRepository.observeProperties(),
        savedSearchRepository.observeSavedSearches(),
        filterFlow,
        aiBundleFlow,
    ) { properties, savedSearches, filter, ai ->
        val filtered = PropertyFilterEngine.filterAndSort(properties, filter)
            .map { it.toPreviewUiModel() }

        SearchUiState(
            isLoading = false,
            filter = filter,
            results = filtered,
            savedSearches = savedSearches,
            activeFilterSummary = buildFilterSummary(filter),
            isAiSheetOpen = ai.isOpen,
            aiStatus = ai.status,
            aiMessages = ai.messages,
            aiPreview = ai.preview,
            aiErrorMessage = ai.error,
        )
    }.flowOn(computationDispatcher)
        .catch { throwable ->
        emit(
            SearchUiState(
                isLoading = false,
                errorMessage = throwable.localizedMessage ?: "خطا در جستجو",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SearchUiState(),
    )

    fun onQueryChanged(query: String) {
        filterFlow.update { it.copy(query = query) }
        viewModelScope.launch {
            userPreferencesRepository.updateLastSearchQuery(query)
        }
    }

    fun onSortSelected(sortOption: PropertySortOption) {
        filterFlow.update { it.copy(sortOption = sortOption) }
    }

    fun onApplyFilter(
        transactionType: TransactionType,
        category: PropertyCategory,
        minPriceToman: Long?,
        maxPriceToman: Long?,
        minAreaSqm: Int?,
        maxAreaSqm: Int?,
        minBedrooms: Int?,
        neighborhood: String?,
    ) {
        filterFlow.update {
            it.copy(
                transactionType = transactionType,
                category = category,
                minPriceToman = minPriceToman,
                maxPriceToman = maxPriceToman,
                minAreaSqm = minAreaSqm,
                maxAreaSqm = maxAreaSqm,
                minBedrooms = minBedrooms,
                neighborhood = neighborhood?.takeIf { n -> n.isNotBlank() },
            )
        }
    }

    fun onClearFilters() {
        filterFlow.value = PropertySearchFilter()
        aiStatusFlow.value = AiStatus.IDLE
        aiPreviewFlow.value = null
    }

    fun onSaveCurrentSearch() {
        val current = filterFlow.value
        val title = current.query.takeIf { it.isNotBlank() }
            ?: buildFilterSummary(current).removePrefix("فیلتر فعال: ")
        viewModelScope.launch {
            savedSearchRepository.saveSearch(title = title, filter = current)
            userAccountRepository?.createRemoteSavedSearch(
                title = title,
                originalQuery = current.query.ifBlank { null },
                filter = current,
            )
        }
    }

    fun onRestoreSavedSearch(savedSearch: SavedSearch) {
        filterFlow.value = savedSearch.filter
    }

    fun onDeleteSavedSearch(id: Long) {
        viewModelScope.launch {
            savedSearchRepository.deleteSavedSearch(id)
        }
    }

    fun onToggleFavorite(propertyId: String) {
        viewModelScope.launch {
            if (userAccountRepository != null) {
                userAccountRepository.toggleAndSyncFavorite(propertyId)
            } else {
                favoritesRepository.toggleFavorite(propertyId)
            }
        }
    }

    fun onPropertyViewed(propertyId: String) {
        viewModelScope.launch {
            recentlyViewedRepository.recordView(propertyId)
        }
    }

    // --- AI Search & Conversational Refinement ---

    fun onOpenAiAssistant() {
        isAiSheetOpenFlow.value = true
    }

    fun onCloseAiAssistant() {
        isAiSheetOpenFlow.value = false
    }

    fun onSendAiQuery(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val previousMessages = aiMessagesFlow.value
        val isRefine = previousMessages.isNotEmpty() || filterFlow.value != PropertySearchFilter()
        val userMsg = AiChatMessage(
            id = "u-${System.nanoTime()}",
            isUser = true,
            text = trimmed,
            isAiGenerated = false,
        )

        aiMessagesFlow.value = (previousMessages + userMsg).takeLast(12)
        aiStatusFlow.value = AiStatus.INTERPRETING
        aiErrorFlow.value = null

        val history = previousMessages.takeLast(6).map {
            AiConversationTurnDto(
                role = if (it.isUser) "user" else "assistant",
                content = it.text,
            )
        }

        viewModelScope.launch {
            val result = aiSearchDataSource.interpretQuery(
                query = trimmed,
                currentFilters = filterFlow.value,
                history = history,
                isRefine = isRefine,
            )

            result.onSuccess { dto ->
                val interpretedFilter = dto.filters.toDomainFilter(
                    baseQuery = "",
                    fallbackSort = filterFlow.value.sortOption,
                )
                val preview = AiInterpretationPreview(
                    intent = dto.intent,
                    filter = interpretedFilter,
                    chips = interpretedFilter.toPreviewChips(),
                    unsupportedRequirements = dto.unsupportedRequirements,
                    clarificationNeeded = dto.clarificationNeeded,
                    clarificationQuestion = dto.clarificationQuestion,
                    assistantMessage = dto.assistantMessage,
                )
                aiPreviewFlow.value = preview
                aiStatusFlow.value = AiStatus.PREVIEW_READY
                val botMsg = AiChatMessage(
                    id = "a-${System.nanoTime()}",
                    isUser = false,
                    text = dto.clarificationQuestion ?: dto.assistantMessage,
                    isAiGenerated = true,
                )
                aiMessagesFlow.value = (aiMessagesFlow.value + botMsg).takeLast(12)
            }.onFailure { err ->
                aiStatusFlow.value = AiStatus.UNAVAILABLE
                aiErrorFlow.value = err.message
                    ?: "سرویس جستجوی هوشمند در دسترس نیست. می‌توانید از جستجوی عادی استفاده کنید."
            }
        }
    }

    fun onRemovePreviewChip(chipKey: String) {
        aiPreviewFlow.update { current ->
            current ?: return@update null
            val updatedFilter = current.filter.withoutChipKey(chipKey)
            current.copy(
                filter = updatedFilter,
                chips = updatedFilter.toPreviewChips(),
            )
        }
    }

    fun onApplyAiPreview() {
        val preview = aiPreviewFlow.value ?: return
        filterFlow.value = preview.filter
        aiStatusFlow.value = AiStatus.RESULTS_RETRIEVED
        isAiSheetOpenFlow.value = false
    }

    fun onSaveAiPreviewAsSavedSearch() {
        val preview = aiPreviewFlow.value ?: return
        val originalQuery = aiMessagesFlow.value.lastOrNull { it.isUser }?.text
        val title = originalQuery?.take(60)?.ifBlank { null }
            ?: buildFilterSummary(preview.filter).removePrefix("فیلتر فعال: ")
        viewModelScope.launch {
            savedSearchRepository.saveSearch(title = title, filter = preview.filter)
            userAccountRepository?.createRemoteSavedSearch(
                title = title,
                originalQuery = originalQuery,
                filter = preview.filter,
            )
            filterFlow.value = preview.filter
            aiStatusFlow.value = AiStatus.RESULTS_RETRIEVED
            isAiSheetOpenFlow.value = false
        }
    }

    fun onCancelAiPreview() {
        aiPreviewFlow.value = null
        aiStatusFlow.value = AiStatus.IDLE
    }

    fun onClearAiConversation() {
        aiMessagesFlow.value = emptyList()
        aiPreviewFlow.value = null
        aiErrorFlow.value = null
        aiStatusFlow.value = AiStatus.IDLE
    }

    private fun buildFilterSummary(filter: PropertySearchFilter): String {
        val parts = mutableListOf<String>()
        if (filter.transactionType != TransactionType.ALL) parts += filter.transactionType.labelFa
        if (filter.category != PropertyCategory.ALL) parts += filter.category.labelFa
        if (!filter.neighborhood.isNullOrBlank()) parts += filter.neighborhood
        if (filter.minBedrooms != null) parts += "${filter.minBedrooms}+ خواب"
        if (filter.maxPriceToman != null) parts += "سقف بودجه تنظیم‌شده"
        return if (parts.isEmpty()) {
            "فیلتر فعال: همه آگهی‌های رشت"
        } else {
            "فیلتر فعال: ${parts.joinToString(" · ")}"
        }
    }
}
