package ir.ganjineh.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianNormalizerTest {

    @Test
    fun `normalize unifies Arabic letters, removes diacritics and tatweel, and normalizes ZWNJ`() {
        val raw = "آپارتمان\u200C دوخوابه كلاسیک در گلسارِ رشت يزد"
        val normalized = PersianNormalizer.normalize(raw)
        assertEquals("آپارتمان دوخوابه کلاسیک در گلسار رشت یزد", normalized)
    }

    @Test
    fun `normalize converts Persian and Arabic digits to ASCII`() {
        assertEquals("2 خواب 120 متر", PersianNormalizer.normalize("۲ خواب ١٢٠ متر"))
    }

    @Test
    fun `matchesTokens matches across Persian and Arabic variants`() {
        val haystack = "آپارتمان دو‌خوابه نوساز در بلوار سمیه گلسار"
        assertTrue(PersianNormalizer.matchesTokens(haystack, "آپارتمان گلسار"))
        assertTrue(PersianNormalizer.matchesTokens(haystack, "گلسار دوخوابه"))
        assertFalse(PersianNormalizer.matchesTokens(haystack, "ویلا دیلمان"))
    }
}
