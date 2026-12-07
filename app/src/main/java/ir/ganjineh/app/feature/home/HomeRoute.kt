package ir.ganjineh.app.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ganjineh.app.core.designsystem.component.AiDiscoveryCard
import ir.ganjineh.app.core.designsystem.component.GanjineFilterChip
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineNetworkImage
import ir.ganjineh.app.core.designsystem.component.GanjineSearchBar
import ir.ganjineh.app.core.designsystem.component.NeighborhoodCard
import ir.ganjineh.app.core.designsystem.component.PropertyCompactCard
import ir.ganjineh.app.core.designsystem.component.PropertyFeaturedCard
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.model.DevSampleFixtures

@Composable
fun HomeRoute(
    onNavigateToSearch: () -> Unit,
    onNavigateToMap: () -> Unit,
    onNavigateToProfile: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = GanjinehSpacing.BottomNavClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(GanjinehSpacing.Section),
    ) {
        // 1. Top App Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GanjinehSpacing.PageMargin),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GanjineIconButton(
                        icon = Icons.Outlined.Menu,
                        contentDescription = "منو",
                        onClick = {},
                    )
                    Column {
                        Text(
                            text = "سلام، ${uiState.userName}",
                            style = GanjinehTextTokens.LabelMd,
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                        Text(
                            text = uiState.cityLabel,
                            style = GanjinehTextTokens.TitleMd,
                            color = GanjinehColors.OnSurface,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GanjineIconButton(
                        icon = Icons.Outlined.Notifications,
                        contentDescription = "اعلان‌ها",
                        showBadgeDot = true,
                        onClick = onNavigateToProfile,
                    )
                    Surface(
                        onClick = onNavigateToProfile,
                        shape = GanjinehShapes.Full,
                        border = BorderStroke(1.dp, GanjinehColors.Outline),
                        modifier = Modifier.size(40.dp),
                    ) {
                        GanjineNetworkImage(
                            imageUrl = uiState.avatarUrl,
                            contentDescription = uiState.userName,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(GanjinehShapes.Full),
                        )
                    }
                }
            }
        }

        // 2. Editorial Headline
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = GanjinehSpacing.PageMargin),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "خانه‌ای که دنبالش هستی، اینجاست.",
                    style = GanjinehTextTokens.DisplayLgMobile,
                    color = GanjinehColors.OnBackground,
                )
                Text(
                    text = "فرصت‌های ملکی رشت را هوشمندانه پیدا کن.",
                    style = GanjinehTextTokens.BodyMd,
                    color = GanjinehColors.OnSurfaceVariant,
                )
            }
        }

        // 3. Main Search Field
        item {
            GanjineSearchBar(
                query = uiState.searchQuery,
                onQueryChange = viewModel::onSearchQueryChanged,
                placeholder = "محله، نوع ملک یا بودجه‌ات را جستجو کن...",
                onFilterClick = onNavigateToSearch,
                onSearchSubmit = onNavigateToSearch,
                modifier = Modifier.padding(horizontal = GanjinehSpacing.PageMargin),
            )
        }

        // 4. Horizontal Category Selector
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = GanjinehSpacing.PageMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(DevSampleFixtures.homeCategories, key = { it }) { category ->
                    GanjineFilterChip(
                        label = category,
                        selected = category == uiState.selectedCategory,
                        onClick = { viewModel.onCategorySelected(category) },
                    )
                }
            }
        }

        // 5. Featured Properties
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = "ملک‌های منتخب",
                    actionLabel = "مشاهده همه",
                    onActionClick = onNavigateToSearch,
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = GanjinehSpacing.PageMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.featuredProperties, key = { it.id }) { property ->
                        PropertyFeaturedCard(
                            property = property,
                            onCardClick = { viewModel.onPropertyViewed(property.id) },
                            onFavoriteClick = { viewModel.onToggleFavorite(property.id) },
                            stackFooterVertically = property.id == "prop-2",
                            modifier = Modifier.width(288.dp),
                        )
                    }
                }
            }
        }

        // 6. Popular Neighborhoods
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(
                    title = "محله‌های پرطرفدار",
                    actionLabel = "نمایش روی نقشه",
                    onActionClick = onNavigateToMap,
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = GanjinehSpacing.PageMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.neighborhoods, key = { it.id }) { neighborhood ->
                        NeighborhoodCard(
                            neighborhood = neighborhood,
                            onClick = onNavigateToSearch,
                        )
                    }
                }
            }
        }

        // 7. AI Discovery Card
        item {
            AiDiscoveryCard(
                onStartAiSearchClick = onNavigateToSearch,
                modifier = Modifier.padding(horizontal = GanjinehSpacing.PageMargin),
            )
        }

        // 8. Latest Properties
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
                        text = "تازه‌ترین آگهی‌ها",
                        style = GanjinehTextTokens.TitleLg,
                        color = GanjinehColors.OnBackground,
                    )
                    Text(
                        text = "همه آگهی‌ها",
                        style = GanjinehTextTokens.LabelMd,
                        color = GanjinehColors.OnSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onNavigateToSearch),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    uiState.latestProperties.forEach { property ->
                        key(property.id) {
                            PropertyCompactCard(
                                property = property,
                                onClick = { viewModel.onPropertyViewed(property.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String,
    onActionClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GanjinehSpacing.PageMargin),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = GanjinehTextTokens.TitleLg,
            color = GanjinehColors.OnBackground,
        )
        Text(
            text = actionLabel,
            style = GanjinehTextTokens.LabelMd,
            color = GanjinehColors.OnSurfaceVariant,
            modifier = Modifier.clickable(onClick = onActionClick),
        )
    }
}
