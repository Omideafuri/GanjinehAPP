package ir.ganjineh.app.feature.map

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ganjineh.app.core.common.formatArea
import ir.ganjineh.app.core.common.formatToman
import ir.ganjineh.app.core.common.toAsciiDigits
import ir.ganjineh.app.core.common.toPersianDigits
import ir.ganjineh.app.core.designsystem.component.GanjineFilterChip
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineNetworkImage
import ir.ganjineh.app.core.designsystem.component.GanjineSurface
import ir.ganjineh.app.core.designsystem.component.PropertySearchResultCard
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.designsystem.theme.tabularNums
import ir.ganjineh.app.core.model.PropertyCategory
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.TransactionType
import ir.ganjineh.app.feature.map.components.MapAttribution

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapRoute(
    onNavigateToSearch: () -> Unit,
    isActive: Boolean = true,
    viewModel: MapViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showFilterSheet by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.any { it }
        viewModel.onLocationPermissionResult(
            granted = granted,
            servicesEnabled = MapLocationManager.isLocationServiceEnabled(context),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
    ) {
        if (uiState.displayMode == MapDisplayMode.MAP) {
            // 1. Real Standard OpenStreetMap via MapLibre Native
            MapViewContainer(
                geoJson = uiState.geoJson,
                selectedGeoJson = uiState.selectedGeoJson,
                cameraTarget = uiState.cameraTarget,
                recenterUserLocationNonce = uiState.recenterUserLocationNonce,
                isActive = isActive,
                onMarkerClick = viewModel::onMarkerSelected,
                onMapLoaded = viewModel::onMapLoaded,
                onMapLoadFailed = viewModel::onMapLoadFailed,
                onUserLocationResult = viewModel::onUserLocationCenteringResult,
                modifier = Modifier.fillMaxSize(),
            )

            if (!uiState.isMapReady && uiState.mapErrorMessage == null) {
                LinearProgressIndicator(
                    color = GanjinehColors.Primary,
                    trackColor = GanjinehColors.SurfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }
        } else {
            // List Mode synchronized with active filters & neighborhood
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(GanjinehColors.Background),
                contentPadding = PaddingValues(
                    top = 156.dp,
                    bottom = GanjinehSpacing.BottomNavClearance,
                    start = GanjinehSpacing.PageMargin,
                    end = GanjinehSpacing.PageMargin,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (uiState.properties.isEmpty()) {
                    item {
                        GanjineSurface(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "ملکی با این فیلترها در این محدوده یافت نشد.",
                                style = GanjinehTextTokens.BodyMd,
                                color = GanjinehColors.OnSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(uiState.properties, key = { it.id }) { property ->
                        PropertySearchResultCard(
                            property = property,
                            onCardClick = { viewModel.onListPropertySelected(property) },
                            onFavoriteClick = { viewModel.onToggleFavorite(property.id) },
                        )
                    }
                }
            }
        }

        // 2. Floating Map Header (Search, Filter, Scope Switcher, Neighborhood Chips)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = GanjinehSpacing.PageMargin, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GanjineSurface(
                    modifier = Modifier.weight(1f),
                    shape = GanjinehShapes.Md,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 11.dp),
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
                            if (uiState.searchQuery.isEmpty()) {
                                Text(
                                    text = "جستجو در محله‌های رشت",
                                    style = GanjinehTextTokens.BodyMd,
                                    color = GanjinehColors.OnSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = uiState.searchQuery,
                                onValueChange = viewModel::onSearchQueryChanged,
                                singleLine = true,
                                textStyle = GanjinehTextTokens.BodyMd.copy(color = GanjinehColors.OnSurface),
                                cursorBrush = SolidColor(GanjinehColors.Primary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                GanjineSurface(
                    onClick = { showFilterSheet = true },
                    shape = GanjinehShapes.Md,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "فیلترهای نقشه",
                            tint = GanjinehColors.OnSurface,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GanjineSurface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf("کل رشت", "محله‌ها", "محدوده فعلی").forEach { scope ->
                            val isSelected = scope == uiState.selectedScope
                            Surface(
                                onClick = { viewModel.onScopeSelected(scope) },
                                shape = GanjinehShapes.Sm,
                                color = if (isSelected) GanjinehColors.Primary else Color.Transparent,
                            ) {
                                Text(
                                    text = scope,
                                    style = GanjinehTextTokens.LabelSm,
                                    color = if (isSelected) GanjinehColors.OnPrimary else GanjinehColors.OnSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }

                GanjineSurface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                ) {
                    val countText = "${uiState.properties.size.toString().toPersianDigits()} ملک"
                    Text(
                        text = countText,
                        style = GanjinehTextTokens.LabelSm.tabularNums(),
                        color = GanjinehColors.OnSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            if (uiState.selectedScope == "محله‌ها" || uiState.selectedNeighborhood != null) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        GanjineFilterChip(
                            label = "همه محله‌ها",
                            selected = uiState.selectedNeighborhood == null,
                            onClick = { viewModel.onNeighborhoodSelected(null) },
                        )
                    }
                    items(RashtNeighborhoodRefs.ALL, key = { it.id }) { ref ->
                        GanjineFilterChip(
                            label = ref.nameFa,
                            selected = uiState.selectedNeighborhood == ref.nameFa,
                            onClick = {
                                val next = if (uiState.selectedNeighborhood == ref.nameFa) null else ref.nameFa
                                viewModel.onNeighborhoodSelected(next)
                            },
                        )
                    }
                }
            }

            uiState.mapErrorMessage?.let { err ->
                GanjineSurface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                    borderColor = GanjinehColors.Error,
                ) {
                    Text(
                        text = "خطا در بارگذاری کاشی‌های نقشه: $err",
                        style = GanjinehTextTokens.LabelSm,
                        color = GanjinehColors.Error,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            val locationNotice = when (uiState.locationPermissionState) {
                LocationPermissionState.DENIED -> "دسترسی موقعیت مکانی رد شد. می‌توانید از بخش محله‌ها استفاده کنید."
                LocationPermissionState.SERVICES_DISABLED -> "سرویس موقعیت مکانی (GPS) دستگاه غیرفعال است."
                LocationPermissionState.UNAVAILABLE -> "دریافت موقعیت مکانی فعلی امکان‌پذیر نشد."
                else -> null
            }
            locationNotice?.let { notice ->
                GanjineSurface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.SurfaceTranslucentHigh,
                    onClick = viewModel::onDismissLocationNotice,
                ) {
                    Text(
                        text = notice,
                        style = GanjinehTextTokens.LabelSm,
                        color = GanjinehColors.OnSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // 3. Floating Map Controls + Attribution + Bottom Property Preview Card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = GanjinehSpacing.PageMargin,
                    end = GanjinehSpacing.PageMargin,
                    bottom = GanjinehSpacing.BottomNavClearance,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                if (uiState.displayMode == MapDisplayMode.MAP) {
                    MapAttribution()
                } else {
                    Box(modifier = Modifier)
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.displayMode == MapDisplayMode.MAP) {
                        GanjineIconButton(
                            icon = Icons.Outlined.MyLocation,
                            contentDescription = "موقعیت فعلی من",
                            onClick = {
                                viewModel.onLocationButtonClicked(
                                    hasPermission = MapLocationManager.hasLocationPermission(context),
                                    servicesEnabled = MapLocationManager.isLocationServiceEnabled(context),
                                )
                            },
                        )
                    }

                    GanjineSurface(
                        onClick = viewModel::onToggleDisplayMode,
                        shape = GanjinehShapes.Full,
                        color = GanjinehColors.SurfaceTranslucentHigh,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (uiState.displayMode == MapDisplayMode.MAP) {
                                    Icons.AutoMirrored.Outlined.FormatListBulleted
                                } else {
                                    Icons.Outlined.Map
                                },
                                contentDescription = null,
                                tint = GanjinehColors.OnSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (uiState.displayMode == MapDisplayMode.MAP) "فهرست" else "نقشه",
                                style = GanjinehTextTokens.LabelMd,
                                color = GanjinehColors.OnSurface,
                            )
                        }
                    }
                }
            }

            if (uiState.displayMode == MapDisplayMode.MAP) {
                uiState.selectedProperty?.let { property ->
                    MapBottomPreviewCard(
                        property = property,
                        isFavorite = property.isFavorite,
                        onFavoriteClick = { viewModel.onToggleFavorite(property.id) },
                    )
                }
            }
        }
    }

    if (uiState.locationPermissionState == LocationPermissionState.RATIONALE_VISIBLE) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissLocationNotice,
            title = {
                Text("دسترسی به موقعیت مکانی", style = GanjinehTextTokens.TitleMd)
            },
            text = {
                Text(
                    "برای نمایش موقعیت فعلی شما روی نقشه رشت و یافتن املاک نزدیک، اجازه دسترسی به موقعیت مکانی نیاز است. موقعیت شما ذخیره یا به سرور ارسال نمی‌شود.",
                    style = GanjinehTextTokens.BodyMd,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        permissionLauncher.launch(MapLocationManager.LOCATION_PERMISSIONS)
                    },
                ) {
                    Text("اجازه می‌دهم", style = GanjinehTextTokens.LabelLg)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissLocationNotice) {
                    Text("انصراف", style = GanjinehTextTokens.LabelLg)
                }
            },
        )
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState,
            shape = GanjinehShapes.Sheet,
            containerColor = GanjinehColors.SurfaceTranslucentHigh,
            dragHandle = null,
        ) {
            MapFilterSheetContent(
                onApply = { deal, type, minP, maxP, minA, beds ->
                    viewModel.onApplyFilter(deal, type, minP, maxP, minA, beds)
                    showFilterSheet = false
                },
                onClear = {
                    viewModel.onClearFilter()
                    showFilterSheet = false
                },
                onDismiss = { showFilterSheet = false },
            )
        }
    }
}

@Composable
private fun MapBottomPreviewCard(
    property: PropertyPreviewUiModel,
    isFavorite: Boolean,
    onFavoriteClick: () -> Unit,
) {
    GanjineSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = GanjinehShapes.Lg,
        color = GanjinehColors.SurfaceTranslucentHigh,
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
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = property.title,
                        style = GanjinehTextTokens.TitleMd,
                        color = GanjinehColors.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "ذخیره ملک",
                        tint = GanjinehColors.OnSurface,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onFavoriteClick),
                    )
                }

                Text(
                    text = "${formatArea(property.areaSqm)} · ${property.neighborhood.substringBefore("،")}",
                    style = GanjinehTextTokens.LabelMd.tabularNums(),
                    color = GanjinehColors.OnSurfaceVariant,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatToman(property.priceToman),
                        style = GanjinehTextTokens.LabelLg.tabularNums(),
                        color = GanjinehColors.OnSurface,
                    )
                    Surface(
                        shape = GanjinehShapes.Sm,
                        color = GanjinehColors.SurfaceContainerLow,
                    ) {
                        Text(
                            text = property.locationPrecisionLabel,
                            style = GanjinehTextTokens.LabelSm,
                            color = GanjinehColors.OnSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapFilterSheetContent(
    onApply: (TransactionType, PropertyCategory, Long?, Long?, Int?, Int?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedDeal by remember { mutableStateOf(TransactionType.ALL) }
    var selectedType by remember { mutableStateOf(PropertyCategory.ALL) }
    var minPrice by remember { mutableStateOf("") }
    var maxPrice by remember { mutableStateOf("") }
    var minArea by remember { mutableStateOf("") }
    var bedrooms by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 40.dp, height = 4.dp)
                .clip(GanjinehShapes.Full)
                .background(GanjinehColors.OutlineVariant),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "فیلترهای نقشه رشت",
                style = GanjinehTextTokens.TitleLg,
                color = GanjinehColors.OnSurface,
            )
            GanjineIconButton(
                icon = Icons.Outlined.Close,
                contentDescription = "بستن",
                containerColor = GanjinehColors.SurfaceContainerLow,
                size = 36.dp,
                onClick = onDismiss,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("فروش یا اجاره", style = GanjinehTextTokens.LabelLg, color = GanjinehColors.OnSurface)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(TransactionType.ALL, TransactionType.SALE, TransactionType.RENT, TransactionType.PRE_SALE).forEach { deal ->
                    GanjineFilterChip(
                        label = deal.labelFa,
                        selected = deal == selectedDeal,
                        onClick = { selectedDeal = deal },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("نوع ملک", style = GanjinehTextTokens.LabelLg, color = GanjinehColors.OnSurface)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    PropertyCategory.ALL,
                    PropertyCategory.APARTMENT,
                    PropertyCategory.HOUSE_VILLA,
                    PropertyCategory.LAND,
                    PropertyCategory.SHOP_COMMERCIAL,
                ).forEach { type ->
                    GanjineFilterChip(
                        label = type.labelFa,
                        selected = type == selectedType,
                        onClick = { selectedType = type },
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilterInputBox(
                label = "حداقل قیمت (تومان)",
                value = minPrice,
                onValueChange = { minPrice = it },
                modifier = Modifier.weight(1f),
            )
            FilterInputBox(
                label = "حداکثر قیمت (تومان)",
                value = maxPrice,
                onValueChange = { maxPrice = it },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilterInputBox(
                label = "متراژ از",
                value = minArea,
                onValueChange = { minArea = it },
                modifier = Modifier.weight(1f),
            )
            FilterInputBox(
                label = "تعداد اتاق",
                value = bedrooms,
                onValueChange = { bedrooms = it },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                onClick = {
                    onApply(
                        selectedDeal,
                        selectedType,
                        minPrice.toAsciiDigits().replace(",", "").toLongOrNull(),
                        maxPrice.toAsciiDigits().replace(",", "").toLongOrNull(),
                        minArea.toAsciiDigits().filter(Char::isDigit).toIntOrNull(),
                        bedrooms.toAsciiDigits().filter(Char::isDigit).toIntOrNull(),
                    )
                },
                shape = GanjinehShapes.Md,
                color = GanjinehColors.Primary,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "اعمال فیلترها",
                        style = GanjinehTextTokens.LabelLg,
                        color = GanjinehColors.OnPrimary,
                    )
                }
            }

            GanjineSurface(
                onClick = onClear,
                shape = GanjinehShapes.Md,
                color = GanjinehColors.SurfaceTranslucentHigh,
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "پاک کردن",
                        style = GanjinehTextTokens.LabelLg,
                        color = GanjinehColors.OnSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterInputBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = GanjinehTextTokens.LabelMd,
            color = GanjinehColors.OnSurfaceVariant,
        )
        Surface(
            shape = GanjinehShapes.Md,
            color = GanjinehColors.SurfaceContainerLow,
            border = BorderStroke(1.dp, GanjinehColors.Outline),
        ) {
            BasicTextField(
                value = value.toPersianDigits(),
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = GanjinehTextTokens.BodyMd.tabularNums().copy(color = GanjinehColors.OnSurface),
                cursorBrush = SolidColor(GanjinehColors.Primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
}
