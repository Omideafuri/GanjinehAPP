package ir.ganjineh.app.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes

/**
 * Clean, translucent surface matching the approved Phase 1 visual direction:
 * 92-95% white opacity, hairline #E8E6E1 border, and very light elevation without blur.
 */
@Composable
fun GanjineSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GanjinehShapes.Lg,
    color: Color = GanjinehColors.SurfaceTranslucent,
    borderColor: Color = GanjinehColors.Outline,
    shadowElevation: Dp = 2.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            color = color,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadowElevation,
        ) {
            Box(content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = color,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadowElevation,
        ) {
            Box(content = content)
        }
    }
}
