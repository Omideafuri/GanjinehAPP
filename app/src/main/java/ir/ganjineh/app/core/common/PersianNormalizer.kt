package ir.ganjineh.app.core.common

/**
 * Normalizes Persian and Arabic text for deterministic search matching:
 * - Converts Persian (۰-۹) and Arabic-Indic (٠-٩) digits to ASCII (0-9)
 * - Unifies Arabic letters (ي -> ی, ك -> ک, ة -> ه, أ/إ -> ا)
 * - Removes tatweel (ـ) and Arabic diacritics (\u064B-\u065F)
 * - Normalizes ZWNJ/directional marks to spaces and collapses multi-spaces
 * - Lowercases Latin characters
 */
object PersianNormalizer {
    private val DIACRITICS_REGEX = Regex("[\u064B-\u065F\u0670]")
    private val DIRECTIONAL_MARKS_REGEX = Regex("[\u200C\u200E\u200F]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""

        var text = input.toAsciiDigits()
            .replace('ي', 'ی')
            .replace('ى', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace("ـ", "")

        text = DIACRITICS_REGEX.replace(text, "")
        text = DIRECTIONAL_MARKS_REGEX.replace(text, " ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        return text.lowercase()
    }

    /**
     * Returns true if [haystack] contains all whitespace-separated tokens of [needle]
     * after Persian/Arabic normalization.
     */
    fun matchesTokens(haystack: String, needle: String): Boolean {
        val normNeedle = normalize(needle)
        if (normNeedle.isEmpty()) return true
        val normHaystack = normalize(haystack)
        val compactHaystack = normHaystack.replace(" ", "")
        val tokens = normNeedle.split(' ')
        return tokens.all { token ->
            normHaystack.contains(token) || compactHaystack.contains(token)
        }
    }
}
