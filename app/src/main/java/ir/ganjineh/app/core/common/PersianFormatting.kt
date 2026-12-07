package ir.ganjineh.app.core.common

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
private val ARABIC_DIGITS = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

/**
 * Converts ASCII and Arabic-Indic digits in this string to Persian digits (۰-۹).
 */
fun String.toPersianDigits(): String {
    if (isEmpty()) return this
    val sb = StringBuilder(length)
    for (ch in this) {
        when (ch) {
            in '0'..'9' -> sb.append(PERSIAN_DIGITS[ch - '0'])
            in '٠'..'٩' -> sb.append(PERSIAN_DIGITS[ch - '٠'])
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * Converts Persian/Arabic digits to ASCII digits (0-9) for numeric parsing and API queries.
 */
fun String.toAsciiDigits(): String {
    if (isEmpty()) return this
    val sb = StringBuilder(length)
    for (ch in this) {
        when {
            ch in '۰'..'۹' -> sb.append(('0'.code + (ch - '۰')).toChar())
            ch in '٠'..'٩' -> sb.append(('0'.code + (ch - '٠')).toChar())
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * Formats an integer amount in Iranian Toman with comma grouping and Persian digits.
 * Example: 8500000000L -> "۸,۵۰۰,۰۰۰,۰۰۰ تومان"
 */
fun formatToman(amount: Long, includeUnit: Boolean = true): String {
    val symbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
    }
    val formatted = DecimalFormat("#,###", symbols).format(amount).toPersianDigits()
    return if (includeUnit) "$formatted تومان" else formatted
}

/**
 * Formats area in square meters with Persian digits.
 * Example: 120 -> "۱۲۰ متر"
 */
fun formatArea(squareMeters: Int): String = "${squareMeters.toString().toPersianDigits()} متر"
