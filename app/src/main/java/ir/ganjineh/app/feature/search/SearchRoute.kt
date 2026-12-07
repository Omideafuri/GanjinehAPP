package ir.ganjineh.app.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ganjineh.app.core.common.toPersianDigits
import ir.ganjineh.app.core.designsystem.component.GanjineFilterChip
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineSearchBar
import ir.ganjineh.app.core.designsystem.component.GanjineSurface
import ir.ganjineh.app.core.designsystem.component.PropertySearchResultCard
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.designsystem.theme.tabularNums
import ir.ganjineh.app.core.model.DevSampleFixtures
import ir.ganjineh.app.core.model.PropertySortOption

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SearchRoute(
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 20.dp,
            bottom = GanjinehSpacing.BottomNavClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 1. Header & Search Input
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GanjinehSpacing.PageMargin),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "دنبال چی می‌گردی؟",
                        style = GanjinehTextTokens.HeadlineLg,
                        color = GanjinehColors.OnBackground,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GanjineIconButton(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "جستجوی هوشمند",
                            containerColor = GanjinehColors.AccentSoft,
                            onClick = viewModel::onOpenAiAssistant,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                        GanjineIconButton(
                            icon = Icons.Outlined.BookmarkAdd,
                            contentDescription = "ذخیره جستجو",
                            onClick = viewModel::onSaveCurrentSearch,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                    }
                }
                GanjineSearchBar(
                    query = uiState.filter.query,
                    onQueryChange = viewModel::onQueryChanged,
                    placeholder = "مثلاً: آپارتمان دوخوابه در گلسار...",
                    onFilterClick = viewModel::onClearFilters,
                )
            }
        }

        // 2. Suggested Searches
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GanjinehSpacing.PageMargin),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "جستجوهای پیشنهادی",
                    style = GanjinehTextTokens.LabelMd,
                    color = GanjinehColors.OnSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DevSampleFixtures.suggestedQueries.forEach { suggestion ->
                        GanjineSurface(
                            shape = GanjinehShapes.Sm,
                            color = GanjinehColors.SurfaceTranslucentHigh,
                            shadowElevation = 1.dp,
                            onClick = { viewModel.onQueryChanged(suggestion) },
                        ) {
                            Text(
                                text = suggestion,
                                style = GanjinehTextTokens.LabelMd,
                                color = GanjinehColors.OnSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        // 3. Active Filters + Sort Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GanjineSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = GanjinehSpacing.PageMargin),
                    shape = GanjinehShapes.Md,
                    color = GanjinehColors.SurfaceContainerLow,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(GanjinehShapes.Full)
                                    .background(GanjinehColors.Accent),
                            )
                            Text(
                                text = uiState.activeFilterSummary,
                                style = GanjinehTextTokens.LabelMd,
                                color = GanjinehColors.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Text(
                            text = "${uiState.results.size.toString().toPersianDigits()} نتیجه",
                            style = GanjinehTextTokens.LabelMd.tabularNums(),
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = GanjinehSpacing.PageMargin),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(PropertySortOption.entries, key = { it.name }) { sortOption ->
                        GanjineFilterChip(
                            label = sortOption.labelFa,
                            selected = sortOption == uiState.filter.sortOption,
                            onClick = { viewModel.onSortSelected(sortOption) },
                        )
                    }
                }
            }
        }

        // 4. Search Result Cards
        items(uiState.results, key = { it.id }) { property ->
            PropertySearchResultCard(
                property = property,
                onCardClick = { viewModel.onPropertyViewed(property.id) },
                onFavoriteClick = { viewModel.onToggleFavorite(property.id) },
                modifier = Modifier.padding(horizontal = GanjinehSpacing.PageMargin),
            )
        }
    }

    if (uiState.isAiSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = viewModel::onCloseAiAssistant,
            sheetState = sheetState,
            shape = GanjinehShapes.Sheet,
            containerColor = GanjinehColors.SurfaceTranslucentHigh,
            dragHandle = null,
        ) {
            AiAssistantSheetContent(
                aiStatus = uiState.aiStatus,
                messages = uiState.aiMessages,
                preview = uiState.aiPreview,
                errorMessage = uiState.aiErrorMessage,
                onSendQuery = viewModel::onSendAiQuery,
                onRemoveChip = viewModel::onRemovePreviewChip,
                onApplyPreview = viewModel::onApplyAiPreview,
                onSavePreviewAsSearch = viewModel::onSaveAiPreviewAsSavedSearch,
                onCancelPreview = viewModel::onCancelAiPreview,
                onClearConversation = viewModel::onClearAiConversation,
                onDismiss = viewModel::onCloseAiAssistant,
            )
        }
    }
}
