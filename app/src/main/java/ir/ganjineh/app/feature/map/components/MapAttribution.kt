package ir.ganjineh.app.feature.map.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.feature.map.OsmTileConfig

@Composable
fun MapAttribution(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Surface(
        onClick = { uriHandler.openUri(OsmTileConfig.ATTRIBUTION_URL) },
        shape = GanjinehShapes.Sm,
        color = GanjinehColors.SurfaceTranslucentHigh,
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Text(
            text = OsmTileConfig.ATTRIBUTION_TEXT,
            style = GanjinehTextTokens.LabelSm,
            color = GanjinehColors.OnSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
