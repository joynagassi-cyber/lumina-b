package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Empreinte des codes PIN.
 *
 * Le PIN n'est jamais conservé en clair. Les nouveaux codes sont dérivés avec
 * PBKDF2 (HMAC-SHA256 lorsque la plateforme le propose, sinon HMAC-SHA1) et
 * un sel aléatoire. L'empreinte stocke elle-même son schéma :
 * `pbkdf2-sha256$120000$<hex>`.
 *
 * Les empreintes historiques `SHA-256(sel + PIN)` restent acceptées pour ne
 * pas bloquer les installations existantes ; elles sont remplacées par une
 * empreinte PBKDF2 dès la première connexion réussie (voir [needsUpgrade]).
 */
object PinHasher {

    private const val SALT_BYTES = 16
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SCHEME_PBKDF2_SHA256 = "pbkdf2-sha256"
    private const val SCHEME_PBKDF2_SHA1 = "pbkdf2-sha1"

    fun newSalt(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return bytes.toHex()
    }

    /** Calcule une empreinte PBKDF2 auto-décrite pour un nouveau PIN. */
    fun hash(pin: String, salt: String): String {
        val scheme = preferredScheme()
        return "$scheme\$$ITERATIONS\$${derive(pin, salt, scheme, ITERATIONS).toHex()}"
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean {
        if (expectedHash.isBlank()) return false
        val parts = expectedHash.split('$')
        if (parts.size == 3 && parts[0].startsWith("pbkdf2-")) {
            val scheme = parts[0]
            val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..2_000_000 } ?: return false
            val expected = parts[2]
            val computed = derive(pin, salt, scheme, iterations).toHex()
            return constantTimeEquals(computed, expected.lowercase(Locale.ROOT))
        }
        // Ancienne empreinte : SHA-256(sel + PIN)
        return constantTimeEquals(legacyHash(pin, salt), expectedHash.lowercase(Locale.ROOT))
    }

    /** Vrai si l'empreinte stockée doit être remplacée après une connexion réussie. */
    fun needsUpgrade(expectedHash: String): Boolean {
        val parts = expectedHash.split('$')
        if (parts.size != 3) return true
        val iterations = parts[1].toIntOrNull() ?: return true
        return iterations < ITERATIONS || parts[0] != preferredScheme()
    }

    /** Empreinte historique conservée pour vérifier les PIN déjà enregistrés. */
    internal fun legacyHash(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt.toByteArray(Charsets.UTF_8))
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return digest.digest().toHex()
    }

    private fun preferredScheme(): String = when {
        isAvailable("PBKDF2WithHmacSHA256") -> SCHEME_PBKDF2_SHA256
        else -> SCHEME_PBKDF2_SHA1
    }

    private fun isAvailable(algorithm: String): Boolean =
        runCatching { SecretKeyFactory.getInstance(algorithm) }.isSuccess

    private fun derive(pin: String, salt: String, scheme: String, iterations: Int): ByteArray {
        val algorithm = when (scheme) {
            SCHEME_PBKDF2_SHA256 -> "PBKDF2WithHmacSHA256"
            SCHEME_PBKDF2_SHA1 -> "PBKDF2WithHmacSHA1"
            else -> throw IllegalArgumentException("Schéma de PIN inconnu")
        }
        val spec = PBEKeySpec(
            pin.toCharArray(),
            salt.toByteArray(Charsets.UTF_8),
            iterations,
            KEY_BITS
        )
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (index in a.indices) {
            diff = diff or (a[index].code xor b[index].code)
        }
        return diff == 0
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { byte -> "%02x".format(byte) }
}
