package ir.ganjineh.app.core.datastore

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.sessionStore: DataStore<Preferences> by preferencesDataStore(
    name = "ganjineh_auth_session",
)

@Immutable
data class AuthSessionState(
    val isAuthenticated: Boolean = false,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val userId: String? = null,
    val identifier: String? = null,
    val displayName: String = "کاربر مهمان",
    val contactPhone: String? = null,
)

@Singleton
class SessionDataStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val USER_ID = stringPreferencesKey("user_id")
        val IDENTIFIER = stringPreferencesKey("identifier")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val CONTACT_PHONE = stringPreferencesKey("contact_phone")
    }

    val sessionFlow: Flow<AuthSessionState> = context.sessionStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val token = prefs[Keys.ACCESS_TOKEN]
            val uid = prefs[Keys.USER_ID]
            AuthSessionState(
                isAuthenticated = !token.isNullOrBlank() && !uid.isNullOrBlank(),
                accessToken = token,
                refreshToken = prefs[Keys.REFRESH_TOKEN],
                userId = uid,
                identifier = prefs[Keys.IDENTIFIER],
                displayName = prefs[Keys.DISPLAY_NAME] ?: "کاربر مهمان",
                contactPhone = prefs[Keys.CONTACT_PHONE],
            )
        }

    suspend fun saveSession(
        accessToken: String,
        refreshToken: String,
        userId: String,
        identifier: String,
        displayName: String,
        contactPhone: String?,
    ) {
        context.sessionStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            prefs[Keys.REFRESH_TOKEN] = refreshToken
            prefs[Keys.USER_ID] = userId
            prefs[Keys.IDENTIFIER] = identifier
            prefs[Keys.DISPLAY_NAME] = displayName
            if (contactPhone != null) prefs[Keys.CONTACT_PHONE] = contactPhone else prefs.remove(Keys.CONTACT_PHONE)
        }
    }

    suspend fun updateProfileFields(displayName: String, contactPhone: String?) {
        context.sessionStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName
            if (contactPhone != null) prefs[Keys.CONTACT_PHONE] = contactPhone else prefs.remove(Keys.CONTACT_PHONE)
        }
    }

    suspend fun clearSession() {
        context.sessionStore.edit { it.clear() }
    }
}
