package com.example.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

/**
 * Real AES-256-GCM encryption backed by AndroidKeyStore plus salted PBKDF2-HMAC-SHA256 PIN hashing.
 * No keys or secrets are ever hardcoded in source code.
 */
class VaultCryptoManager {

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "mamo_vault_aes256_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val MAGIC_HEADER = "MAMOV1"
    }

    private fun getOrCreateAesKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || file.length() < MAGIC_HEADER.length + GCM_IV_LENGTH + 16) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(MAGIC_HEADER.length)
                val read = input.read(header)
                read == MAGIC_HEADER.length && String(header, Charsets.US_ASCII) == MAGIC_HEADER
            }
        }.getOrDefault(false)
    }

    fun encryptBytes(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain)
        val headerBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        return headerBytes + iv + encrypted
    }

    fun decryptBytes(payload: ByteArray): ByteArray {
        val headerBytes = MAGIC_HEADER.toByteArray(Charsets.US_ASCII)
        require(payload.size > headerBytes.size + GCM_IV_LENGTH) { "Invalid encrypted payload" }
        val actualHeader = payload.copyOfRange(0, headerBytes.size)
        require(actualHeader.contentEquals(headerBytes)) { "Missing MAMO vault header" }

        val iv = payload.copyOfRange(headerBytes.size, headerBytes.size + GCM_IV_LENGTH)
        val cipherText = payload.copyOfRange(headerBytes.size + GCM_IV_LENGTH, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    /**
     * Atomically encrypts [sourceFile] into [destFile].
     */
    fun encryptFileAtomically(sourceFile: File, destFile: File) {
        val bytes = sourceFile.readBytes()
        val encrypted = if (isEncryptedFile(sourceFile)) bytes else encryptBytes(bytes)
        val tmp = File(destFile.parentFile, "${destFile.name}.tmp")
        tmp.writeBytes(encrypted)
        if (destFile.exists()) destFile.delete()
        check(tmp.renameTo(destFile)) { "Failed to commit encrypted file" }
    }

    /**
     * Decrypts an encrypted file into memory or a temporary readable file for viewing/PDF rendering.
     */
    fun readDecryptedBytes(file: File): ByteArray {
        val raw = file.readBytes()
        return if (isEncryptedFile(file)) decryptBytes(raw) else raw
    }

    fun hashPin(pin: String, existingSaltHex: String? = null): Pair<String, String> {
        val salt = if (existingSaltHex != null) {
            existingSaltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        } else {
            ByteArray(16).also { SecureRandom().nextBytes(it) }
        }
        val spec = PBEKeySpec(pin.toCharArray(), salt, 65536, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        return hash.toHex() to salt.toHex()
    }

    fun verifyPin(pin: String, expectedHashHex: String, saltHex: String): Boolean {
        if (expectedHashHex.isBlank() || saltHex.isBlank()) return false
        val (computed, _) = hashPin(pin, saltHex)
        return MessageDigest.isEqual(computed.toByteArray(), expectedHashHex.toByteArray())
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}
