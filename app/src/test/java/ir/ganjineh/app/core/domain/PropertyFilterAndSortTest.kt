package ir.ganjineh.app.core.domain

import ir.ganjineh.app.core.data.DevSampleDataSource
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertySearchFilter
import ir.ganjineh.app.core.model.PropertySortOption
import ir.ganjineh.app.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PropertyFilterAndSortTest {

    private val sample = DevSampleDataSource.sampleProperties(nowMs = 1_700_000_000_000L)

    @Test
    fun `search matches title and description with Persian normalization`() {
        val results = PropertyFilterEngine.filterAndSort(
            sample,
            PropertySearchFilter(query = "آسانسور گلسار"),
        )
        assertTrue(results.any { it.id == "prop-1" })
        assertTrue(results.all { it.neighborhood.contains("گلسار") })
    }

    @Test
    fun `combined filters restrict category, transaction, price, area, bedrooms, and neighborhood`() {
        val filter = PropertySearchFilter(
            category = PropertyCategory.APARTMENT,
            transactionType = TransactionType.SALE,
            minPriceToman = 6_000_000_000L,
            maxPriceToman = 9_000_000_000L,
            minAreaSqm = 100,
            maxAreaSqm = 140,
            minBedrooms = 2,
            neighborhood = "گلسار",
        )
        val results = PropertyFilterEngine.filterAndSort(sample, filter)
        assertEquals(listOf("prop-1"), results.map { it.id })
    }

    @Test
    fun `sorting orders by newest, cheapest, most expensive, and largest area`() {
        val newest = PropertyFilterEngine.filterAndSort(
            sample,
            PropertySearchFilter(sortOption = PropertySortOption.NEWEST),
        )
        assertEquals("prop-1", newest.first().id)

        val cheapest = PropertyFilterEngine.filterAndSort(
            sample,
            PropertySearchFilter(sortOption = PropertySortOption.CHEAPEST),
        )
        assertEquals("prop-5", cheapest.first().id)

        val expensive = PropertyFilterEngine.filterAndSort(
            sample,
            PropertySearchFilter(sortOption = PropertySortOption.MOST_EXPENSIVE),
        )
        assertEquals("prop-2", expensive.first().id)

        val largest = PropertyFilterEngine.filterAndSort(
            sample,
            PropertySearchFilter(sortOption = PropertySortOption.LARGEST_AREA),
        )
        assertEquals("prop-2", largest.first().id)
    }

    @Test
    fun `comparison use case computes price per sqm, largest area, and differences`() {
        val useCase = PropertyComparisonUseCase()
        val pair = sample.filter { it.id == "prop-1" || it.id == "prop-2" }
        val result = useCase(pair)

        assertEquals(2, result.properties.size)
        assertEquals("prop-2", result.largestAreaPropertyId)
        assertEquals("prop-1", result.lowestPricePropertyId)
        assertEquals("prop-2", result.minPricePerSqmPropertyId)
        assertEquals(3_900_000_000L, result.priceDifferenceToman)
        assertEquals(120, result.areaDifferenceSqm)
    }
}
