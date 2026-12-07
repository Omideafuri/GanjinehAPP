package ir.ganjineh.app.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * JVM-only unit tests using a standard JCA AES-256-GCM fake cipher.
 * Real Android Keystore verification lives in AndroidKeystoreSessionCipherInstrumentedTest.
 */
class SessionSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createDataStore(name: String = "session_test.preferences_pb"): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { File(tempFolder.root, name) },
        )

    @Test
    fun `saveSession encrypts tokens, preserves profile across reload, and logout clears encrypted session`() = runTest {
        val cipher = JvmAesGcmSessionCipher()
        val rawStore = createDataStore("persist.preferences_pb")
        val unrelatedKey = stringPreferencesKey("unrelated_setting")
        rawStore.edit { it[unrelatedKey] = "keep_me" }

        val store = SessionDataStore.forTests(rawStore, cipher)
        store.saveSession(
            accessToken = "acc-token-1",
            refreshToken = "ref-token-1",
            userId = "usr-1",
            identifier = "09111234567",
            displayName = "امید",
            contactPhone = "09111234567",
        )

        val prefsAfterSave = rawStore.data.first()
        assertNull(prefsAfterSave[stringPreferencesKey("access_token")])
        assertNull(prefsAfterSave[stringPreferencesKey("refresh_token")])
        assertTrue(prefsAfterSave[stringPreferencesKey("encrypted_tokens_v1")]?.startsWith("v1:") == true)

        // Simulate app restart by creating a new SessionDataStore instance over the same file & key
        val restartedStore = SessionDataStore.forTests(rawStore, cipher)
        val restored = restartedStore.getCurrentSession()
        assertTrue(restored.isAuthenticated)
        assertEquals("acc-token-1", restored.accessToken)
        assertEquals("ref-token-1", restored.refreshToken)
        assertEquals("امید", restored.displayName)

        // Update profile preserves encrypted tokens
        restartedStore.updateProfileFields("امید جدید", "09119998877")
        val afterUpdate = restartedStore.getCurrentSession()
        assertEquals("acc-token-1", afterUpdate.accessToken)
        assertEquals("امید جدید", afterUpdate.displayName)

        // Logout clears encrypted session while preserving unrelated preferences
        restartedStore.clearSession()
        val afterLogout = restartedStore.getCurrentSession()
        assertFalse(afterLogout.isAuthenticated)
        assertNull(afterLogout.accessToken)
        assertNull(afterLogout.refreshToken)
        assertEquals("keep_me", rawStore.data.first()[unrelatedKey])
    }

    @Test
    fun `plaintext migration encrypts complete token pair atomically and removes legacy keys`() = runTest {
        val cipher = JvmAesGcmSessionCipher()
        val rawStore = createDataStore("migrate.preferences_pb")
        rawStore.edit { prefs ->
            prefs[stringPreferencesKey("access_token")] = "legacy-acc"
            prefs[stringPreferencesKey("refresh_token")] = "legacy-ref"
            prefs[stringPreferencesKey("user_id")] = "usr-legacy"
            prefs[stringPreferencesKey("identifier")] = "09110000001"
            prefs[stringPreferencesKey("display_name")] = "کاربر قدیمی"
        }

        val store = SessionDataStore.forTests(rawStore, cipher)
        // Concurrent collectors/migrations must all succeed safely
        val sessions = listOf(
            async { store.getCurrentSession() },
            async { store.getCurrentSession() },
            async { store.getCurrentSession() },
        ).awaitAll()

        sessions.forEach { state ->
            assertTrue(state.isAuthenticated)
            assertEquals("legacy-acc", state.accessToken)
            assertEquals("legacy-ref", state.refreshToken)
            assertEquals("کاربر قدیمی", state.displayName)
        }

        val rawPrefs = rawStore.data.first()
        assertNull(rawPrefs[stringPreferencesKey("access_token")])
        assertNull(rawPrefs[stringPreferencesKey("refresh_token")])
        assertTrue(rawPrefs[stringPreferencesKey("encrypted_tokens_v1")] != null)
    }

    @Test
    fun `incomplete legacy token pair is never migrated and clears cleanly to guest mode`() = runTest {
        val cipher = JvmAesGcmSessionCipher()
        val rawStore = createDataStore("incomplete.preferences_pb")
        rawStore.edit { prefs ->
            prefs[stringPreferencesKey("access_token")] = "orphan-access-only"
            prefs[stringPreferencesKey("user_id")] = "usr-orphan"
            prefs[stringPreferencesKey("display_name")] = "کاربر ناقص"
        }

        val store = SessionDataStore.forTests(rawStore, cipher)
        val state = store.getCurrentSession()
        assertFalse(state.isAuthenticated)
        assertNull(state.accessToken)
        assertNull(state.refreshToken)

        val rawPrefs = rawStore.data.first()
        assertNull(rawPrefs[stringPreferencesKey("encrypted_tokens_v1")])
        assertNull(rawPrefs[stringPreferencesKey("access_token")])
        assertNull(rawPrefs[stringPreferencesKey("refresh_token")])
    }

    @Test
    fun `leftover legacy keys are removed when valid encrypted tokens already exist`() = runTest {
        val cipher = JvmAesGcmSessionCipher()
        val rawStore = createDataStore("leftover.preferences_pb")
        val store = SessionDataStore.forTests(rawStore, cipher)
        store.saveSession("acc-new", "ref-new", "usr-1", "09111111111", "سارا", null)

        // Simulate leftover plaintext keys from an interrupted legacy cleanup
        rawStore.edit { prefs ->
            prefs[stringPreferencesKey("access_token")] = "stale-acc"
            prefs[stringPreferencesKey("refresh_token")] = "stale-ref"
        }

        val state = store.getCurrentSession()
        assertTrue(state.isAuthenticated)
        assertEquals("acc-new", state.accessToken)
        val rawPrefs = rawStore.data.first()
        assertNull(rawPrefs[stringPreferencesKey("access_token")])
        assertNull(rawPrefs[stringPreferencesKey("refresh_token")])
    }

    @Test
    fun `failed encryption during migration preserves plaintext credentials untouched`() = runTest {
        val failingCipher = object : SessionCipher {
            override fun encrypt(plaintext: String): String = throw GeneralSecurityException("Simulated failure")
            override fun decrypt(payload: String): String = throw GeneralSecurityException("Simulated failure")
        }
        val rawStore = createDataStore("interrupted.preferences_pb")
        rawStore.edit { prefs ->
            prefs[stringPreferencesKey("access_token")] = "legacy-acc"
            prefs[stringPreferencesKey("refresh_token")] = "legacy-ref"
            prefs[stringPreferencesKey("user_id")] = "usr-1"
        }

        val store = SessionDataStore.forTests(rawStore, failingCipher)
        store.ensureMigrated()

        val rawPrefs = rawStore.data.first()
        assertEquals("legacy-acc", rawPrefs[stringPreferencesKey("access_token")])
        assertEquals("legacy-ref", rawPrefs[stringPreferencesKey("refresh_token")])
        assertNull(rawPrefs[stringPreferencesKey("encrypted_tokens_v1")])
    }

    @Test
    fun `corrupted ciphertext and missing key fail closed to guest mode`() = runTest {
        val cipher = JvmAesGcmSessionCipher()
        val rawStore = createDataStore("corrupt.preferences_pb")
        val store = SessionDataStore.forTests(rawStore, cipher)
        store.saveSession("acc-1", "ref-1", "usr-1", "09111111111", "علی", null)

        // Corrupt ciphertext
        rawStore.edit { prefs ->
            prefs[stringPreferencesKey("encrypted_tokens_v1")] = "v1:AAAAAAAAAAAAAAAA:BBBBBBBBBBBBBBBBBBBBBB=="
        }

        val corruptedState = store.getCurrentSession()
        assertFalse(corruptedState.isAuthenticated)
        assertNull(corruptedState.accessToken)
        assertNull(rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")])

        // Missing key scenario
        store.saveSession("acc-2", "ref-2", "usr-2", "09112222222", "رضا", null)
        val missingKeyCipher = JvmAesGcmSessionCipher() // different key -> cannot decrypt
        val storeWithLostKey = SessionDataStore.forTests(rawStore, missingKeyCipher)
        val lostKeyState = storeWithLostKey.getCurrentSession()
        assertFalse(lostKeyState.isAuthenticated)
        assertNull(rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")])
    }

    @Test
    fun `random IV produces distinct ciphertexts for identical plaintexts`() {
        val cipher = JvmAesGcmSessionCipher()
        val c1 = cipher.encrypt("same-secret-payload")
        val c2 = cipher.encrypt("same-secret-payload")
        assertNotEquals(c1, c2)
        assertEquals("same-secret-payload", cipher.decrypt(c1))
        assertEquals("same-secret-payload", cipher.decrypt(c2))
    }
}

private class JvmAesGcmSessionCipher : SessionCipher {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val random = SecureRandom()
    private val aad = "ganjineh_session_v1".toByteArray(Charsets.UTF_8)

    override fun encrypt(plaintext: String): String {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return "v1:${enc.encodeToString(iv)}:${enc.encodeToString(ct)}"
    }

    override fun decrypt(payload: String): String {
        val parts = payload.split(':')
        if (parts.size != 3 || parts[0] != "v1") throw IllegalArgumentException("Bad version")
        val dec = Base64.getDecoder()
        val iv = dec.decode(parts[1])
        val ct = dec.decode(parts[2])
        if (iv.size != 12 || ct.size < 16) throw IllegalArgumentException("Bad dimensions")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }
}
