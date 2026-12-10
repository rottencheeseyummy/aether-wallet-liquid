package com.aether.wallet.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Pure AES-256-GCM authenticated cipher helper (also unit-testable on JVM).
 * Format: [12-byte IV][Ciphertext + 16-byte GCM Auth Tag]
 */
object AesGcmCipher {
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    fun encrypt(plaintext: ByteArray, key: SecretKey, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        if (aad != null) cipher.updateAAD(aad)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(iv.size + ciphertext.size).apply {
            System.arraycopy(iv, 0, this, 0, iv.size)
            System.arraycopy(ciphertext, 0, this, iv.size, ciphertext.size)
        }
    }

    fun decrypt(payload: ByteArray, key: SecretKey, aad: ByteArray? = null): ByteArray {
        require(payload.size > IV_BYTES + 16) { "Ciphertext truncated or malformed." }
        val iv = payload.copyOfRange(0, IV_BYTES)
        val ciphertext = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad)
        return cipher.doFinal(ciphertext)
    }

    fun generateEphemeralKey(): SecretKey {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(256, SecureRandom())
        return gen.generateKey()
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM encrypted file vault.
 * All wallet state, OrderKuota secrets, Ghost Cards, and PIN hashes are encrypted at rest
 * with AAD binding so files cannot be swapped or tampered with.
 */
class CryptoVault(private val context: Context) {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "aether_wallet_master_aes256_v1"
        private const val VAULT_DIR = "aether_secure_vault"
    }

    private val vaultDir: File
        get() = File(context.filesDir, VAULT_DIR).apply { if (!exists()) mkdirs() }

    private fun getOrCreateMasterKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun writeEncrypted(fileName: String, plaintextUtf8: String) {
        val key = getOrCreateMasterKey()
        val aad = "aether::$fileName".toByteArray(Charsets.UTF_8)
        val encrypted = AesGcmCipher.encrypt(plaintextUtf8.toByteArray(Charsets.UTF_8), key, aad)
        val encoded = Base64.getEncoder().encodeToString(encrypted)

        val target = File(vaultDir, fileName)
        val temp = File(vaultDir, "$fileName.tmp")
        temp.writeText(encoded, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(encoded, Charsets.UTF_8)
            temp.delete()
        }
    }

    fun readEncrypted(fileName: String): String? {
        val target = File(vaultDir, fileName)
        if (!target.exists()) return null
        return try {
            val encoded = target.readText(Charsets.UTF_8).trim()
            if (encoded.isBlank()) return null
            val payload = Base64.getDecoder().decode(encoded)
            val key = getOrCreateMasterKey()
            val aad = "aether::$fileName".toByteArray(Charsets.UTF_8)
            val plaintext = AesGcmCipher.decrypt(payload, key, aad)
            String(plaintext, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun wipeAll() {
        vaultDir.listFiles()?.forEach { file ->
            try {
                // Overwrite bytes with random data before unlink
                val len = file.length().coerceAtMost(256_000L).toInt()
                if (len > 0) {
                    val noise = ByteArray(len)
                    SecureRandom().nextBytes(noise)
                    file.writeBytes(noise)
                }
                file.delete()
            } catch (_: Exception) {
                file.delete()
            }
        }
    }
}
