package ir.ganjineh.app.feature.saved

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.domain.PropertyComparisonUseCase
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertyComparisonResult
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.toPreviewUiModel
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
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SavedUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val totalSavedCount: Int = 0,
    val golsarCount: Int = 0,
    val villaCount: Int = 0,
    val selectedCollectionKey: String = "ALL",
    val sortAscending: Boolean = false,
    val properties: List<PropertyPreviewUiModel> = emptyList(),
    val comparisonResult: PropertyComparisonResult = PropertyComparisonResult(
        properties = emptyList(),
        minPricePerSqmPropertyId = null,
        largestAreaPropertyId = null,
        lowestPricePropertyId = null,
        priceDifferenceToman = 0L,
        areaDifferenceSqm = 0,
    ),
)

@HiltViewModel
class SavedViewModel @Inject constructor(
    private val propertyRepository: PropertyRepository,
    private val favoritesRepository: FavoritesRepository,
    private val recentlyViewedRepository: RecentlyViewedRepository,
    private val comparisonUseCase: PropertyComparisonUseCase,
    private val userAccountRepository: UserAccountRepository? = null,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val selectedCollectionFlow = MutableStateFlow("ALL")
    private val sortAscendingFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            propertyRepository.ensureSeeded()
        }
    }

    val uiState: StateFlow<SavedUiState> = combine(
        favoritesRepository.observeFavoriteProperties(),
        selectedCollectionFlow,
        sortAscendingFlow,
    ) { favorites, collectionKey, sortAsc ->
        val filtered = when (collectionKey) {
            "GOLSAR" -> favorites.filter { it.neighborhood.contains("گلسار") }
            "VILLA" -> favorites.filter { it.category == PropertyCategory.HOUSE_VILLA }
            else -> favorites
        }
        val sorted = if (sortAsc) filtered.sortedBy { it.priceToman } else filtered
        val comparable = favorites.filter { it.isComparable }.ifEmpty { favorites.take(2) }

        SavedUiState(
            isLoading = false,
            totalSavedCount = favorites.size,
            golsarCount = favorites.count { it.neighborhood.contains("گلسار") },
            villaCount = favorites.count { it.category == PropertyCategory.HOUSE_VILLA },
            selectedCollectionKey = collectionKey,
            sortAscending = sortAsc,
            properties = sorted.map { it.toPreviewUiModel() },
            comparisonResult = comparisonUseCase(comparable),
        )
    }.flowOn(computationDispatcher)
        .catch { throwable ->
        emit(
            SavedUiState(
                isLoading = false,
                errorMessage = throwable.localizedMessage ?: "خطا در بارگذاری علاقه‌مندی‌ها",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SavedUiState(),
    )

    fun onCollectionSelected(collectionKey: String) {
        selectedCollectionFlow.value = collectionKey
    }

    fun onToggleSort() {
        sortAscendingFlow.value = !sortAscendingFlow.value
    }

    fun onRemoveFavorite(propertyId: String) {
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
}
