package ir.ganjineh.app.core.datastore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

interface SessionCipher {
    @Throws(GeneralSecurityException::class)
    fun encrypt(plaintext: String): String

    @Throws(GeneralSecurityException::class, IllegalArgumentException::class)
    fun decrypt(payload: String): String
}

@Singleton
class AndroidKeystoreSessionCipher @Inject constructor() : SessionCipher {

    override fun encrypt(plaintext: String): String {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(AAD_BYTES)
        val iv = cipher.iv
        if (iv == null || iv.size != IV_LENGTH_BYTES) {
            throw GeneralSecurityException("Unexpected IV length from Keystore cipher")
        }
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$PAYLOAD_VERSION:$ivB64:$ctB64"
    }

    override fun decrypt(payload: String): String {
        val parts = payload.split(':')
        if (parts.size != 3 || parts[0] != PAYLOAD_VERSION) {
            throw IllegalArgumentException("Invalid encrypted session payload format")
        }
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val ciphertext = Base64.decode(parts[2], Base64.NO_WRAP)
        if (iv.size != IV_LENGTH_BYTES || ciphertext.size < MIN_CIPHERTEXT_BYTES) {
            throw IllegalArgumentException("Invalid encrypted session payload dimensions")
        }

        val key = getExistingKeyOrThrow()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        cipher.updateAAD(AAD_BYTES)
        val plaintextBytes = cipher.doFinal(ciphertext)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    private fun getExistingKeyOrThrow(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getKey(KEY_ALIAS, null)
            ?: throw GeneralSecurityException("Missing Keystore key for encrypted session")
        return entry as? SecretKey
            ?: throw GeneralSecurityException("Invalid Keystore key type")
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        const val KEY_ALIAS = "ganjineh_session_aes_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PAYLOAD_VERSION = "v1"
        private const val KEY_SIZE_BITS = 256
        private const val IV_LENGTH_BYTES = 12
        private const val TAG_LENGTH_BITS = 128
        private const val MIN_CIPHERTEXT_BYTES = 16
        private val AAD_BYTES = "ganjineh_session_v1".toByteArray(Charsets.UTF_8)
    }
}
