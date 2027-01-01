package com.vidora.player

import android.content.Context
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Vault password storage.
 *
 * New passwords are stored as a salted, iterated SHA-256 hash
 * ("v2:<salt>:<hash>"), never reversibly. The previous format
 * (AES-GCM ciphertext of the password itself, decryptable by anyone
 * who can use the keystore key) is still verified once and then
 * upgraded to the hash format on successful verification.
 *
 * Verification never creates a keystore key: if preferences were
 * restored from backup without the key, creating a fresh key only
 * guaranteed decryption failure while hasPassword() stayed true.
 */
object SecureStorage {

    private const val PREFS =
        "vidora_secure_storage"

    private const val KEY_NAME =
        "VidoraVaultKey"

    private const val VALUE =
        "vault_password"

    private const val TRANSFORMATION =
        "AES/GCM/NoPadding"

    private const val IV_SIZE =
        12

    private const val HASH_PREFIX = "v2:"
    private const val SALT_SIZE = 16
    private const val HASH_ITERATIONS = 100_000

    private fun preferences(
        context: Context
    ) =
        context.applicationContext.getSharedPreferences(
            PREFS,
            Context.MODE_PRIVATE
        )

    private fun hashPassword(
        password: String,
        salt: ByteArray
    ): ByteArray {
        var digest = MessageDigest.getInstance("SHA-256").apply {
            update(salt)
            update(password.toByteArray(StandardCharsets.UTF_8))
        }.digest()

        repeat(HASH_ITERATIONS - 1) {
            digest = MessageDigest.getInstance("SHA-256").apply {
                update(salt)
                update(digest)
            }.digest()
        }

        return digest
    }

    // Throws on failure: callers (PrivateVaultActivity) rely on
    // that to avoid opening the vault with no password saved.
    fun savePassword(
        context: Context,
        password: String
    ) {

        if (password.isEmpty()) {
            clearPassword(context)
            return
        }

        val salt = ByteArray(SALT_SIZE).also {
            SecureRandom().nextBytes(it)
        }

        val encoded = HASH_PREFIX +
            Base64.encodeToString(salt, Base64.NO_WRAP) +
            ":" +
            Base64.encodeToString(
                hashPassword(password, salt),
                Base64.NO_WRAP
            )

        preferences(context)
            .edit()
            .putString(VALUE, encoded)
            .apply()
    }

    fun verifyPassword(
        context: Context,
        password: String
    ): Boolean {

        val stored =
            preferences(context)
                .getString(VALUE, null)
                ?: return false

        if (stored.startsWith(HASH_PREFIX)) {
            return verifyHash(stored, password)
        }

        // Legacy reversible format: verify once, then upgrade.
        val matches = verifyLegacy(stored, password)

        if (matches) {
            savePassword(context, password)
        }

        return matches
    }

    private fun verifyHash(
        stored: String,
        password: String
    ): Boolean {

        return try {
            val parts = stored.removePrefix(HASH_PREFIX).split(":")

            if (parts.size != 2) {
                return false
            }

            val salt = Base64.decode(parts[0], Base64.NO_WRAP)
            val expected = Base64.decode(parts[1], Base64.NO_WRAP)
            val actual = hashPassword(password, salt)

            MessageDigest.isEqual(expected, actual)
        } catch (_: Exception) {
            false
        }
    }

    private fun existingKey(): SecretKey? {

        val keyStore =
            java.security.KeyStore
                .getInstance("AndroidKeyStore")
                .apply { load(null) }

        return keyStore.getKey(KEY_NAME, null) as? SecretKey
    }

    private fun verifyLegacy(
        stored: String,
        password: String
    ): Boolean {

        return try {

            val key = existingKey() ?: return false

            val combined =
                Base64.decode(stored, Base64.NO_WRAP)

            if (combined.size <= IV_SIZE) {
                return false
            }

            val iv = combined.copyOfRange(0, IV_SIZE)
            val encrypted = combined.copyOfRange(IV_SIZE, combined.size)

            val cipher =
                Cipher.getInstance(TRANSFORMATION)

            cipher.init(
                Cipher.DECRYPT_MODE,
                key,
                GCMParameterSpec(128, iv)
            )

            val decrypted = cipher.doFinal(encrypted)

            MessageDigest.isEqual(
                decrypted,
                password.toByteArray(StandardCharsets.UTF_8)
            )

        } catch (_: Exception) {
            false
        }
    }

    fun hasPassword(
        context: Context
    ): Boolean {

        return !preferences(context)
            .getString(VALUE, null)
            .isNullOrEmpty()
    }

    fun clearPassword(
        context: Context
    ) {

        preferences(context)
            .edit()
            .remove(VALUE)
            .apply()
    }
}
