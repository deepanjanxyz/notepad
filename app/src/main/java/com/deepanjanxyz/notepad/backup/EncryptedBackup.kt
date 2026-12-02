package com.deepanjanxyz.notepad.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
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
 * The encrypted backup file: a password-protected container around exactly the
 * JSON document [buildBackupJson] writes.
 *
 * The plaintext is the same JSON backup the app already produces, so a restore
 * keeps every field a normal backup keeps - notes, tags, colours, pins, archive
 * state, reminders, drawings and timestamps. Only the container is different:
 *
 * ```
 * magic (8) | version (1) | kdf (1) | iterations (4) | salt length (1) |
 * iv length (1) | salt (16) | iv (12) | AES-GCM ciphertext + tag
 * ```
 *
 * The header is authenticated as additional data, so a file whose salt,
 * iteration count or IV has been changed fails to decrypt instead of being
 * read with weaker parameters. Every export uses a fresh salt and IV.
 *
 * PBKDF2-HMAC-SHA1 is used because it is the one PBKDF2 variant Android 7
 * (API 24, the app's minimum) and every later release all provide. SHA-1 here
 * is the PRF inside PBKDF2, not a signature, so its collision weakness does not
 * apply; the iteration count is what makes guessing expensive. Keeping one KDF
 * also means a file written on a new phone restores on an old one.
 */
object EncryptedBackup {

    /** Shortest password the export dialog accepts, counted in characters. */
    const val MIN_PASSWORD_LENGTH: Int = 4

    /** Length the password guidance recommends, without enforcing it. */
    const val RECOMMENDED_PASSWORD_LENGTH: Int = 8

    /** Suffix of an encrypted backup. It is deliberately not `.json`. */
    const val FILE_SUFFIX: String = ".empbackup"

    const val MIME_TYPE: String = "application/octet-stream"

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

    /** The outcome of opening an encrypted file. */
    sealed interface ReadResult {
        data class Success(val json: String) : ReadResult
        object NotEncrypted : ReadResult
        object WrongPassword : ReadResult
        object Invalid : ReadResult
    }

    /** True when [bytes] starts with the encrypted backup marker. */
    fun isEncrypted(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && MAGIC.indices.all { bytes[it] == MAGIC[it] }

    /**
     * A new, unique file name for one export.
     *
     * The timestamp is part of the name, and [index] separates two exports that
     * land in the same millisecond, so the writer never has to overwrite an
     * earlier file to make room for this one.
     */
    fun newFileName(now: Long = System.currentTimeMillis(), index: Int = 0): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(now))
        val attempt = if (index <= 0) "" else "-$index"
        return "$FILE_PREFIX$stamp$attempt$FILE_SUFFIX"
    }

    /**
     * Encrypts [plaintext] with a key derived from [password].
     *
     * The returned bytes are the complete file, header included. A password
     * shorter than [MIN_PASSWORD_LENGTH] is rejected here as well as in the
     * dialog, so no caller can accidentally write a file the UI would refuse.
     */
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

    /**
     * Opens an encrypted file with [password].
     *
     * A file without the marker is reported as [ReadResult.NotEncrypted] before
     * any password is needed. A correct-looking file that fails its authentication
     * tag is [ReadResult.WrongPassword]: the same tag failure covers a wrong
     * password and a damaged file, and there is no way to tell them apart.
     *
     * Every parse failure is deliberately turned into [ReadResult.Invalid] rather
     * than thrown: the file comes from the picker and may be truncated, malformed
     * or hostile. The original exception carries no information the dialog can act
     * on, so it is not passed on.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun decrypt(bytes: ByteArray, password: String): ReadResult {
        if (!isEncrypted(bytes)) return ReadResult.NotEncrypted
        return try {
            decryptChecked(bytes, password)
        } catch (error: AEADBadTagException) {
            ReadResult.WrongPassword
        } catch (error: Exception) {
            // A truncated file, an unknown version, an unsupported KDF or a bad
            // length all end here. None of them can be turned into plaintext.
            ReadResult.Invalid
        }
    }

    /**
     * `ReturnCount` is suppressed here for the same reason as in
     * [parseBackupJson]: each guard rejects a different malformed shape, and
     * folding them into one expression would lose which part of the header was
     * wrong.
     */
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
}
