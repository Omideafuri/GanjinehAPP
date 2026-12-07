package ir.ganjineh.app.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.SavedSearchRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.datastore.AuthSessionState
import ir.ganjineh.app.core.model.DevSampleFixtures
import ir.ganjineh.app.core.model.PropertyPreviewUiModel
import ir.ganjineh.app.core.model.SavedSearch
import ir.ganjineh.app.core.model.UserPreferences
import ir.ganjineh.app.core.model.toPreviewUiModel
import ir.ganjineh.app.core.network.NotificationItemDto
import ir.ganjineh.app.core.network.NotificationPreferencesDto
import ir.ganjineh.app.core.network.RemoteSavedSearchDto
import ir.ganjineh.app.core.di.DefaultDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ProfileUiState(
    val preferences: UserPreferences = UserPreferences(),
    val authSession: AuthSessionState = AuthSessionState(),
    val avatarUrl: String = DevSampleFixtures.devUserProfile.avatarUrl,
    val savedCount: Int = 0,
    val recentlyViewed: List<PropertyPreviewUiModel> = emptyList(),
    val savedSearches: List<SavedSearch> = emptyList(),
    val remoteSavedSearches: List<RemoteSavedSearchDto> = emptyList(),
    val notifications: List<NotificationItemDto> = emptyList(),
    val unreadNotificationCount: Int = 0,
    val remoteNotificationPreferences: NotificationPreferencesDto = NotificationPreferencesDto(),
    val isAccountBusy: Boolean = false,
    val accountError: String? = null,
    val accountMessage: String? = null,
    val appVersion: String = "نسخه ۱.۰",
)

private data class LocalProfileSnapshot(
    val prefs: UserPreferences,
    val favoriteIds: Set<String>,
    val recent: List<PropertyPreviewUiModel>,
    val savedSearches: List<SavedSearch>,
)

private data class AccountStatusSnapshot(
    val session: AuthSessionState,
    val notifications: List<NotificationItemDto>,
    val unreadCount: Int,
    val remoteSavedSearches: List<RemoteSavedSearchDto>,
    val remotePrefs: NotificationPreferencesDto,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val propertyRepository: PropertyRepository,
    favoritesRepository: FavoritesRepository,
    private val recentlyViewedRepository: RecentlyViewedRepository,
    private val savedSearchRepository: SavedSearchRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val userAccountRepository: UserAccountRepository,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val isAccountBusy = MutableStateFlow(false)
    private val accountError = MutableStateFlow<String?>(null)
    private val accountMessage = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            propertyRepository.ensureSeeded()
            userAccountRepository.syncAccountData()
        }
    }

    private val localFlow = combine(
        userPreferencesRepository.preferences,
        favoritesRepository.observeFavoriteIds(),
        recentlyViewedRepository.observeRecentlyViewed(limit = 10),
        savedSearchRepository.observeSavedSearches(),
    ) { prefs, favoriteIds, recent, savedSearches ->
        LocalProfileSnapshot(
            prefs = prefs,
            favoriteIds = favoriteIds,
            recent = recent.map { it.property.toPreviewUiModel() },
            savedSearches = savedSearches,
        )
    }

    private val accountFlow = combine(
        userAccountRepository.sessionState,
        userAccountRepository.notifications,
        userAccountRepository.unreadNotificationCount,
        userAccountRepository.remoteSavedSearches,
        userAccountRepository.notificationPreferences,
    ) { session, notifications, unreadCount, remoteSavedSearches, remotePrefs ->
        AccountStatusSnapshot(
            session = session,
            notifications = notifications,
            unreadCount = unreadCount,
            remoteSavedSearches = remoteSavedSearches,
            remotePrefs = remotePrefs,
        )
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        localFlow,
        accountFlow,
        isAccountBusy,
        accountError,
        accountMessage,
    ) { local, account, busy, error, message ->
        ProfileUiState(
            preferences = local.prefs,
            authSession = account.session,
            savedCount = local.favoriteIds.size,
            recentlyViewed = local.recent,
            savedSearches = local.savedSearches,
            remoteSavedSearches = account.remoteSavedSearches,
            notifications = account.notifications,
            unreadNotificationCount = account.unreadCount,
            remoteNotificationPreferences = account.remotePrefs,
            isAccountBusy = busy,
            accountError = error,
            accountMessage = message,
        )
    }.flowOn(computationDispatcher)
        .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState(),
    )

    fun onLogin(identifier: String, password: String) {
        viewModelScope.launch {
            isAccountBusy.value = true
            accountError.value = null
            accountMessage.value = null
            userAccountRepository.login(identifier, password)
                .onSuccess {
                    accountMessage.value = "خوش آمدید، ${it.displayName}"
                }
                .onFailure {
                    accountError.value = it.message ?: "خطا در ورود به حساب"
                }
            isAccountBusy.value = false
        }
    }

    fun onRegister(identifier: String, password: String, displayName: String) {
        viewModelScope.launch {
            isAccountBusy.value = true
            accountError.value = null
            accountMessage.value = null
            userAccountRepository.register(identifier, password, displayName)
                .onSuccess {
                    accountMessage.value = "حساب کاربری ساخته شد و اطلاعات همگام‌سازی شدند"
                }
                .onFailure {
                    accountError.value = it.message ?: "خطا در ثبت‌نام"
                }
            isAccountBusy.value = false
        }
    }

    fun onLogout() {
        viewModelScope.launch {
            isAccountBusy.value = true
            accountError.value = null
            userAccountRepository.logout()
            accountMessage.value = "از حساب کاربری خارج شدید (حالت مهمان فعال شد)"
            isAccountBusy.value = false
        }
    }

    fun onUpdateProfile(displayName: String, contactPhone: String?) {
        viewModelScope.launch {
            isAccountBusy.value = true
            accountError.value = null
            userAccountRepository.updateProfile(displayName, contactPhone)
                .onSuccess {
                    accountMessage.value = "پروفایل با موفقیت به‌روزرسانی شد"
                }
                .onFailure {
                    accountError.value = it.message ?: "خطا در ویرایش پروفایل"
                }
            isAccountBusy.value = false
        }
    }

    fun onDeleteAccount() {
        viewModelScope.launch {
            isAccountBusy.value = true
            accountError.value = null
            userAccountRepository.deleteAccount()
                .onSuccess {
                    accountMessage.value = "حساب کاربری حذف شد"
                }
                .onFailure {
                    accountError.value = it.message ?: "خطا در حذف حساب"
                }
            isAccountBusy.value = false
        }
    }

    fun onRefreshNotifications() {
        viewModelScope.launch {
            userAccountRepository.refreshNotifications()
        }
    }

    fun onMarkNotificationRead(notificationId: String) {
        viewModelScope.launch {
            userAccountRepository.markNotificationRead(notificationId)
        }
    }

    fun onMarkAllNotificationsRead() {
        viewModelScope.launch {
            userAccountRepository.markAllNotificationsRead()
        }
    }

    fun onDeleteNotification(notificationId: String) {
        viewModelScope.launch {
            userAccountRepository.deleteNotification(notificationId)
        }
    }

    fun onUpdateRemoteNotificationPreferences(prefs: NotificationPreferencesDto) {
        viewModelScope.launch {
            userAccountRepository.updateNotificationPreferences(prefs)
                .onFailure {
                    accountError.value = it.message
                }
        }
    }

    fun onToggleRemoteSavedSearch(id: String, isEnabled: Boolean) {
        viewModelScope.launch {
            userAccountRepository.updateRemoteSavedSearch(id = id, isEnabled = isEnabled)
        }
    }

    fun onUpdateRemoteSavedSearchFrequency(id: String, frequency: String) {
        viewModelScope.launch {
            userAccountRepository.updateRemoteSavedSearch(id = id, frequency = frequency)
        }
    }

    fun onDeleteRemoteSavedSearch(id: String) {
        viewModelScope.launch {
            userAccountRepository.deleteRemoteSavedSearch(id)
        }
    }

    fun onClearAccountMessage() {
        accountError.value = null
        accountMessage.value = null
    }

    fun onUpdateNotifications(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    ) {
        viewModelScope.launch {
            userPreferencesRepository.updateNotificationPreferences(
                notificationsEnabled = notificationsEnabled,
                priceDropAlertsEnabled = priceDropAlertsEnabled,
                savedSearchAlertsEnabled = savedSearchAlertsEnabled,
            )
        }
    }

    fun onUpdateDisplay(
        usePersianNumerals: Boolean,
        compactCards: Boolean,
    ) {
        viewModelScope.launch {
            userPreferencesRepository.updateDisplayPreferences(
                usePersianNumerals = usePersianNumerals,
                compactCards = compactCards,
            )
        }
    }

    fun onClearViewingHistory() {
        viewModelScope.launch {
            recentlyViewedRepository.clearHistory()
        }
    }

    fun onDeleteSavedSearch(id: Long) {
        viewModelScope.launch {
            savedSearchRepository.deleteSavedSearch(id)
        }
    }
}
