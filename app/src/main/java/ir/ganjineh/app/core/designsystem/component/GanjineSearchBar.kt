package ir.ganjineh.app.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens

@Composable
fun GanjineSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    onFilterClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSearchSubmit: (() -> Unit)? = null,
) {
    GanjineSurface(
        modifier = modifier.fillMaxWidth(),
        shape = GanjinehShapes.Md,
        color = GanjinehColors.SurfaceTranslucentHigh,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = GanjinehColors.OnSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )

            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = GanjinehTextTokens.BodyMd,
                        color = GanjinehColors.OnSurfaceVariant,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = GanjinehTextTokens.BodyMd.copy(color = GanjinehColors.OnSurface),
                    cursorBrush = SolidColor(GanjinehColors.Primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSearchSubmit?.invoke() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(GanjinehShapes.Sm)
                    .background(GanjinehColors.SurfaceContainerLow)
                    .clickable(onClick = onFilterClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "فیلتر پیشرفته",
                    tint = GanjinehColors.OnSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
