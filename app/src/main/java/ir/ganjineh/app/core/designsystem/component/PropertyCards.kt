package ir.ganjineh.app.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.common.formatArea
import ir.ganjineh.app.core.common.formatToman
import ir.ganjineh.app.core.common.toPersianDigits
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.designsystem.theme.tabularNums
import ir.ganjineh.app.core.model.NeighborhoodPreviewUiModel
import ir.ganjineh.app.core.model.PropertyPreviewUiModel

/**
 * Stitch `card-elevated`: used for Featured carousel (288.dp wide) and full-width Saved cards.
 */
@Composable
fun PropertyFeaturedCard(
    property: PropertyPreviewUiModel,
    onCardClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier,
    stackFooterVertically: Boolean = false,
    showComparableBadge: Boolean = false,
) {
    GanjineSurface(
        modifier = modifier,
        shape = GanjinehShapes.Lg,
        color = GanjinehColors.SurfaceTranslucentHigh,
        onClick = onCardClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(GanjinehColors.SurfaceContainerLow),
            ) {
                GanjineNetworkImage(
                    imageUrl = property.imageUrl,
                    contentDescription = property.title,
                    modifier = Modifier.fillMaxSize(),
                )

                // Top-left in RTL (= TopEnd) Favorite toggle button
                GanjineIconButton(
                    icon = if (property.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "ذخیره ملک",
                    onClick = onFavoriteClick,
                    size = 36.dp,
                    iconSize = 18.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                )

                // Bottom-right in RTL (= BottomStart) Transaction badge
                Surface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                    border = BorderStroke(1.dp, GanjinehColors.Outline),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                ) {
                    Text(
                        text = property.transactionType,
                        style = GanjinehTextTokens.LabelSm,
                        color = GanjinehColors.OnSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = property.title,
                            style = GanjinehTextTokens.TitleMd,
                            color = GanjinehColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = GanjinehColors.OnSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = property.neighborhood,
                                style = GanjinehTextTokens.BodyMd,
                                color = GanjinehColors.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (showComparableBadge && property.isComparable) {
                        Surface(
                            shape = GanjinehShapes.Sm,
                            color = GanjinehColors.AccentSoft,
                        ) {
                            Text(
                                text = "مناسب مقایسه",
                                style = GanjinehTextTokens.LabelSm,
                                color = GanjinehColors.OnAccentSoft,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)

                val metaText = "${formatArea(property.areaSqm)} | ${property.bedrooms.toString().toPersianDigits()} خواب"
                if (stackFooterVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = formatToman(property.priceToman),
                            style = GanjinehTextTokens.TitleMd.tabularNums(),
                            color = GanjinehColors.OnSurface,
                        )
                        Text(
                            text = "${formatArea(property.areaSqm)} · ${property.bedrooms.toString().toPersianDigits()} خواب",
                            style = GanjinehTextTokens.LabelMd.tabularNums(),
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatToman(property.priceToman),
                            style = GanjinehTextTokens.TitleMd.tabularNums(),
                            color = GanjinehColors.OnSurface,
                        )
                        Text(
                            text = metaText,
                            style = GanjinehTextTokens.LabelMd.tabularNums(),
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Stitch `card-interactive`: horizontal compact row card used in Home "تازه‌ترین آگهی‌ها".
 */
@Composable
fun PropertyCompactCard(
    property: PropertyPreviewUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GanjineSurface(
        modifier = modifier.fillMaxWidth(),
        shape = GanjinehShapes.Lg,
        color = GanjinehColors.SurfaceTranslucentHigh,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GanjineNetworkImage(
                imageUrl = property.imageUrl,
                contentDescription = property.title,
                modifier = Modifier
                    .size(80.dp)
                    .clip(GanjinehShapes.Md),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = property.title,
                    style = GanjinehTextTokens.TitleMd,
                    color = GanjinehColors.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${property.neighborhood} · ${formatArea(property.areaSqm)} · ${property.bedrooms.toString().toPersianDigits()} خواب",
                    style = GanjinehTextTokens.LabelMd.tabularNums(),
                    color = GanjinehColors.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatToman(property.priceToman),
                    style = GanjinehTextTokens.LabelLg.tabularNums(),
                    color = GanjinehColors.OnSurface,
                )
            }
        }
    }
}

/**
 * Stitch Search result card: 96.dp thumbnail, title, neighborhood, favorite toggle, divider, price & date.
 */
@Composable
fun PropertySearchResultCard(
    property: PropertyPreviewUiModel,
    onCardClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GanjineSurface(
        modifier = modifier.fillMaxWidth(),
        shape = GanjinehShapes.Lg,
        color = GanjinehColors.SurfaceTranslucentHigh,
        onClick = onCardClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GanjineNetworkImage(
                imageUrl = property.imageUrl,
                contentDescription = property.title,
                modifier = Modifier
                    .size(96.dp)
                    .clip(GanjinehShapes.Md),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = property.title,
                            style = GanjinehTextTokens.TitleMd,
                            color = GanjinehColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = property.neighborhood,
                            style = GanjinehTextTokens.LabelMd,
                            color = GanjinehColors.OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = if (property.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "ذخیره ملک",
                        tint = GanjinehColors.OnSurface,
                        modifier = Modifier
                            .size(22.dp)
                            .clickable(onClick = onFavoriteClick),
                    )
                }

                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatToman(property.priceToman),
                        style = GanjinehTextTokens.LabelLg.tabularNums(),
                        color = GanjinehColors.OnSurface,
                    )
                    Text(
                        text = "${formatArea(property.areaSqm)} · ${property.bedrooms.toString().toPersianDigits()} خواب · ${property.relativeDate}",
                        style = GanjinehTextTokens.LabelSm.tabularNums(),
                        color = GanjinehColors.OnSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Stitch Popular Neighborhood card: 112.dp width, 80.dp image, name + listing count.
 */
@Composable
fun NeighborhoodCard(
    neighborhood: NeighborhoodPreviewUiModel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GanjineSurface(
        modifier = modifier.width(112.dp),
        shape = GanjinehShapes.Lg,
        color = GanjinehColors.SurfaceTranslucentHigh,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            GanjineNetworkImage(
                imageUrl = neighborhood.imageUrl,
                contentDescription = "محله ${neighborhood.name}",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .clip(GanjinehShapes.Md),
            )
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = neighborhood.name,
                    style = GanjinehTextTokens.LabelLg,
                    color = GanjinehColors.OnSurface,
                    maxLines = 1,
                )
                Text(
                    text = "${neighborhood.listingCount.toString().toPersianDigits()} آگهی",
                    style = GanjinehTextTokens.LabelSm.tabularNums(),
                    color = GanjinehColors.OnSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Stitch `card-action`: Sage-green AI Discovery CTA card on Home screen.
 */
@Composable
fun AiDiscoveryCard(
    onStartAiSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GanjineSurface(
        modifier = modifier.fillMaxWidth(),
        shape = GanjinehShapes.Xl,
        color = GanjinehColors.AccentSoft,
        borderColor = GanjinehColors.Accent,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "ملک دلخواهت رو توصیف کن.",
                        style = GanjinehTextTokens.TitleLg,
                        color = GanjinehColors.OnAccentSoft,
                    )
                    Text(
                        text = "جستجوی هوشمند، متناسب با نیاز تو.",
                        style = GanjinehTextTokens.BodyMd,
                        color = GanjinehColors.OnSurfaceVariant,
                    )
                }

                GanjineIconButton(
                    icon = Icons.Outlined.AutoAwesome,
                    contentDescription = "جستجوی هوشمند",
                    onClick = onStartAiSearchClick,
                )
            }

            Surface(
                onClick = onStartAiSearchClick,
                shape = GanjinehShapes.Md,
                color = GanjinehColors.Primary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GanjinehSpacing.GutterSm),
                ) {
                    Text(
                        text = "شروع جستجوی هوشمند",
                        style = GanjinehTextTokens.LabelLg,
                        color = GanjinehColors.OnPrimary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                        tint = GanjinehColors.OnPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
