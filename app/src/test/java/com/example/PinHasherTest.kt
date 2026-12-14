package com.example

import com.example.util.PinHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun un_nouveau_pin_utilise_pbkdf2_et_non_un_simple_sha256() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("1234", salt)

        assertTrue(hash.startsWith("pbkdf2-sha"))
        assertNotEquals(PinHasher.legacyHash("1234", salt), hash)
        assertTrue(PinHasher.verify("1234", salt, hash))
        assertFalse(PinHasher.verify("4321", salt, hash))
        assertFalse(PinHasher.needsUpgrade(hash))
    }

    @Test
    fun une_ancienne_empreinte_sha256_reste_acceptee_puis_marquee_pour_mise_a_niveau() {
        val salt = PinHasher.newSalt()
        val legacy = PinHasher.legacyHash("1234", salt)

        assertTrue(PinHasher.verify("1234", salt, legacy))
        assertFalse(PinHasher.verify("0000", salt, legacy))
        assertTrue(PinHasher.needsUpgrade(legacy))
    }

    @Test
    fun un_meme_pin_produit_deux_empreintes_differentes_avec_deux_sels() {
        val first = PinHasher.hash("1234", PinHasher.newSalt())
        val second = PinHasher.hash("1234", PinHasher.newSalt())

        assertNotEquals(first, second)
    }
}
