package ir.ganjineh.app.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

private val GanjinehLightColorScheme = lightColorScheme(
    primary = GanjinehColors.Primary,
    onPrimary = GanjinehColors.OnPrimary,
    secondary = GanjinehColors.Accent,
    onSecondary = GanjinehColors.OnAccent,
    secondaryContainer = GanjinehColors.AccentSoft,
    onSecondaryContainer = GanjinehColors.OnAccentSoft,
    background = GanjinehColors.Background,
    onBackground = GanjinehColors.OnBackground,
    surface = GanjinehColors.Surface,
    onSurface = GanjinehColors.OnSurface,
    surfaceVariant = GanjinehColors.SurfaceContainerLow,
    onSurfaceVariant = GanjinehColors.OnSurfaceVariant,
    surfaceContainerLow = GanjinehColors.SurfaceContainerLow,
    surfaceContainer = GanjinehColors.SurfaceContainer,
    outline = GanjinehColors.Outline,
    outlineVariant = GanjinehColors.OutlineVariant,
    error = GanjinehColors.Error,
    onError = GanjinehColors.OnError,
)

@Composable
fun GanjinehTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = GanjinehLightColorScheme,
            typography = GanjinehTypography,
            shapes = GanjinehMaterialShapes,
            content = content,
        )
    }
}
