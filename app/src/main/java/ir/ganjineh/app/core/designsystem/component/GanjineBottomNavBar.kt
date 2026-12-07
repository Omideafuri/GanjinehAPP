package ir.ganjineh.app.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehMotion
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens

data class GanjinehNavTab(
    val route: Any,
    val label: String,
    val iconOutline: ImageVector,
    val iconFilled: ImageVector,
)

@Composable
fun GanjinehFloatingBottomBar(
    tabs: List<GanjinehNavTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 384.dp)
                .fillMaxWidth(),
            shape = GanjinehShapes.Xl,
            color = GanjinehColors.SurfaceTranslucentHigh,
            border = BorderStroke(1.dp, GanjinehColors.Outline),
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedIndex
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) GanjinehColors.AccentSoft else Color.Transparent,
                        animationSpec = tween(
                            durationMillis = GanjinehMotion.StateChangeDurationMs,
                            easing = GanjinehMotion.StateChangeEasing,
                        ),
                        label = "navPillColor",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) GanjinehColors.OnSurface else GanjinehColors.OnSurfaceVariant,
                        animationSpec = tween(
                            durationMillis = GanjinehMotion.StateChangeDurationMs,
                            easing = GanjinehMotion.StateChangeEasing,
                        ),
                        label = "navContentColor",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(GanjinehShapes.Md)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onTabSelected(index) },
                            )
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(GanjinehShapes.Full)
                                .background(pillColor)
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (selected) tab.iconFilled else tab.iconOutline,
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Text(
                            text = tab.label,
                            style = GanjinehTextTokens.LabelSm,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
