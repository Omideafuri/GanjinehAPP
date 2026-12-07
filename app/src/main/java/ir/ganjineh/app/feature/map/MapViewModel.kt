package ir.ganjineh.app.feature.map

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.domain.PropertyFilterEngine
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MapDisplayMode {
    MAP,
    LIST,
}

@Immutable
data class MapUiState(
    val isLoading: Boolean = true,
    val isMapReady: Boolean = false,
    val mapErrorMessage: String? = null,
    val errorMessage: String? = null,
    val displayMode: MapDisplayMode = MapDisplayMode.MAP,
    val searchQuery: String = "",
    val selectedScope: String = "کل رشت",
    val selectedNeighborhood: String? = null,
    val filter: PropertySearchFilter = PropertySearchFilter(),
    val properties: List<PropertyPreviewUiModel> = emptyList(),
    val geoJson: String = """{"type":"FeatureCollection","features":[]}""",
    val selectedGeoJson: String = """{"type":"FeatureCollection","features":[]}""",
    val selectedProperty: PropertyPreviewUiModel? = null,
    val cameraTarget: MapCameraTarget? = null,
    val locationPermissionState: LocationPermissionState = LocationPermissionState.IDLE,
    val recenterUserLocationNonce: Long = 0L,
)

@HiltViewModel
class MapViewModel @Inject constructor(
    private val propertyRepository: PropertyRepository,
    private val favoritesRepository: FavoritesRepository,
    private val recentlyViewedRepository: RecentlyViewedRepository,
    private val userAccountRepository: UserAccountRepository? = null,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val displayModeFlow = MutableStateFlow(MapDisplayMode.MAP)
    private val searchQueryFlow = MutableStateFlow("")
    private val selectedScopeFlow = MutableStateFlow("کل رشت")
    private val selectedNeighborhoodFlow = MutableStateFlow<String?>(null)
    private val filterFlow = MutableStateFlow(PropertySearchFilter())
    private val selectedPropertyIdFlow = MutableStateFlow<String?>(null)
    private val cameraTargetFlow = MutableStateFlow<MapCameraTarget?>(null)
    private val isMapReadyFlow = MutableStateFlow(false)
    private val mapErrorFlow = MutableStateFlow<String?>(null)
    private val locationStateFlow = MutableStateFlow(LocationPermissionState.IDLE)
    private val recenterNonceFlow = MutableStateFlow(0L)

    init {
        viewModelScope.launch {
            propertyRepository.ensureSeeded()
        }
    }

    private data class MapFilterCriteria(
        val query: String,
        val scope: String,
        val neighborhood: String?,
        val filter: PropertySearchFilter,
    )

    private data class FilteredMapData(
        val criteria: MapFilterCriteria,
        val effectiveFilter: PropertySearchFilter,
        val properties: List<PropertyPreviewUiModel>,
        val geoJson: String,
    )

    private data class MapSelectionState(
        val selectedProperty: PropertyPreviewUiModel?,
        val selectedGeoJson: String,
    )

    private data class MapOverlayState(
        val isMapReady: Boolean,
        val mapError: String?,
        val cameraTarget: MapCameraTarget?,
        val locationState: LocationPermissionState,
        val recenterNonce: Long,
    )

    private val filterCriteriaFlow = combine(
        searchQueryFlow,
        selectedScopeFlow,
        selectedNeighborhoodFlow,
        filterFlow,
    ) { query, scope, neighborhood, filter ->
        MapFilterCriteria(query, scope, neighborhood, filter)
    }

    private val filteredDataFlow = combine(
        propertyRepository.observeProperties(),
        filterCriteriaFlow,
    ) { properties, criteria ->
        val effectiveFilter = criteria.filter.copy(
            query = criteria.query,
            neighborhood = criteria.neighborhood ?: criteria.filter.neighborhood,
        )
        val filtered = PropertyFilterEngine.filterAndSort(properties, effectiveFilter)
            .map { it.toPreviewUiModel() }
        val geoJson = PropertyMarkerGeoJson.buildFeatureCollectionJson(
            properties = filtered,
            selectedPropertyId = null,
        )
        FilteredMapData(
            criteria = criteria,
            effectiveFilter = effectiveFilter,
            properties = filtered,
            geoJson = geoJson,
        )
    }.flowOn(computationDispatcher)

    private val selectionStateFlow = combine(
        filteredDataFlow,
        selectedPropertyIdFlow,
    ) { filteredData, selectedId ->
        val filtered = filteredData.properties
        val selected = filtered.firstOrNull { it.id == selectedId }
            ?: filtered.firstOrNull { it.hasCoordinates }
            ?: filtered.firstOrNull()
        val selectedGeoJson = PropertyMarkerGeoJson.buildFeatureCollectionJson(
            properties = listOfNotNull(selected?.takeIf { it.hasCoordinates }),
            selectedPropertyId = selected?.id,
        )
        MapSelectionState(
            selectedProperty = selected,
            selectedGeoJson = selectedGeoJson,
        )
    }.flowOn(computationDispatcher)

    private val overlayStateFlow = combine(
        isMapReadyFlow,
        mapErrorFlow,
        cameraTargetFlow,
        locationStateFlow,
        recenterNonceFlow,
    ) { ready, err, cam, locState, nonce ->
        MapOverlayState(ready, err, cam, locState, nonce)
    }

    val uiState: StateFlow<MapUiState> = combine(
        filteredDataFlow,
        selectionStateFlow,
        displayModeFlow,
        overlayStateFlow,
    ) { filteredData, selection, displayMode, overlay ->
        MapUiState(
            isLoading = false,
            isMapReady = overlay.isMapReady,
            mapErrorMessage = overlay.mapError,
            displayMode = displayMode,
            searchQuery = filteredData.criteria.query,
            selectedScope = filteredData.criteria.scope,
            selectedNeighborhood = filteredData.criteria.neighborhood,
            filter = filteredData.effectiveFilter,
            properties = filteredData.properties,
            geoJson = filteredData.geoJson,
            selectedGeoJson = selection.selectedGeoJson,
            selectedProperty = selection.selectedProperty,
            cameraTarget = overlay.cameraTarget,
            locationPermissionState = overlay.locationState,
            recenterUserLocationNonce = overlay.recenterNonce,
        )
    }.catch { throwable ->
        emit(
            MapUiState(
                isLoading = false,
                errorMessage = throwable.localizedMessage ?: "خطا در بارگذاری نقشه",
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MapUiState(),
    )

    fun onToggleDisplayMode() {
        displayModeFlow.update {
            if (it == MapDisplayMode.MAP) MapDisplayMode.LIST else MapDisplayMode.MAP
        }
    }

    fun onSearchQueryChanged(query: String) {
        searchQueryFlow.value = query
    }

    fun onScopeSelected(scope: String) {
        selectedScopeFlow.value = scope
        if (scope == "کل رشت") {
            onNeighborhoodSelected(null)
        }
    }

    fun onNeighborhoodSelected(neighborhoodName: String?) {
        selectedNeighborhoodFlow.value = neighborhoodName
        if (neighborhoodName == null) {
            cameraTargetFlow.value = MapCameraTarget(
                latitude = RashtMapDefaults.CENTER.latitude,
                longitude = RashtMapDefaults.CENTER.longitude,
                zoom = RashtMapDefaults.INITIAL_ZOOM,
                nonce = System.nanoTime(),
            )
            return
        }
        val ref = RashtNeighborhoodRefs.findByName(neighborhoodName)
        if (ref != null) {
            cameraTargetFlow.value = MapCameraTarget(
                latitude = ref.latitude,
                longitude = ref.longitude,
                zoom = RashtMapDefaults.NEIGHBORHOOD_ZOOM,
                nonce = System.nanoTime(),
            )
        }
    }

    fun onMarkerSelected(propertyId: String) {
        selectedPropertyIdFlow.value = propertyId
        viewModelScope.launch {
            recentlyViewedRepository.recordView(propertyId)
        }
    }

    fun onListPropertySelected(property: PropertyPreviewUiModel) {
        selectedPropertyIdFlow.value = property.id
        displayModeFlow.value = MapDisplayMode.MAP
        val lat = property.latitude
        val lng = property.longitude
        if (lat != null && lng != null) {
            cameraTargetFlow.value = MapCameraTarget(
                latitude = lat,
                longitude = lng,
                zoom = RashtMapDefaults.PROPERTY_ZOOM,
                nonce = System.nanoTime(),
            )
        }
        viewModelScope.launch {
            recentlyViewedRepository.recordView(property.id)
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

    fun onApplyFilter(
        transactionType: TransactionType,
        category: PropertyCategory,
        minPriceToman: Long?,
        maxPriceToman: Long?,
        minAreaSqm: Int?,
        minBedrooms: Int?,
    ) {
        filterFlow.update {
            it.copy(
                transactionType = transactionType,
                category = category,
                minPriceToman = minPriceToman,
                maxPriceToman = maxPriceToman,
                minAreaSqm = minAreaSqm,
                minBedrooms = minBedrooms,
            )
        }
    }

    fun onClearFilter() {
        filterFlow.value = PropertySearchFilter()
        selectedNeighborhoodFlow.value = null
        selectedScopeFlow.value = "کل رشت"
        cameraTargetFlow.value = MapCameraTarget(
            latitude = RashtMapDefaults.CENTER.latitude,
            longitude = RashtMapDefaults.CENTER.longitude,
            zoom = RashtMapDefaults.INITIAL_ZOOM,
            nonce = System.nanoTime(),
        )
    }

    fun onMapLoaded() {
        isMapReadyFlow.value = true
        mapErrorFlow.value = null
    }

    fun onMapLoadFailed(message: String) {
        mapErrorFlow.value = message
    }

    fun onLocationButtonClicked(hasPermission: Boolean, servicesEnabled: Boolean) {
        when {
            !hasPermission -> locationStateFlow.value = LocationPermissionState.RATIONALE_VISIBLE
            !servicesEnabled -> locationStateFlow.value = LocationPermissionState.SERVICES_DISABLED
            else -> {
                locationStateFlow.value = LocationPermissionState.GRANTED
                recenterNonceFlow.value = System.nanoTime()
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean, servicesEnabled: Boolean) {
        when {
            !granted -> locationStateFlow.value = LocationPermissionState.DENIED
            !servicesEnabled -> locationStateFlow.value = LocationPermissionState.SERVICES_DISABLED
            else -> {
                locationStateFlow.value = LocationPermissionState.GRANTED
                recenterNonceFlow.value = System.nanoTime()
            }
        }
    }

    fun onDismissLocationNotice() {
        locationStateFlow.value = LocationPermissionState.IDLE
    }

    fun onUserLocationCenteringResult(success: Boolean) {
        if (!success) {
            locationStateFlow.value = LocationPermissionState.UNAVAILABLE
        }
    }
}
