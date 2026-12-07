package ir.ganjineh.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import ir.ganjineh.app.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.userPreferencesStore: DataStore<Preferences> by preferencesDataStore(
    name = "ganjineh_user_preferences",
)

@Singleton
class UserPreferencesDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val PHONE_NUMBER = stringPreferencesKey("phone_number")
        val CITY_LABEL = stringPreferencesKey("city_label")
        val FAVORITE_NEIGHBORHOODS = stringPreferencesKey("favorite_neighborhoods")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val PRICE_DROP_ALERTS_ENABLED = booleanPreferencesKey("price_drop_alerts_enabled")
        val SAVED_SEARCH_ALERTS_ENABLED = booleanPreferencesKey("saved_search_alerts_enabled")
        val USE_PERSIAN_NUMERALS = booleanPreferencesKey("use_persian_numerals")
        val COMPACT_CARDS = booleanPreferencesKey("compact_cards")
        val LAST_SEARCH_QUERY = stringPreferencesKey("last_search_query")
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPreferencesStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val neighborhoodsRaw = prefs[Keys.FAVORITE_NEIGHBORHOODS]
            val neighborhoods = if (neighborhoodsRaw.isNullOrBlank()) {
                listOf("گلسار", "دیلمان")
            } else {
                neighborhoodsRaw.split("|").filter { it.isNotBlank() }
            }

            UserPreferences(
                userName = prefs[Keys.USER_NAME] ?: "آرمان رضایی",
                phoneNumber = prefs[Keys.PHONE_NUMBER] ?: "۰۹۱۱۴۸۲۱۹۰۴",
                cityLabel = prefs[Keys.CITY_LABEL] ?: "رشت، گیلان",
                favoriteNeighborhoods = neighborhoods,
                notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
                priceDropAlertsEnabled = prefs[Keys.PRICE_DROP_ALERTS_ENABLED] ?: true,
                savedSearchAlertsEnabled = prefs[Keys.SAVED_SEARCH_ALERTS_ENABLED] ?: true,
                usePersianNumerals = prefs[Keys.USE_PERSIAN_NUMERALS] ?: true,
                compactCards = prefs[Keys.COMPACT_CARDS] ?: false,
            )
        }

    val lastSearchQueryFlow: Flow<String> = context.userPreferencesStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { it[Keys.LAST_SEARCH_QUERY].orEmpty() }

    suspend fun updateNotificationPreferences(
        notificationsEnabled: Boolean,
        priceDropAlertsEnabled: Boolean,
        savedSearchAlertsEnabled: Boolean,
    ) {
        context.userPreferencesStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = notificationsEnabled
            prefs[Keys.PRICE_DROP_ALERTS_ENABLED] = priceDropAlertsEnabled
            prefs[Keys.SAVED_SEARCH_ALERTS_ENABLED] = savedSearchAlertsEnabled
        }
    }

    suspend fun updateDisplayPreferences(
        usePersianNumerals: Boolean,
        compactCards: Boolean,
    ) {
        context.userPreferencesStore.edit { prefs ->
            prefs[Keys.USE_PERSIAN_NUMERALS] = usePersianNumerals
            prefs[Keys.COMPACT_CARDS] = compactCards
        }
    }

    suspend fun updateLastSearchQuery(query: String) {
        context.userPreferencesStore.edit { prefs ->
            prefs[Keys.LAST_SEARCH_QUERY] = query
        }
    }

    suspend fun updateFavoriteNeighborhoods(neighborhoods: List<String>) {
        context.userPreferencesStore.edit { prefs ->
            prefs[Keys.FAVORITE_NEIGHBORHOODS] = neighborhoods.joinToString("|")
        }
    }
}
