package ir.ganjineh.app.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ir.ganjineh.app.R

val VazirmatnFontFamily = FontFamily(
    Font(resId = R.font.vazirmatn_regular, weight = FontWeight.Normal),
    Font(resId = R.font.vazirmatn_medium, weight = FontWeight.Medium),
    Font(resId = R.font.vazirmatn_semibold, weight = FontWeight.SemiBold),
    Font(resId = R.font.vazirmatn_bold, weight = FontWeight.Bold),
)

/**
 * Exact typography tokens from Stitch `rasht_design_system.md`.
 */
object GanjinehTextTokens {
    val DisplayLg = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 46.sp,
        letterSpacing = 0.sp,
    )
    val DisplayLgMobile = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp,
    )
    val HeadlineLg = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp,
    )
    val HeadlineMd = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    )
    val TitleLg = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp,
    )
    val TitleMd = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    )
    val BodyLg = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    )
    val BodyMd = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    )
    val LabelLg = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    )
    val LabelMd = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    )
    val LabelSm = TextStyle(
        fontFamily = VazirmatnFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.sp,
    )
}

fun TextStyle.tabularNums(): TextStyle = copy(fontFeatureSettings = "tnum")

val GanjinehTypography = Typography(
    displayLarge = GanjinehTextTokens.DisplayLg,
    displayMedium = GanjinehTextTokens.DisplayLgMobile,
    headlineLarge = GanjinehTextTokens.HeadlineLg,
    headlineMedium = GanjinehTextTokens.HeadlineMd,
    titleLarge = GanjinehTextTokens.TitleLg,
    titleMedium = GanjinehTextTokens.TitleMd,
    bodyLarge = GanjinehTextTokens.BodyLg,
    bodyMedium = GanjinehTextTokens.BodyMd,
    labelLarge = GanjinehTextTokens.LabelLg,
    labelMedium = GanjinehTextTokens.LabelMd,
    labelSmall = GanjinehTextTokens.LabelSm,
)
