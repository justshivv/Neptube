package app.neptube.data.google

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.neptube.data.settings.SettingsStore
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts small secrets. Split out so tests can run without the Android Keystore. */
interface SecretBox {
    fun seal(plain: String): String

    /** Returns null when [sealed] cannot be opened, for example after the key was lost. */
    fun open(sealed: String): String?
}

/**
 * AES-256-GCM with a key that is generated inside the Android Keystore and never leaves it.
 * On phones with a secure element the key lives there (StrongBox); otherwise in the TEE.
 * The app only ever holds ciphertext at rest.
 */
class KeystoreSecretBox(private val alias: String = "neptube.youtube.session") : SecretBox {

    override fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    override fun open(sealed: String): String? = runCatching {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    }.getOrNull()

    fun forget() {
        runCatching { keyStore().deleteEntry(alias) }
    }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    @Synchronized
    private fun key(): SecretKey {
        (keyStore().getKey(alias, null) as? SecretKey)?.let { return it }
        // Prefer the secure element. Many phones have none, and asking for it there throws.
        return runCatching { generate(strongBox = true) }.getOrElse { generate(strongBox = false) }
    }

    private fun generate(strongBox: Boolean): SecretKey {
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .apply { if (strongBox && android.os.Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/** Where the YouTube session lives: encrypted by [box], with only the ciphertext written to disk. */
class SessionVault(private val settings: SettingsStore, private val box: SecretBox) {

    suspend fun save(cookies: String) = settings.saveSealedSession(box.seal(cookies))

    /** The stored session, or null when there is none or it can no longer be decrypted. */
    suspend fun read(): String? = settings.sealedSession()?.let(box::open)

    suspend fun clear() {
        settings.clearGoogleAccount()
        (box as? KeystoreSecretBox)?.forget()
    }
}
