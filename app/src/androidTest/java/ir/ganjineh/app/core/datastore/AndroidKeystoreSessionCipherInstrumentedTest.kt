package ir.ganjineh.app.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.AEADBadTagException

/**
 * Physical-device instrumentation tests exercising real AndroidKeyStore AES-256-GCM encryption.
 */
@RunWith(AndroidJUnit4::class)
class AndroidKeystoreSessionCipherInstrumentedTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        deleteKeystoreKeyIfExists()
    }

    private fun deleteKeystoreKeyIfExists() {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(AndroidKeystoreSessionCipher.KEY_ALIAS)) {
            ks.deleteEntry(AndroidKeystoreSessionCipher.KEY_ALIAS)
        }
    }

    @Test
    fun androidKeystoreEncryptsDecryptsWithRandomIvAndPersistsAcrossInstances() {
        val cipher1 = AndroidKeystoreSessionCipher()
        val encryptedA = cipher1.encrypt("""{"accessToken":"acc-1","refreshToken":"ref-1"}""")
        val encryptedB = cipher1.encrypt("""{"accessToken":"acc-1","refreshToken":"ref-1"}""")

        assertTrue(encryptedA.startsWith("v1:"))
        assertNotEquals(encryptedA, encryptedB)

        // Separate cipher instance simulates process relaunch reading same AndroidKeyStore alias
        val cipher2 = AndroidKeystoreSessionCipher()
        assertEquals(
            """{"accessToken":"acc-1","refreshToken":"ref-1"}""",
            cipher2.decrypt(encryptedA),
        )
        assertEquals(
            """{"accessToken":"acc-1","refreshToken":"ref-1"}""",
            cipher2.decrypt(encryptedB),
        )
    }

    @Test
    fun corruptedCiphertextAndMissingKeyFailClosedWithoutRegeneratingKey() = runBlocking {
        val cipher = AndroidKeystoreSessionCipher()
        val testFile = File(context.filesDir, "datastore/instr_session_${System.nanoTime()}.preferences_pb")
        val rawStore = PreferenceDataStoreFactory.create(produceFile = { testFile })
        val store = SessionDataStore.forTests(rawStore, cipher)

        store.saveSession("acc-real", "ref-real", "usr-real", "09111234567", "امید", null)
        assertTrue(store.getCurrentSession().isAuthenticated)

        // 1. Corrupt ciphertext -> AEADBadTagException in cipher and clean guest fallback in DataStore
        val storedBlob = rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")]!!
        val parts = storedBlob.split(':')
        val tamperedCt = parts[2].reversed()
        var caughtTagError = false
        try {
            cipher.decrypt("${parts[0]}:${parts[1]}:$tamperedCt")
        } catch (_: AEADBadTagException) {
            caughtTagError = true
        } catch (_: GeneralSecurityException) {
            caughtTagError = true
        } catch (_: IllegalArgumentException) {
            caughtTagError = true
        }
        assertTrue(caughtTagError)

        rawStore.edit { it[stringPreferencesKey("encrypted_tokens_v1")] = "${parts[0]}:${parts[1]}:$tamperedCt" }
        val afterTamper = store.getCurrentSession()
        assertFalse(afterTamper.isAuthenticated)
        assertNull(rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")])

        // 2. Delete Keystore key while encrypted credentials exist -> must NOT silently regenerate key
        store.saveSession("acc-2", "ref-2", "usr-2", "09111234567", "امید", null)
        deleteKeystoreKeyIfExists()

        var missingKeyThrew = false
        val blobBeforeLoss = rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")]!!
        try {
            cipher.decrypt(blobBeforeLoss)
        } catch (_: GeneralSecurityException) {
            missingKeyThrew = true
        }
        assertTrue(missingKeyThrew)
        val ksAfter = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        assertFalse(ksAfter.containsAlias(AndroidKeystoreSessionCipher.KEY_ALIAS))

        // DataStore fails closed to guest mode and clears unrecoverable blob
        val afterLostKey = store.getCurrentSession()
        assertFalse(afterLostKey.isAuthenticated)
        assertNull(rawStore.data.first()[stringPreferencesKey("encrypted_tokens_v1")])
        testFile.delete()
        Unit
    }
}
