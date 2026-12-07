package ir.ganjineh.app.feature.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ir.ganjineh.app.core.common.toPersianDigits
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineNetworkImage
import ir.ganjineh.app.core.designsystem.component.GanjineSurface
import ir.ganjineh.app.core.designsystem.component.PropertyCompactCard
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehSpacing
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.designsystem.theme.tabularNums
import ir.ganjineh.app.core.notifications.GanjinehNotificationHelper

private enum class ProfileSheetMode {
    ACCOUNT,
    NOTIFICATION_CENTER,
    HISTORY,
    SAVED_SEARCHES,
    NOTIFICATIONS,
    DISPLAY,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRoute(
    onNavigateToMap: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSaved: () -> Unit = {},
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = uiState.preferences
    val session = uiState.authSession
    val context = LocalContext.current
    var hasNotificationPermission by remember {
        mutableStateOf(GanjinehNotificationHelper.hasNotificationPermission(context))
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }
    var activeSheet by remember { mutableStateOf<ProfileSheetMode?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = GanjinehSpacing.PageMargin,
            end = GanjinehSpacing.PageMargin,
            top = 24.dp,
            bottom = GanjinehSpacing.BottomNavClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 1. Profile Header Card
        item {
            GanjineSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GanjinehShapes.Xl,
                color = GanjinehColors.SurfaceTranslucentHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Surface(
                        shape = GanjinehShapes.Full,
                        border = BorderStroke(1.dp, GanjinehColors.Outline),
                        modifier = Modifier.size(64.dp),
                    ) {
                        GanjineNetworkImage(
                            imageUrl = uiState.avatarUrl,
                            contentDescription = if (session.isAuthenticated) session.displayName else "کاربر مهمان",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(GanjinehShapes.Full),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (session.isAuthenticated) session.displayName else "کاربر مهمان",
                            style = GanjinehTextTokens.HeadlineMd,
                            color = GanjinehColors.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (session.isAuthenticated) {
                                "${session.identifier.orEmpty()} · ${prefs.cityLabel}"
                            } else {
                                "حالت مهمان · ${prefs.cityLabel}"
                            },
                            style = GanjinehTextTokens.BodyMd.tabularNums(),
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }

                    GanjineIconButton(
                        icon = Icons.Outlined.Edit,
                        contentDescription = "مدیریت حساب کاربری",
                        containerColor = GanjinehColors.SurfaceContainerLow,
                        iconSize = 18.dp,
                        onClick = { activeSheet = ProfileSheetMode.ACCOUNT },
                    )
                }
            }
        }

        // 2. Group 1: Account & Discovery
        item {
            ProfileSectionGroup(title = "حساب و علاقه‌مندی‌ها") {
                ProfileRow(
                    icon = Icons.Outlined.Person,
                    title = if (session.isAuthenticated) "اطلاعات حساب" else "ورود یا ثبت‌نام",
                    trailingText = if (session.isAuthenticated) "متصل" else "مهمان",
                    onClick = { activeSheet = ProfileSheetMode.ACCOUNT },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "مرکز اعلان‌ها",
                    badgeCount = uiState.unreadNotificationCount.takeIf { it > 0 },
                    onClick = {
                        viewModel.onRefreshNotifications()
                        activeSheet = ProfileSheetMode.NOTIFICATION_CENTER
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.LocationOn,
                    title = "محله‌های مورد علاقه",
                    trailingText = prefs.favoriteNeighborhoods.joinToString("، "),
                    onClick = onNavigateToMap,
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                val totalSavedSearches = if (session.isAuthenticated && uiState.remoteSavedSearches.isNotEmpty()) {
                    uiState.remoteSavedSearches.size
                } else {
                    uiState.savedSearches.size
                }
                ProfileRow(
                    icon = Icons.Outlined.BookmarkBorder,
                    title = "جستجوهای ذخیره‌شده",
                    badgeCount = totalSavedSearches.takeIf { it > 0 },
                    onClick = { activeSheet = ProfileSheetMode.SAVED_SEARCHES },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = "ملک‌های مورد علاقه",
                    badgeCount = uiState.savedCount,
                    onClick = onNavigateToSaved,
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.History,
                    title = "تاریخچه بازدید",
                    badgeCount = uiState.recentlyViewed.size.takeIf { it > 0 },
                    onClick = { activeSheet = ProfileSheetMode.HISTORY },
                )
            }
        }

        // 3. Group 2: Preferences & Privacy
        item {
            ProfileSectionGroup(title = "تنظیمات برنامه") {
                ProfileRow(
                    icon = Icons.Outlined.Notifications,
                    title = "تنظیمات اعلان‌ها",
                    onClick = { activeSheet = ProfileSheetMode.NOTIFICATIONS },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.Tune,
                    title = "تنظیمات نمایش",
                    onClick = { activeSheet = ProfileSheetMode.DISPLAY },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.Shield,
                    title = "حریم خصوصی",
                    onClick = { activeSheet = ProfileSheetMode.ACCOUNT },
                )
                HorizontalDivider(thickness = 1.dp, color = GanjinehColors.Outline)
                ProfileRow(
                    icon = Icons.Outlined.Info,
                    title = "درباره برنامه",
                    trailingText = uiState.appVersion,
                    showChevron = false,
                    onClick = {},
                )
            }
        }
    }

    activeSheet?.let { mode ->
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.onClearAccountMessage()
                activeSheet = null
            },
            shape = GanjinehShapes.Sheet,
            containerColor = GanjinehColors.SurfaceTranslucentHigh,
        ) {
            when (mode) {
                ProfileSheetMode.ACCOUNT -> AccountSheetContent(
                    uiState = uiState,
                    onLogin = viewModel::onLogin,
                    onRegister = viewModel::onRegister,
                    onUpdateProfile = viewModel::onUpdateProfile,
                    onLogout = viewModel::onLogout,
                    onDeleteAccount = viewModel::onDeleteAccount,
                )

                ProfileSheetMode.NOTIFICATION_CENTER -> NotificationCenterSheetContent(
                    uiState = uiState,
                    onRefresh = viewModel::onRefreshNotifications,
                    onMarkRead = viewModel::onMarkNotificationRead,
                    onMarkAllRead = viewModel::onMarkAllNotificationsRead,
                    onDelete = viewModel::onDeleteNotification,
                )

                ProfileSheetMode.HISTORY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("تاریخچه بازدید", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
                            if (uiState.recentlyViewed.isNotEmpty()) {
                                Text(
                                    text = "پاک کردن",
                                    style = GanjinehTextTokens.LabelMd,
                                    color = GanjinehColors.Error,
                                    modifier = Modifier.clickable { viewModel.onClearViewingHistory() },
                                )
                            }
                        }
                        if (uiState.recentlyViewed.isEmpty()) {
                            Text(
                                text = "هنوز ملکی مشاهده نشده است.",
                                style = GanjinehTextTokens.BodyMd,
                                color = GanjinehColors.OnSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        } else {
                            uiState.recentlyViewed.forEach { property ->
                                PropertyCompactCard(property = property, onClick = { activeSheet = null })
                            }
                        }
                    }
                }

                ProfileSheetMode.SAVED_SEARCHES -> SavedSearchesSheetContent(
                    uiState = uiState,
                    onNavigateToSearch = {
                        activeSheet = null
                        onNavigateToSearch()
                    },
                    onDeleteLocal = viewModel::onDeleteSavedSearch,
                    onToggleRemote = viewModel::onToggleRemoteSavedSearch,
                    onUpdateRemoteFrequency = viewModel::onUpdateRemoteSavedSearchFrequency,
                    onDeleteRemote = viewModel::onDeleteRemoteSavedSearch,
                )

                ProfileSheetMode.NOTIFICATIONS -> NotificationSettingsSheetContent(
                    uiState = uiState,
                    hasNotificationPermission = hasNotificationPermission,
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onUpdateLocal = viewModel::onUpdateNotifications,
                    onUpdateRemote = viewModel::onUpdateRemoteNotificationPreferences,
                )

                ProfileSheetMode.DISPLAY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("تنظیمات نمایش", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
                        PreferenceSwitchRow(
                            title = "نمایش اعداد فارسی",
                            checked = prefs.usePersianNumerals,
                            onCheckedChange = { viewModel.onUpdateDisplay(it, prefs.compactCards) },
                        )
                        PreferenceSwitchRow(
                            title = "نمایش فشرده کارت‌ها",
                            checked = prefs.compactCards,
                            onCheckedChange = { viewModel.onUpdateDisplay(prefs.usePersianNumerals, it) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSheetContent(
    uiState: ProfileUiState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onUpdateProfile: (String, String?) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    val session = uiState.authSession
    var isRegisterMode by remember { mutableStateOf(false) }
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember(session.displayName) {
        mutableStateOf(if (session.isAuthenticated) session.displayName else "")
    }
    var contactPhone by remember(session.contactPhone) {
        mutableStateOf(session.contactPhone.orEmpty())
    }
    var confirmDelete by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!session.isAuthenticated) {
            Text("حساب کاربری گنجینه", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
            Text(
                text = "با ورود یا ثبت‌نام، ملک‌های ذخیره‌شده و جستجوهای شما به حساب کاربری منتقل می‌شوند و اعلان‌های هوشمند فعال می‌گردند.",
                style = GanjinehTextTokens.BodyMd,
                color = GanjinehColors.OnSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !isRegisterMode,
                    onClick = { isRegisterMode = false },
                    label = { Text("ورود") },
                )
                FilterChip(
                    selected = isRegisterMode,
                    onClick = { isRegisterMode = true },
                    label = { Text("ثبت‌نام") },
                )
            }
            if (isRegisterMode) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("نام نمایشی") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                value = identifier,
                onValueChange = { identifier = it },
                label = { Text("شماره موبایل یا ایمیل") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("رمز عبور") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            uiState.accountError?.let { err ->
                Text(err, style = GanjinehTextTokens.LabelMd, color = GanjinehColors.Error)
            }
            uiState.accountMessage?.let { msg ->
                Text(msg, style = GanjinehTextTokens.LabelMd, color = GanjinehColors.Primary)
            }
            Button(
                onClick = {
                    if (isRegisterMode) {
                        onRegister(identifier, password, displayName)
                    } else {
                        onLogin(identifier, password)
                    }
                },
                enabled = !uiState.isAccountBusy && identifier.isNotBlank() && password.length >= 6 &&
                    (!isRegisterMode || displayName.isNotBlank()),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (uiState.isAccountBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (isRegisterMode) "ساخت حساب و همگام‌سازی" else "ورود به حساب")
                }
            }
        } else {
            Text("اطلاعات حساب", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("نام نمایشی") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = contactPhone,
                onValueChange = { contactPhone = it },
                label = { Text("شماره تماس (اختیاری)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            uiState.accountError?.let { err ->
                Text(err, style = GanjinehTextTokens.LabelMd, color = GanjinehColors.Error)
            }
            uiState.accountMessage?.let { msg ->
                Text(msg, style = GanjinehTextTokens.LabelMd, color = GanjinehColors.Primary)
            }
            Button(
                onClick = { onUpdateProfile(displayName, contactPhone) },
                enabled = !uiState.isAccountBusy && displayName.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("ذخیره تغییرات پروفایل")
            }
            OutlinedButton(
                onClick = onLogout,
                enabled = !uiState.isAccountBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("خروج از حساب")
            }
            if (!confirmDelete) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GanjinehColors.Error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("حذف دائمی حساب کاربری")
                }
            } else {
                Button(
                    onClick = onDeleteAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = GanjinehColors.Error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("تأیید حذف دائمی حساب")
                }
            }
        }
    }
}

@Composable
private fun NotificationCenterSheetContent(
    uiState: ProfileUiState,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDelete: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("مرکز اعلان‌ها", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (uiState.unreadNotificationCount > 0) {
                    Icon(
                        imageVector = Icons.Outlined.DoneAll,
                        contentDescription = "خواندن همه",
                        tint = GanjinehColors.Primary,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onMarkAllRead),
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "بروزرسانی",
                    tint = GanjinehColors.OnSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable(onClick = onRefresh),
                )
            }
        }

        if (!uiState.authSession.isAuthenticated) {
            Text(
                text = "برای دریافت و مشاهده اعلان‌های شخصی‌سازی‌شده، ابتدا وارد حساب کاربری خود شوید.",
                style = GanjinehTextTokens.BodyMd,
                color = GanjinehColors.OnSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else if (uiState.notifications.isEmpty()) {
            Text(
                text = "هنوز اعلانی دریافت نکرده‌اید.",
                style = GanjinehTextTokens.BodyMd,
                color = GanjinehColors.OnSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            uiState.notifications.take(15).forEach { notif ->
                GanjineSurface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (notif.isRead) GanjinehColors.SurfaceContainerLow else GanjinehColors.AccentSoft,
                    onClick = { if (!notif.isRead) onMarkRead(notif.id) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = notif.title,
                                style = GanjinehTextTokens.BodyLg,
                                color = GanjinehColors.OnSurface,
                            )
                            Text(
                                text = notif.body,
                                style = GanjinehTextTokens.BodyMd,
                                color = GanjinehColors.OnSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "حذف اعلان",
                            tint = GanjinehColors.OnSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onDelete(notif.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedSearchesSheetContent(
    uiState: ProfileUiState,
    onNavigateToSearch: () -> Unit,
    onDeleteLocal: (Long) -> Unit,
    onToggleRemote: (String, Boolean) -> Unit,
    onUpdateRemoteFrequency: (String, String) -> Unit,
    onDeleteRemote: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("جستجوهای ذخیره‌شده", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)
        if (uiState.authSession.isAuthenticated && uiState.remoteSavedSearches.isNotEmpty()) {
            uiState.remoteSavedSearches.forEach { saved ->
                GanjineSurface(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToSearch,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = saved.title,
                                style = GanjinehTextTokens.BodyLg,
                                color = GanjinehColors.OnSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = saved.isEnabled,
                                onCheckedChange = { onToggleRemote(saved.id, it) },
                            )
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "حذف جستجو",
                                tint = GanjinehColors.OnSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(20.dp)
                                    .clickable { onDeleteRemote(saved.id) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("instant" to "فوری", "daily_digest" to "خلاصه روزانه").forEach { (key, label) ->
                                FilterChip(
                                    selected = saved.frequency == key,
                                    onClick = { onUpdateRemoteFrequency(saved.id, key) },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }
            }
        } else if (uiState.savedSearches.isEmpty()) {
            Text(
                text = "جستجویی ذخیره نشده است. از صفحه جستجو می‌توانید فیلترها را ذخیره کنید.",
                style = GanjinehTextTokens.BodyMd,
                color = GanjinehColors.OnSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        } else {
            uiState.savedSearches.forEach { saved ->
                GanjineSurface(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onNavigateToSearch,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = saved.title,
                            style = GanjinehTextTokens.BodyMd,
                            color = GanjinehColors.OnSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "حذف جستجو",
                            tint = GanjinehColors.OnSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .clickable { onDeleteLocal(saved.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationSettingsSheetContent(
    uiState: ProfileUiState,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onUpdateLocal: (Boolean, Boolean, Boolean) -> Unit,
    onUpdateRemote: (ir.ganjineh.app.core.network.NotificationPreferencesDto) -> Unit,
) {
    val prefs = uiState.preferences
    val remotePrefs = uiState.remoteNotificationPreferences
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("تنظیمات اعلان‌ها", style = GanjinehTextTokens.TitleLg, color = GanjinehColors.OnSurface)

        if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            GanjineSurface(
                modifier = Modifier.fillMaxWidth(),
                color = GanjinehColors.AccentSoft,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "مجوز اعلان سیستم غیرفعال است",
                        style = GanjinehTextTokens.LabelMd,
                        color = GanjinehColors.OnAccentSoft,
                    )
                    OutlinedButton(onClick = onRequestPermission) {
                        Text("فعال‌سازی")
                    }
                }
            }
        }

        PreferenceSwitchRow(
            title = "آگهی‌های جدید جستجوهای ذخیره‌شده",
            checked = if (uiState.authSession.isAuthenticated) remotePrefs.newMatchesEnabled else prefs.savedSearchAlertsEnabled,
            onCheckedChange = { enabled ->
                onUpdateLocal(prefs.notificationsEnabled, prefs.priceDropAlertsEnabled, enabled)
                if (uiState.authSession.isAuthenticated) {
                    onUpdateRemote(remotePrefs.copy(newMatchesEnabled = enabled))
                }
            },
        )
        PreferenceSwitchRow(
            title = "هشدار کاهش قیمت",
            checked = if (uiState.authSession.isAuthenticated) remotePrefs.priceDropsEnabled else prefs.priceDropAlertsEnabled,
            onCheckedChange = { enabled ->
                onUpdateLocal(prefs.notificationsEnabled, enabled, prefs.savedSearchAlertsEnabled)
                if (uiState.authSession.isAuthenticated) {
                    onUpdateRemote(remotePrefs.copy(priceDropsEnabled = enabled))
                }
            },
        )

        if (uiState.authSession.isAuthenticated) {
            PreferenceSwitchRow(
                title = "تغییر وضعیت آگهی‌های ذخیره‌شده",
                checked = remotePrefs.statusUpdatesEnabled,
                onCheckedChange = { enabled ->
                    onUpdateRemote(remotePrefs.copy(statusUpdatesEnabled = enabled))
                },
            )
            PreferenceSwitchRow(
                title = "ساعت سکوت (${remotePrefs.quietStartHhmm.toPersianDigits()} تا ${remotePrefs.quietEndHhmm.toPersianDigits()})",
                checked = remotePrefs.quietHoursEnabled,
                onCheckedChange = { enabled ->
                    onUpdateRemote(remotePrefs.copy(quietHoursEnabled = enabled))
                },
            )
            Text("تناوب ارسال", style = GanjinehTextTokens.LabelMd, color = GanjinehColors.OnSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("instant" to "فوری", "daily_digest" to "خلاصه روزانه", "disabled" to "غیرفعال").forEach { (key, label) ->
                    FilterChip(
                        selected = remotePrefs.frequency == key,
                        onClick = { onUpdateRemote(remotePrefs.copy(frequency = key)) },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = GanjinehTextTokens.BodyMd, color = GanjinehColors.OnSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ProfileSectionGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = GanjinehTextTokens.LabelMd,
            color = GanjinehColors.OnSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        GanjineSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = GanjinehShapes.Lg,
            color = GanjinehColors.SurfaceTranslucentHigh,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
private fun ProfileRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    trailingText: String? = null,
    badgeCount: Int? = null,
    showChevron: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = GanjinehColors.OnSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = GanjinehTextTokens.BodyLg,
                color = GanjinehColors.OnSurface,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (trailingText != null) {
                Text(
                    text = trailingText,
                    style = GanjinehTextTokens.LabelMd.tabularNums(),
                    color = GanjinehColors.OnSurfaceVariant,
                )
            }
            if (badgeCount != null) {
                Surface(
                    shape = GanjinehShapes.Sm,
                    color = GanjinehColors.AccentSoft,
                ) {
                    Text(
                        text = badgeCount.toString().toPersianDigits(),
                        style = GanjinehTextTokens.LabelSm.tabularNums(),
                        color = GanjinehColors.OnAccentSoft,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Outlined.ChevronLeft,
                    contentDescription = null,
                    tint = GanjinehColors.OnSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
