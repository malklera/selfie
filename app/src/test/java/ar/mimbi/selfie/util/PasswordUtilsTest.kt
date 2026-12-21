package ar.mimbi.selfie.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordUtilsTest {

    @Test
    fun testSaltGeneration() {
        val salt1 = PasswordUtils.generateSalt()
        val salt2 = PasswordUtils.generateSalt()

        assertEquals(32, salt1.length) // 16 bytes = 32 hex chars
        assertEquals(32, salt2.length)
        assertNotEquals(salt1, salt2)
    }

    @Test
    fun testPasswordHashingAndVerification() {
        val pin = "1234"
        val salt = PasswordUtils.generateSalt()
        val hash = PasswordUtils.hashPassword(pin, salt)

        assertTrue(PasswordUtils.verifyPassword(pin, salt, hash))
        assertFalse(PasswordUtils.verifyPassword("9999", salt, hash))
        assertFalse(PasswordUtils.verifyPassword("", salt, hash))
        assertFalse(PasswordUtils.verifyPassword(pin, null, hash))
        assertFalse(PasswordUtils.verifyPassword(pin, salt, null))
    }
}
