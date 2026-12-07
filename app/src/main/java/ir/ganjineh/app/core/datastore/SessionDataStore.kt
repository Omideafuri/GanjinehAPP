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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.security.GeneralSecurityException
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

@Serializable
private data class EncryptedTokenPair(
    val accessToken: String,
    val refreshToken: String,
)

@Singleton
class SessionDataStore private constructor(
    private val dataStore: DataStore<Preferences>,
    private val sessionCipher: SessionCipher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        sessionCipher: SessionCipher,
    ) : this(context.sessionStore, sessionCipher)

    internal companion object {
        fun forTests(
            dataStore: DataStore<Preferences>,
            sessionCipher: SessionCipher,
        ): SessionDataStore = SessionDataStore(dataStore, sessionCipher)
    }

    private object Keys {
        val ENCRYPTED_TOKENS = stringPreferencesKey("encrypted_tokens_v1")
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val USER_ID = stringPreferencesKey("user_id")
        val IDENTIFIER = stringPreferencesKey("identifier")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val CONTACT_PHONE = stringPreferencesKey("contact_phone")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val migrationMutex = Mutex()

    /**
     * Read-only session stream. Never performs DataStore writes inside Flow operators.
     */
    val sessionFlow: Flow<AuthSessionState> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> decodeStateReadOnly(prefs) }

    suspend fun getCurrentSession(): AuthSessionState {
        ensureMigrated()
        return sessionFlow.first()
    }

    /**
     * Concurrency-safe migration from legacy plaintext keys to AES-256-GCM encrypted storage.
     */
    suspend fun ensureMigrated() {
        migrationMutex.withLock {
            val prefs = dataStore.data
                .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
                .first()

            val encryptedPayload = prefs[Keys.ENCRYPTED_TOKENS]
            val legacyAccess = prefs[Keys.ACCESS_TOKEN]
            val legacyRefresh = prefs[Keys.REFRESH_TOKEN]

            if (encryptedPayload != null) {
                val validPair = decryptAndValidatePair(encryptedPayload)
                if (validPair != null) {
                    if (legacyAccess != null || legacyRefresh != null) {
                        dataStore.edit { mutable ->
                            mutable.remove(Keys.ACCESS_TOKEN)
                            mutable.remove(Keys.REFRESH_TOKEN)
                        }
                    }
                } else {
                    // Corrupted ciphertext or missing/invalidated Keystore key -> fail closed.
                    clearSessionTokensLocked()
                }
                return@withLock
            }

            if (legacyAccess != null || legacyRefresh != null) {
                // Never migrate an incomplete legacy token pair.
                if (legacyAccess.isNullOrBlank() || legacyRefresh.isNullOrBlank()) {
                    clearSessionTokensLocked()
                    return@withLock
                }

                val encrypted = runCatching {
                    val rawJson = json.encodeToString(
                        EncryptedTokenPair(
                            accessToken = legacyAccess,
                            refreshToken = legacyRefresh,
                        ),
                    )
                    sessionCipher.encrypt(rawJson)
                }.getOrNull() ?: return@withLock

                dataStore.edit { mutable ->
                    mutable[Keys.ENCRYPTED_TOKENS] = encrypted
                    mutable.remove(Keys.ACCESS_TOKEN)
                    mutable.remove(Keys.REFRESH_TOKEN)
                }
            }
        }
    }

    suspend fun saveSession(
        accessToken: String,
        refreshToken: String,
        userId: String,
        identifier: String,
        displayName: String,
        contactPhone: String?,
    ) {
        val rawJson = json.encodeToString(
            EncryptedTokenPair(
                accessToken = accessToken,
                refreshToken = refreshToken,
            ),
        )
        migrationMutex.withLock {
            val encrypted = sessionCipher.encrypt(rawJson)
            dataStore.edit { prefs ->
                prefs[Keys.ENCRYPTED_TOKENS] = encrypted
                prefs.remove(Keys.ACCESS_TOKEN)
                prefs.remove(Keys.REFRESH_TOKEN)
                prefs[Keys.USER_ID] = userId
                prefs[Keys.IDENTIFIER] = identifier
                prefs[Keys.DISPLAY_NAME] = displayName
                if (contactPhone != null) {
                    prefs[Keys.CONTACT_PHONE] = contactPhone
                } else {
                    prefs.remove(Keys.CONTACT_PHONE)
                }
            }
        }
    }

    suspend fun updateProfileFields(displayName: String, contactPhone: String?) {
        ensureMigrated()
        dataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = displayName
            if (contactPhone != null) {
                prefs[Keys.CONTACT_PHONE] = contactPhone
            } else {
                prefs.remove(Keys.CONTACT_PHONE)
            }
        }
    }

    suspend fun clearSession() {
        migrationMutex.withLock {
            clearSessionTokensLocked()
        }
    }

    private suspend fun clearSessionTokensLocked() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.ENCRYPTED_TOKENS)
            prefs.remove(Keys.ACCESS_TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.USER_ID)
            prefs.remove(Keys.IDENTIFIER)
            prefs.remove(Keys.DISPLAY_NAME)
            prefs.remove(Keys.CONTACT_PHONE)
        }
    }

    private fun decodeStateReadOnly(prefs: Preferences): AuthSessionState {
        val uid = prefs[Keys.USER_ID]
        val encryptedPayload = prefs[Keys.ENCRYPTED_TOKENS]
        val pair: EncryptedTokenPair? = when {
            encryptedPayload != null -> decryptAndValidatePair(encryptedPayload)
            else -> {
                val legacyAccess = prefs[Keys.ACCESS_TOKEN]
                val legacyRefresh = prefs[Keys.REFRESH_TOKEN]
                if (!legacyAccess.isNullOrBlank() && !legacyRefresh.isNullOrBlank()) {
                    EncryptedTokenPair(legacyAccess, legacyRefresh)
                } else {
                    null
                }
            }
        }

        val isAuthenticated = pair != null && !uid.isNullOrBlank()
        return AuthSessionState(
            isAuthenticated = isAuthenticated,
            accessToken = if (isAuthenticated) pair?.accessToken else null,
            refreshToken = if (isAuthenticated) pair?.refreshToken else null,
            userId = if (isAuthenticated) uid else null,
            identifier = if (isAuthenticated) prefs[Keys.IDENTIFIER] else null,
            displayName = if (isAuthenticated) (prefs[Keys.DISPLAY_NAME] ?: "کاربر مهمان") else "کاربر مهمان",
            contactPhone = if (isAuthenticated) prefs[Keys.CONTACT_PHONE] else null,
        )
    }

    private fun decryptAndValidatePair(payload: String): EncryptedTokenPair? = try {
        val decrypted = sessionCipher.decrypt(payload)
        val decoded = json.decodeFromString<EncryptedTokenPair>(decrypted)
        if (decoded.accessToken.isBlank() || decoded.refreshToken.isBlank()) null else decoded
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: Exception) {
        null
    }
}
