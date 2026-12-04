package com.tempo.planner.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCryptoTest {
    // Fewer key-derivation rounds than the app uses, so the tests stay fast. The file format is the same.
    private val rounds = 10_000
    private val plain = "Call with Visa · Ραντεβού με τον λογιστή".toByteArray()

    private inline fun <reified T : BackupException> assertFails(block: () -> Unit) {
        try {
            block(); fail("expected ${T::class.simpleName}")
        } catch (e: BackupException) {
            assertTrue("got ${e::class.simpleName}", e is T)
        }
    }

    @Test fun roundTrip() {
        val file = BackupCrypto.encrypt(plain, "correct horse".toCharArray(), rounds)
        assertArrayEquals(plain, BackupCrypto.decrypt(file, "correct horse".toCharArray()))
    }

    @Test fun greekPassword() {
        val pw = "Καλημέρα2026!".toCharArray()
        assertArrayEquals(plain, BackupCrypto.decrypt(BackupCrypto.encrypt(plain, pw.copyOf(), rounds), pw))
    }

    @Test fun wrongPassword() {
        val file = BackupCrypto.encrypt(plain, "correct horse".toCharArray(), rounds)
        assertFails<BackupException.WrongPassword> { BackupCrypto.decrypt(file, "correct hors".toCharArray()) }
        assertFails<BackupException.WrongPassword> { BackupCrypto.decrypt(file, "".toCharArray()) }
    }

    @Test fun contentIsNotReadableInTheFile() {
        val file = BackupCrypto.encrypt("Secret meeting".toByteArray(), "password1".toCharArray(), rounds)
        assertFalse(String(file, Charsets.ISO_8859_1).contains("Secret"))
    }

    @Test fun sameDataTwiceGivesDifferentFiles() {
        val a = BackupCrypto.encrypt(plain, "password1".toCharArray(), rounds)
        val b = BackupCrypto.encrypt(plain, "password1".toCharArray(), rounds)
        assertFalse(a.contentEquals(b))
    }

    @Test fun changedByteIsDetected() {
        val file = BackupCrypto.encrypt(plain, "password1".toCharArray(), rounds)
        val body = file.copyOf().also { it[it.size - 5] = (it[it.size - 5].toInt() xor 1).toByte() }
        assertFails<BackupException.WrongPassword> { BackupCrypto.decrypt(body, "password1".toCharArray()) }
        val salt = file.copyOf().also { it[20] = (it[20].toInt() xor 1).toByte() }
        assertFails<BackupException.WrongPassword> { BackupCrypto.decrypt(salt, "password1".toCharArray()) }
    }

    @Test fun notABackup() {
        assertFails<BackupException.NotABackup> { BackupCrypto.decrypt("hello world, just a text file".toByteArray(), "x".toCharArray()) }
        assertFails<BackupException.NotABackup> { BackupCrypto.decrypt(ByteArray(0), "x".toCharArray()) }
        val cut = BackupCrypto.encrypt(plain, "password1".toCharArray(), rounds).copyOf(30)
        assertFails<BackupException.NotABackup> { BackupCrypto.decrypt(cut, "password1".toCharArray()) }
    }

    @Test fun newerFormatIsRefusedPolitely() {
        val file = BackupCrypto.encrypt(plain, "password1".toCharArray(), rounds)
        file[8] = (BackupCrypto.FORMAT_VERSION + 1).toByte()
        assertFails<BackupException.TooNew> { BackupCrypto.decrypt(file, "password1".toCharArray()) }
    }
}
