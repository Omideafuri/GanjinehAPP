package ir.ganjineh.app.feature.map

import ir.ganjineh.app.core.data.DevSampleDataSource
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.domain.PropertyFilterEngine
import ir.ganjineh.app.core.model.Property
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.RecentlyViewedProperty
import ir.ganjineh.app.core.model.toPreviewUiModel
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapFeatureTest {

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
    fun `buildStandardOsmStyleJson uses official OSM Carto tiles and attribution`() {
        val styleJson = OsmTileConfig.buildStandardOsmStyleJson()
        val root = Json.parseToJsonElement(styleJson).jsonObject
        val source = root["sources"]!!.jsonObject["osm-tiles"]!!.jsonObject

        assertEquals("raster", source["type"]!!.jsonPrimitive.content)
        assertEquals(256, source["tileSize"]!!.jsonPrimitive.content.toInt())
        assertEquals(OsmTileConfig.STANDARD_TILE_URL, source["tiles"]!!.jsonArray[0].jsonPrimitive.content)
        assertEquals(OsmTileConfig.ATTRIBUTION_TEXT, source["attribution"]!!.jsonPrimitive.content)
        assertTrue(OsmTileConfig.USER_AGENT.startsWith("GanjinehAndroid/"))
    }

    @Test
    fun `PropertyMarkerGeoJson excludes unavailable coordinates and preserves precision`() {
        val list = listOf(
            PropertyPreviewUiModel(
                id = "p-verified",
                title = "Verified",
                neighborhood = "گلسار",
                category = "آپارتمان",
                transactionType = "فروش",
                priceToman = 8_500_000_000L,
                areaSqm = 120,
                bedrooms = 2,
                relativeDate = "امروز",
                imageUrl = "",
                shortPriceLabel = "۸.۵ میلیارد",
                isApproximateLocation = false,
                latitude = 37.2952,
                longitude = 49.5753,
            ),
            PropertyPreviewUiModel(
                id = "p-approx",
                title = "Approx",
                neighborhood = "منظریه",
                category = "آپارتمان",
                transactionType = "فروش",
                priceToman = 6_200_000_000L,
                areaSqm = 95,
                bedrooms = 2,
                relativeDate = "دیروز",
                imageUrl = "",
                shortPriceLabel = "۶.۲ میلیارد",
                isApproximateLocation = true,
                latitude = 37.2665,
                longitude = 49.5892,
            ),
            PropertyPreviewUiModel(
                id = "p-unavail",
                title = "Unavailable",
                neighborhood = "رشتیان",
                category = "زمین",
                transactionType = "فروش",
                priceToman = 5_100_000_000L,
                areaSqm = 210,
                bedrooms = 0,
                relativeDate = "۶ روز پیش",
                imageUrl = "",
                shortPriceLabel = "۵.۱ میلیارد",
                isApproximateLocation = false,
                latitude = null,
                longitude = null,
            ),
        )

        val geoJson = PropertyMarkerGeoJson.buildFeatureCollectionJson(list, selectedPropertyId = "p-verified")
        val features = Json.parseToJsonElement(geoJson).jsonObject["features"]!!.jsonArray

        assertEquals(2, features.size)
        val f0Props = features[0].jsonObject["properties"]!!.jsonObject
        val f1Props = features[1].jsonObject["properties"]!!.jsonObject
        assertEquals("verified", f0Props["precision"]!!.jsonPrimitive.content)
        assertEquals("true", f0Props["selected"]!!.jsonPrimitive.content)
        assertEquals("approximate", f1Props["precision"]!!.jsonPrimitive.content)
        assertEquals("false", f1Props["selected"]!!.jsonPrimitive.content)
    }

    @Test
    fun `MapViewModel handles neighborhood filtering, map-list sync, and location states`() = runTest {
        val sample = DevSampleDataSource.sampleProperties(nowMs = 1_700_000_000_000L)
        val vm = MapViewModel(
            propertyRepository = FakeMapPropertyRepository(sample),
            favoritesRepository = FakeMapFavoritesRepository(),
            recentlyViewedRepository = FakeMapRecentlyViewedRepository(),
            computationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        // Neighborhood filter updates properties & camera target
        vm.onNeighborhoodSelected("گلسار")
        advanceUntilIdle()
        assertEquals("گلسار", vm.uiState.value.selectedNeighborhood)
        assertTrue(vm.uiState.value.properties.all { it.neighborhood.contains("گلسار") })
        assertEquals(37.2952, vm.uiState.value.cameraTarget?.latitude)

        // Clearing restores Rasht center
        vm.onNeighborhoodSelected(null)
        advanceUntilIdle()
        assertNull(vm.uiState.value.selectedNeighborhood)
        assertEquals(RashtMapDefaults.CENTER.latitude, vm.uiState.value.cameraTarget?.latitude)

        // Map <-> List synchronization
        vm.onToggleDisplayMode()
        advanceUntilIdle()
        assertEquals(MapDisplayMode.LIST, vm.uiState.value.displayMode)

        val targetProp = sample.first { it.id == "prop-3" }.toPreviewUiModel()
        vm.onListPropertySelected(targetProp)
        advanceUntilIdle()
        assertEquals(MapDisplayMode.MAP, vm.uiState.value.displayMode)
        assertEquals("prop-3", vm.uiState.value.selectedProperty?.id)
        assertEquals(37.2665, vm.uiState.value.cameraTarget?.latitude)

        // Location permission states
        vm.onLocationButtonClicked(hasPermission = false, servicesEnabled = true)
        advanceUntilIdle()
        assertEquals(LocationPermissionState.RATIONALE_VISIBLE, vm.uiState.value.locationPermissionState)

        vm.onLocationPermissionResult(granted = false, servicesEnabled = true)
        advanceUntilIdle()
        assertEquals(LocationPermissionState.DENIED, vm.uiState.value.locationPermissionState)

        vm.onLocationPermissionResult(granted = true, servicesEnabled = false)
        advanceUntilIdle()
        assertEquals(LocationPermissionState.SERVICES_DISABLED, vm.uiState.value.locationPermissionState)

        vm.onLocationPermissionResult(granted = true, servicesEnabled = true)
        advanceUntilIdle()
        assertEquals(LocationPermissionState.GRANTED, vm.uiState.value.locationPermissionState)

        vm.onUserLocationCenteringResult(false)
        advanceUntilIdle()
        assertEquals(LocationPermissionState.UNAVAILABLE, vm.uiState.value.locationPermissionState)
    }

    @Test
    fun `MapViewModel handles empty property results and map error state`() = runTest {
        val vm = MapViewModel(
            propertyRepository = FakeMapPropertyRepository(emptyList()),
            favoritesRepository = FakeMapFavoritesRepository(),
            recentlyViewedRepository = FakeMapRecentlyViewedRepository(),
            computationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        assertTrue(vm.uiState.value.properties.isEmpty())
        assertNull(vm.uiState.value.selectedProperty)

        vm.onMapLoadFailed("Network timeout")
        advanceUntilIdle()
        assertEquals("Network timeout", vm.uiState.value.mapErrorMessage)

        vm.onMapLoaded()
        advanceUntilIdle()
        assertNull(vm.uiState.value.mapErrorMessage)
        assertTrue(vm.uiState.value.isMapReady)
    }

    @Test
    fun `MapViewModel separates selection and overlay updates from full geoJson generation`() = runTest {
        val sample = DevSampleDataSource.sampleProperties(nowMs = 1_700_000_000_000L)
        val vm = MapViewModel(
            propertyRepository = FakeMapPropertyRepository(sample),
            favoritesRepository = FakeMapFavoritesRepository(),
            recentlyViewedRepository = FakeMapRecentlyViewedRepository(),
            computationDispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect()
        }
        advanceUntilIdle()

        val initialGeoJson = vm.uiState.value.geoJson
        val initialProperties = vm.uiState.value.properties

        vm.onMapLoaded()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.geoJson === initialGeoJson)
        assertTrue(vm.uiState.value.properties === initialProperties)

        vm.onMarkerSelected("prop-3")
        advanceUntilIdle()
        assertEquals("prop-3", vm.uiState.value.selectedProperty?.id)
        assertTrue(vm.uiState.value.selectedGeoJson.contains("prop-3"))
        assertTrue(vm.uiState.value.geoJson === initialGeoJson)
        assertTrue(vm.uiState.value.properties === initialProperties)
    }
}

private class FakeMapPropertyRepository(initial: List<Property>) : PropertyRepository {
    private val flow = MutableStateFlow(initial)
    override suspend fun ensureSeeded() = Unit
    override suspend fun syncFromRemote(page: Int, limit: Int): Result<Boolean> = Result.success(false)
    override fun observeProperties(): Flow<List<Property>> = flow
    override fun observeFilteredProperties(filter: PropertySearchFilter): Flow<List<Property>> =
        flow.map { PropertyFilterEngine.filterAndSort(it, filter) }
    override suspend fun getPropertyById(id: String): Property? = flow.value.firstOrNull { it.id == id }
}

private class FakeMapFavoritesRepository : FavoritesRepository {
    private val ids = MutableStateFlow<Set<String>>(emptySet())
    override fun observeFavoriteIds(): Flow<Set<String>> = ids
    override fun observeFavoriteProperties(): Flow<List<Property>> = MutableStateFlow(emptyList())
    override suspend fun toggleFavorite(propertyId: String) {
        ids.value = if (propertyId in ids.value) ids.value - propertyId else ids.value + propertyId
    }
}

private class FakeMapRecentlyViewedRepository : RecentlyViewedRepository {
    override fun observeRecentlyViewed(limit: Int): Flow<List<RecentlyViewedProperty>> = MutableStateFlow(emptyList())
    override suspend fun recordView(propertyId: String, timestampMs: Long) = Unit
    override suspend fun clearHistory() = Unit
}
