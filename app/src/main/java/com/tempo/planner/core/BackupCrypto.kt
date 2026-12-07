package com.tempo.planner.core

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Why a backup file could not be opened. The message is shown to the user as is. */
sealed class BackupException(message: String) : Exception(message) {
    class NotABackup : BackupException("This file is not a Vektor backup, or it is damaged.")
    class TooNew : BackupException("This backup was made by a newer version of Vektor. Update Vektor and try again.")
    class WrongPassword : BackupException("Wrong password, or the file was changed. Check the password and try again.")

    /** The message in the app language. */
    fun text(greek: Boolean): String = if (!greek) message.orEmpty() else when (this) {
        is NotABackup -> "Αυτό το αρχείο δεν είναι αντίγραφο του Vektor ή είναι κατεστραμμένο."
        is TooNew -> "Αυτό το αντίγραφο φτιάχτηκε από νεότερη έκδοση του Vektor. Ενημερώστε το Vektor και δοκιμάστε ξανά."
        is WrongPassword -> "Λάθος κωδικός ή το αρχείο έχει αλλάξει. Ελέγξτε τον κωδικό και δοκιμάστε ξανά."
    }
}

/**
 * Password-protected backup file.
 *
 * Layout: header (42 bytes) then AES-256-GCM ciphertext with its 16-byte tag.
 * Header = "TEMPOBAK" | format version (1 byte) | key-derivation id (1 byte, 1 = PBKDF2-HMAC-SHA256)
 *          | iterations (4 bytes) | salt (16 bytes) | nonce (12 bytes).
 * The whole header is authenticated too, so changing any byte of the file makes it unreadable.
 * The key is derived from the password with a fresh random salt for every backup.
 */
object BackupCrypto {
    const val FORMAT_VERSION = 1
    const val DEFAULT_ITERATIONS = 600_000
    const val MIN_PASSWORD_LENGTH = 8

    private val MAGIC = "TEMPOBAK".toByteArray(Charsets.US_ASCII)
    private const val KDF_PBKDF2_SHA256: Byte = 1
    private const val SALT_LEN = 16
    private const val NONCE_LEN = 12
    private const val TAG_BITS = 128
    private val HEADER_LEN = MAGIC.size + 1 + 1 + 4 + SALT_LEN + NONCE_LEN
    private const val MIN_ITERATIONS = 10_000
    private const val MAX_ITERATIONS = 10_000_000

    fun isLikelyBackup(bytes: ByteArray): Boolean =
        bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    fun encrypt(
        plain: ByteArray,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
        random: SecureRandom = SecureRandom(),
    ): ByteArray {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS)
        val salt = ByteArray(SALT_LEN).also(random::nextBytes)
        val nonce = ByteArray(NONCE_LEN).also(random::nextBytes)
        val header = ByteBuffer.allocate(HEADER_LEN)
            .put(MAGIC).put(FORMAT_VERSION.toByte()).put(KDF_PBKDF2_SHA256).putInt(iterations).put(salt).put(nonce)
            .array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        if (!isLikelyBackup(file)) throw BackupException.NotABackup()
        if (file.size < HEADER_LEN + TAG_BITS / 8) throw BackupException.NotABackup()
        val buf = ByteBuffer.wrap(file)
        buf.position(MAGIC.size)
        val version = buf.get().toInt() and 0xFF
        if (version > FORMAT_VERSION) throw BackupException.TooNew()
        if (version < 1) throw BackupException.NotABackup()
        val kdf = buf.get()
        if (kdf != KDF_PBKDF2_SHA256) throw BackupException.TooNew()
        val iterations = buf.int
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) throw BackupException.NotABackup()
        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val nonce = ByteArray(NONCE_LEN).also { buf.get(it) }
        val header = file.copyOfRange(0, HEADER_LEN)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt, iterations), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(header)
            cipher.doFinal(file, HEADER_LEN, file.size - HEADER_LEN)
        } catch (_: AEADBadTagException) {
            throw BackupException.WrongPassword()
        } catch (_: GeneralSecurityException) {
            // Some providers report a failed tag check with a more general exception.
            throw BackupException.WrongPassword()
        }
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(key, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
