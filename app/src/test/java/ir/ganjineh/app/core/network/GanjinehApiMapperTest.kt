package ir.ganjineh.app.core.network

import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.TransactionType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GanjinehApiMapperTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Test
    fun `decodes paginated properties response and maps DTO to domain cleanly`() {
        val payload = """
            {
              "ok": true,
              "data": {
                "items": [
                  {
                    "id": "divar-123",
                    "source": "divar",
                    "externalId": "123",
                    "title": "آپارتمان در گلسار",
                    "description": "دو خوابه نوساز",
                    "category": "APARTMENT",
                    "transactionType": "SALE",
                    "priceToman": 8500000000,
                    "areaSqm": 120,
                    "bedrooms": 2,
                    "neighborhoodName": "گلسار",
                    "latitude": 37.295,
                    "longitude": 49.575,
                    "locationPrecision": "approximate",
                    "images": ["https://example.com/a.jpg"],
                    "features": ["آسانسور", "پارکینگ"],
                    "publishedAt": "2026-12-07T00:00:00Z",
                    "firstSeenAt": "2026-12-07T00:00:00Z",
                    "lastSeenAt": "2026-12-07T00:00:00Z",
                    "verificationStatus": "unverified",
                    "isSampleData": false,
                    "isFeatured": true,
                    "isComparable": true
                  }
                ],
                "page": 1,
                "limit": 20,
                "total": 1,
                "hasMore": false
              }
            }
        """.trimIndent()

        val decoded = json.decodeFromString<ApiResponse<PaginatedPropertiesDto>>(payload)
        assertTrue(decoded.ok)
        val item = decoded.data!!.items.first().toDomain()

        assertEquals("divar-123", item.id)
        assertEquals("divar", item.source)
        assertEquals(PropertyCategory.APARTMENT, item.category)
        assertEquals(TransactionType.SALE, item.transactionType)
        assertEquals(8_500_000_000L, item.priceToman)
        assertTrue(item.isApproximateLocation)
        assertFalse(item.isSampleData)
    }

    @Test
    fun `masks coordinates when locationPrecision is unavailable and handles null price`() {
        val dto = PropertyRemoteDto(
            id = "prop-no-loc",
            source = "divar",
            title = "زمین در رشتیان",
            category = "LAND",
            transactionType = "SALE",
            priceToman = null,
            areaSqm = 200,
            neighborhoodName = "رشتیان",
            latitude = 37.28,
            longitude = 49.55,
            locationPrecision = "unavailable",
            publishedAt = "2026-12-07T00:00:00Z",
            firstSeenAt = "2026-12-07T00:00:00Z",
            lastSeenAt = "2026-12-07T00:00:00Z",
        )

        val domain = dto.toDomain()
        assertEquals(0L, domain.priceToman)
        assertNull(domain.latitude)
        assertNull(domain.longitude)
        assertFalse(domain.isApproximateLocation)
    }
}
