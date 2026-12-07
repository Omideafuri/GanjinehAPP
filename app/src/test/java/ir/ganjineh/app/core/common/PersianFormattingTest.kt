package ir.ganjineh.app.core.common

import org.junit.Assert.assertEquals
import org.junit.Test

class PersianFormattingTest {

    @Test
    fun `toPersianDigits converts ASCII and Arabic digits`() {
        assertEquals("۱۲۳۴۵۶۷۸۹۰", "1234567890".toPersianDigits())
        assertEquals("۸,۵۰۰,۰۰۰,۰۰۰ تومان", "8,500,000,000 تومان".toPersianDigits())
        assertEquals("۱۲۳", "١٢٣".toPersianDigits())
    }

    @Test
    fun `toAsciiDigits converts Persian and Arabic digits`() {
        assertEquals("1234567890", "۱۲۳۴۵۶۷۸۹۰".toAsciiDigits())
        assertEquals("09114821904", "۰۹۱۱۴۸۲۱۹۰۴".toAsciiDigits())
    }

    @Test
    fun `formatToman formats amounts with Persian numerals and unit`() {
        assertEquals("۸,۵۰۰,۰۰۰,۰۰۰ تومان", formatToman(8_500_000_000L))
        assertEquals("۱۲۰,۰۰۰,۰۰۰", formatToman(120_000_000L, includeUnit = false))
    }

    @Test
    fun `formatArea formats square meters in Persian`() {
        assertEquals("۱۲۰ متر", formatArea(120))
    }
}
