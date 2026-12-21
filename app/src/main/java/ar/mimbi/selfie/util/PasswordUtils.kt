package ar.mimbi.selfie.util

import java.security.MessageDigest
import java.security.SecureRandom

object PasswordUtils {
    fun generateSalt(): String {
        val random = SecureRandom()
        val salt = ByteArray(16)
        random.nextBytes(salt)
        return salt.joinToString("") { "%02x".format(it) }
    }

    fun hashPassword(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest((salt + password).toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }

    fun verifyPassword(password: String, salt: String?, storedHash: String?): Boolean {
        if (salt.isNullOrEmpty() || storedHash.isNullOrEmpty()) return false
        return hashPassword(password, salt) == storedHash
    }
}
