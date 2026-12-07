package ir.ganjineh.app.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Exact color tokens from the Stitch "RASHT Editorial Real Estate" design system.
 * Surfaces use clean 92-95% white opacity with hairline #E8E6E1 borders (no blur).
 */
object GanjinehColors {
    val Primary = Color(0xFF171717)
    val OnPrimary = Color(0xFFFFFFFF)

    val Background = Color(0xFFF6F5F2)
    val OnBackground = Color(0xFF171717)

    val Surface = Color(0xFFFFFFFF)
    val SurfaceTranslucent = Color(0xEBFFFFFF) // ~92% white opacity
    val SurfaceTranslucentHigh = Color(0xF2FFFFFF) // ~95% white opacity
    val OnSurface = Color(0xFF171717)

    val SurfaceContainerLow = Color(0xFFF2F1EE)
    val SurfaceContainer = Color(0xFFEBEAE6)
    val OnSurfaceVariant = Color(0xFF5E5F5C)
    val SecondaryText = Color(0xFF777777)

    val Outline = Color(0xFFE8E6E1)
    val OutlineVariant = Color(0xFFD5D3CD)

    val Accent = Color(0xFFA7B89B)
    val OnAccent = Color(0xFF171717)
    val AccentSoft = Color(0xFFD8E0D2)
    val OnAccentSoft = Color(0xFF171717)

    val Success = Color(0xFF64896D)
    val OnSuccess = Color(0xFF181818)
    val Warning = Color(0xFFD99B54)
    val OnWarning = Color(0xFF171717)
    val Error = Color(0xFFC65D57)
    val OnError = Color(0xFF131313)
}
