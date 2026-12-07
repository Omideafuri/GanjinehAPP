package ir.ganjineh.app.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehMotion
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens

@Composable
fun GanjineFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) GanjinehColors.Primary else GanjinehColors.SurfaceTranslucent,
        animationSpec = tween(
            durationMillis = GanjinehMotion.StateChangeDurationMs,
            easing = GanjinehMotion.StateChangeEasing,
        ),
        label = "chipContainerColor",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) GanjinehColors.OnPrimary else GanjinehColors.OnSurface,
        animationSpec = tween(
            durationMillis = GanjinehMotion.StateChangeDurationMs,
            easing = GanjinehMotion.StateChangeEasing,
        ),
        label = "chipContentColor",
    )

    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = GanjinehShapes.Sm,
        color = containerColor,
        border = if (selected) null else BorderStroke(1.dp, GanjinehColors.Outline),
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Text(
            text = label,
            style = GanjinehTextTokens.LabelLg,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            maxLines = 1,
        )
    }
}
