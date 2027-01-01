package com.deepanjanxyz.notepad.domain.security

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Shared pure-JVM implementation of the EMPENC01 encrypted backup and payload
 * envelope format (PBKDF2-HMAC-SHA1 + AES-256-GCM with authenticated header).
 * Wire-compatible with Android's `EncryptedBackup` so `.empbackup` files and
 * encrypted companion sync payloads work identically across Android, Windows,
 * Linux, and future macOS.
 */
object SharedEncryptedBackup {

    const val MIN_PASSWORD_LENGTH: Int = 4
    const val RECOMMENDED_PASSWORD_LENGTH: Int = 8
    const val FILE_SUFFIX: String = ".empbackup"
    const val PLAIN_BACKUP_FILE_NAME: String = "elite-memo-backup.json"

    private const val FILE_PREFIX = "elite-memo-encrypted-"
    private const val MAGIC_TEXT = "EMPENC01"
    private val MAGIC = MAGIC_TEXT.toByteArray(Charsets.US_ASCII)

    private const val FORMAT_VERSION = 1
    private const val KDF_PBKDF2_SHA1 = 1
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val KDF_ITERATIONS = 600_000
    private const val MIN_KDF_ITERATIONS = 10_000
    private const val MAX_KDF_ITERATIONS = 2_000_000

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val MIN_SALT_BYTES = 8
    private const val MAX_SALT_BYTES = 64
    private const val MIN_IV_BYTES = 12
    private const val MAX_IV_BYTES = 16
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"

    private val random = SecureRandom()

    sealed interface ReadResult {
        data class Success(val json: String) : ReadResult
        object NotEncrypted : ReadResult
        object WrongPassword : ReadResult
        object Invalid : ReadResult
    }

    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    fun newFileName(now: Long = System.currentTimeMillis(), index: Int = 0): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(now))
        val attempt = if (index <= 0) "" else "-$index"
        return "$FILE_PREFIX$stamp$attempt$FILE_SUFFIX"
    }

    fun encrypt(plaintext: String, password: String): ByteArray {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "The password must be at least $MIN_PASSWORD_LENGTH characters"
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val header = buildHeader(salt, iv)
        val key = deriveKey(password, salt, KDF_ITERATIONS)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return header + encrypted
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun decrypt(bytes: ByteArray, password: String): ReadResult {
        if (!isEncrypted(bytes)) return ReadResult.NotEncrypted
        return try {
            decryptChecked(bytes, password)
        } catch (_: AEADBadTagException) {
            ReadResult.WrongPassword
        } catch (_: Exception) {
            ReadResult.Invalid
        }
    }

    /** Creates a non-reversible salted PBKDF2 proof so passwords are never stored in plaintext. */
    fun createPasswordProof(password: String): Pair<String, String> {
        require(password.length >= MIN_PASSWORD_LENGTH) {
            "The password must be at least $MIN_PASSWORD_LENGTH characters"
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val derived = deriveKey(password, salt, KDF_ITERATIONS).encoded
        return salt.toHex() to derived.toHex()
    }

    fun verifyPasswordProof(password: String, saltHex: String, proofHex: String): Boolean {
        if (password.length < MIN_PASSWORD_LENGTH || saltHex.isBlank() || proofHex.isBlank()) return false
        val salt = hexToBytes(saltHex) ?: return false
        val expected = hexToBytes(proofHex) ?: return false
        val actual = deriveKey(password, salt, KDF_ITERATIONS).encoded
        return MessageDigest.isEqual(actual, expected)
    }

    @Suppress("ReturnCount")
    private fun decryptChecked(bytes: ByteArray, password: String): ReadResult {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        val magic = ByteArray(MAGIC.size)
        input.readFully(magic)
        if (!magic.contentEquals(MAGIC)) return ReadResult.NotEncrypted

        val version = input.readUnsignedByte()
        if (version != FORMAT_VERSION) return ReadResult.Invalid

        val kdf = input.readUnsignedByte()
        if (kdf != KDF_PBKDF2_SHA1) return ReadResult.Invalid

        val iterations = input.readInt()
        if (iterations !in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) return ReadResult.Invalid

        val saltLength = input.readUnsignedByte()
        val ivLength = input.readUnsignedByte()
        if (saltLength !in MIN_SALT_BYTES..MAX_SALT_BYTES) return ReadResult.Invalid
        if (ivLength !in MIN_IV_BYTES..MAX_IV_BYTES) return ReadResult.Invalid

        val salt = ByteArray(saltLength).also(input::readFully)
        val iv = ByteArray(ivLength).also(input::readFully)
        val headerLength = MAGIC.size + 1 + 1 + 4 + 1 + 1 + saltLength + ivLength
        val tagBytes = TAG_BITS / 8
        if (bytes.size <= headerLength + tagBytes) return ReadResult.Invalid

        val header = bytes.copyOfRange(0, headerLength)
        val ciphertext = bytes.copyOfRange(headerLength, bytes.size)
        val key = deriveKey(password, salt, iterations)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val plaintext = cipher.doFinal(ciphertext)
        return ReadResult.Success(plaintext.toString(Charsets.UTF_8))
    }

    private fun buildHeader(salt: ByteArray, iv: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { data ->
            data.write(MAGIC)
            data.writeByte(FORMAT_VERSION)
            data.writeByte(KDF_PBKDF2_SHA1)
            data.writeInt(KDF_ITERATIONS)
            data.writeByte(salt.size)
            data.writeByte(iv.size)
            data.write(salt)
            data.write(iv)
        }
        return output.toByteArray()
    }

    private fun deriveKey(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return runCatching {
            ByteArray(hex.length / 2) { idx ->
                hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
