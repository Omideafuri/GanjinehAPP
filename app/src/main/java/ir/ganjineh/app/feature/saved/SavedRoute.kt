package ir.ganjineh.app.feature.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ganjineh.app.core.common.toPersianDigits
import ir.ganjineh.app.core.designsystem.component.GanjineFilterChip
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineSurface
import ir.ganjineh.app.core.designsystem.component.PropertyFeaturedCard
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.designsystem.theme.tabularNums

@Composable
fun SavedRoute(
    onNavigateToHome: () -> Unit,
    viewModel: SavedViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val collections = listOf(
        "ALL" to "همه (${uiState.totalSavedCount.toString().toPersianDigits()})",
        "GOLSAR" to "گلسار (${uiState.golsarCount.toString().toPersianDigits()})",
        "VILLA" to "ویلایی (${uiState.villaCount.toString().toPersianDigits()})",
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 20.dp,
            bottom = GanjinehSpacing.BottomNavClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GanjinehSpacing.PageMargin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "ملک‌های ذخیره‌شده",
                        style = GanjinehTextTokens.HeadlineLg,
                        color = GanjinehColors.OnBackground,
                    )
                    Text(
                        text = "${uiState.totalSavedCount.toString().toPersianDigits()} ملک در فهرست شما",
                        style = GanjinehTextTokens.BodyMd.tabularNums(),
                        color = GanjinehColors.OnSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GanjineIconButton(
                        icon = Icons.AutoMirrored.Outlined.Sort,
                        contentDescription = "مرتب‌سازی",
                        onClick = viewModel::onToggleSort,
                    )
                    GanjineSurface(
                        shape = GanjinehShapes.Sm,
                        color = GanjinehColors.SurfaceTranslucentHigh,
                        onClick = {},
                    ) {
                        val compCount = uiState.comparisonResult.properties.size.toString().toPersianDigits()
                        Text(
                            text = "مقایسه ($compCount)",
                            style = GanjinehTextTokens.LabelMd.tabularNums(),
                            color = GanjinehColors.OnSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }

        // 2. Collections Filter
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = GanjinehSpacing.PageMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(collections, key = { it.first }) { (key, label) ->
                    GanjineFilterChip(
                        label = label,
                        selected = key == uiState.selectedCollectionKey,
                        onClick = { viewModel.onCollectionSelected(key) },
                    )
                }
            }
        }

        // 3. Saved List or Empty State
        if (uiState.properties.isEmpty()) {
            item {
                SavedEmptyState(
                    onDiscoverClick = onNavigateToHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GanjinehSpacing.PageMargin, vertical = 48.dp),
                )
            }
        } else {
            items(uiState.properties, key = { it.id }) { property ->
                PropertyFeaturedCard(
                    property = property,
                    onCardClick = { viewModel.onPropertyViewed(property.id) },
                    onFavoriteClick = { viewModel.onRemoveFavorite(property.id) },
                    showComparableBadge = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GanjinehSpacing.PageMargin),
                )
            }
        }
    }
}

@Composable
fun SavedEmptyState(
    onDiscoverClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GanjineSurface(
            shape = GanjinehShapes.Full,
            color = GanjinehColors.SurfaceTranslucentHigh,
            modifier = Modifier.size(64.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = GanjinehColors.OnSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        Text(
            text = "هنوز ملکی ذخیره نکردی.",
            style = GanjinehTextTokens.TitleLg,
            color = GanjinehColors.OnBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "ملک‌های مورد علاقه‌ات رو اینجا نگه دار.",
            style = GanjinehTextTokens.BodyMd,
            color = GanjinehColors.OnSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Surface(
            onClick = onDiscoverClick,
            shape = GanjinehShapes.Md,
            color = GanjinehColors.Primary,
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text(
                text = "کشف ملک‌ها",
                style = GanjinehTextTokens.LabelLg,
                color = GanjinehColors.OnPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}
