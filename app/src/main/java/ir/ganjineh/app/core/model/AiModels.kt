package ir.ganjineh.app.core.model

import androidx.compose.runtime.Immutable
import ir.ganjineh.app.core.common.formatArea
import ir.ganjineh.app.core.common.formatToman
import ir.ganjineh.app.core.common.toPersianDigits

enum class AiStatus(val labelFa: String) {
    IDLE("آماده"),
    INTERPRETING("در حال تحلیل درخواست با هوش مصنوعی..."),
    PREVIEW_READY("فیلترهای پیشنهادی آماده و اعتبارسنجی شد"),
    RESULTS_RETRIEVED("نتایج تاییدشده بازیابی شد"),
    UNAVAILABLE("هوش مصنوعی در دسترس نیست — جستجوی عادی فعال است"),
}

@Immutable
data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isAiGenerated: Boolean = !isUser,
)

@Immutable
data class AiFilterPreviewChip(
    val key: String,
    val label: String,
)

@Immutable
data class AiInterpretationPreview(
    val intent: String,
    val filter: PropertySearchFilter,
    val chips: List<AiFilterPreviewChip>,
    val unsupportedRequirements: List<String> = emptyList(),
    val clarificationNeeded: Boolean = false,
    val clarificationQuestion: String? = null,
    val assistantMessage: String,
)

fun PropertySearchFilter.toPreviewChips(): List<AiFilterPreviewChip> {
    val chips = mutableListOf<AiFilterPreviewChip>()
    if (transactionType != TransactionType.ALL) {
        chips += AiFilterPreviewChip("transactionType", "نوع معامله: ${transactionType.labelFa}")
    }
    if (category != PropertyCategory.ALL) {
        chips += AiFilterPreviewChip("propertyType", "نوع ملک: ${category.labelFa}")
    }
    if (!neighborhood.isNullOrBlank()) {
        chips += AiFilterPreviewChip("neighborhood", "محله: $neighborhood")
    }
    if (minBedrooms != null) {
        chips += AiFilterPreviewChip("bedrooms", "اتاق خواب: ${minBedrooms.toString().toPersianDigits()}")
    }
    if (minPriceToman != null) {
        chips += AiFilterPreviewChip("minPrice", "حداقل قیمت: ${formatToman(minPriceToman)}")
    }
    if (maxPriceToman != null) {
        chips += AiFilterPreviewChip("maxPrice", "حداکثر قیمت: ${formatToman(maxPriceToman)}")
    }
    if (minAreaSqm != null) {
        chips += AiFilterPreviewChip("minArea", "حداقل متراژ: ${formatArea(minAreaSqm)}")
    }
    if (maxAreaSqm != null) {
        chips += AiFilterPreviewChip("maxArea", "حداکثر متراژ: ${formatArea(maxAreaSqm)}")
    }
    return chips
}

fun PropertySearchFilter.withoutChipKey(key: String): PropertySearchFilter = when (key) {
    "transactionType" -> copy(transactionType = TransactionType.ALL)
    "propertyType" -> copy(category = PropertyCategory.ALL)
    "neighborhood" -> copy(neighborhood = null)
    "bedrooms" -> copy(minBedrooms = null)
    "minPrice" -> copy(minPriceToman = null)
    "maxPrice" -> copy(maxPriceToman = null)
    "minArea" -> copy(minAreaSqm = null)
    "maxArea" -> copy(maxAreaSqm = null)
    else -> this
}
