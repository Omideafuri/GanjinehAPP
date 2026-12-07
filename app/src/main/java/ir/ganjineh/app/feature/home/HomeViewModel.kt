package ir.ganjineh.app.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.DevSampleFixtures
import ir.ganjineh.app.core.model.NeighborhoodPreviewUiModel
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.TransactionType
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
data class HomeUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val userName: String = "آرمان",
    val cityLabel: String = "رشت، گیلان",
    val avatarUrl: String = DevSampleFixtures.devUserProfile.avatarUrl,
    val searchQuery: String = "",
    val selectedCategory: String = "همه",
    val featuredProperties: List<PropertyPreviewUiModel> = emptyList(),
    val latestProperties: List<PropertyPreviewUiModel> = emptyList(),
    val neighborhoods: List<NeighborhoodPreviewUiModel> = DevSampleFixtures.neighborhoods,
    val hasSampleData: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val propertyRepository: PropertyRepository,
    private val favoritesRepository: FavoritesRepository,
    private val recentlyViewedRepository: RecentlyViewedRepository,
    userPreferencesRepository: UserPreferencesRepository,
    private val userAccountRepository: UserAccountRepository? = null,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow("همه")

    init {
        viewModelScope.launch {
            propertyRepository.ensureSeeded()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        propertyRepository.observeProperties(),
        userPreferencesRepository.preferences,
        searchQueryFlow,
        selectedCategoryFlow,
    ) { properties, prefs, query, categoryLabel ->
        val filter = when (categoryLabel) {
            "اجاره" -> PropertySearchFilter(query = query, transactionType = TransactionType.RENT)
            "پیش‌فروش" -> PropertySearchFilter(query = query, transactionType = TransactionType.PRE_SALE)
            else -> PropertySearchFilter(
                query = query,
                category = PropertyCategory.fromLabel(categoryLabel),
            )
        }
        val filtered = PropertyFilterEngine.filterAndSort(properties, filter)
        val previewList = filtered.map { it.toPreviewUiModel() }

        HomeUiState(
            isLoading = false,
            errorMessage = null,
            userName = prefs.userName.substringBefore(" "),
            cityLabel = prefs.cityLabel,
            searchQuery = query,
            selectedCategory = categoryLabel,
            featuredProperties = previewList.take(4),
            latestProperties = previewList.drop(2).ifEmpty { previewList },
            hasSampleData = properties.any { it.isSampleData },
        )
    }.flowOn(computationDispatcher)
        .catch { throwable ->
        emit(
            HomeUiState(
                isLoading = false,
                errorMessage = throwable.localizedMessage ?: "خطا در بارگذاری اطلاعات",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun onSearchQueryChanged(query: String) {
        searchQueryFlow.value = query
    }

    fun onCategorySelected(category: String) {
        selectedCategoryFlow.value = category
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
}
