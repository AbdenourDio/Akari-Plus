package moe.antimony.hoshi.features.ai

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import moe.antimony.hoshi.di.IoDispatcher

/** Encrypts AI API keys with a non-exportable Keystore key; DataStore holds ciphertext only. */
interface AiCredentialStore {
    suspend fun encrypt(value: String): String
    suspend fun decrypt(value: String): String
}

@Singleton
class AiCredentialCipher @Inject constructor(
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : AiCredentialStore {
    private val alias = "hoshi.ai.credentials"
    private val associatedData = "gemini".toByteArray()

    @Synchronized private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    override suspend fun encrypt(value: String): String = withContext(io) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(associatedData)
        Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()))
    }

    /** A key restored from another device's backup cannot be decrypted here; callers ask for re-entry. */
    override suspend fun decrypt(value: String): String = withContext(io) {
        try {
            val bytes = Base64.getDecoder().decode(value)
            require(bytes.size > 28)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            cipher.updateAAD(associatedData)
            cipher.doFinal(bytes.copyOfRange(12, bytes.size)).toString(Charsets.UTF_8)
        } catch (error: Exception) {
            throw AiException(AiFailure.UnreadableApiKey, cause = error)
        }
    }
}

/** API keys are single printable ASCII tokens; anything else is a paste mistake. */
internal fun normalizedAiApiKey(draft: String): String? {
    val value = draft.trim()
    if (value.isEmpty() || value.any { it <= ' ' || it >= '\u007f' }) return null
    return value
}
