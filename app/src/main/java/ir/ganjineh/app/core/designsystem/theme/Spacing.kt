package ir.ganjineh.app.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.ui.unit.dp

object GanjinehSpacing {
    val GutterXs = 4.dp
    val GutterSm = 8.dp
    val GutterMd = 12.dp
    val GutterLg = 16.dp
    val GutterXl = 20.dp
    val Section = 24.dp
    val PageMargin = 20.dp
    val BottomNavClearance = 96.dp
}

object GanjinehMotion {
    const val StateChangeDurationMs = 120
    const val SurfaceEnterDurationMs = 240
    const val SurfaceExitDurationMs = 160

    val StateChangeEasing = EaseOut
    val SurfaceEnterEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val SurfaceExitEasing = CubicBezierEasing(0.3f, 0f, 1f, 1f)
}
