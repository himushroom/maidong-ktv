package com.local.ktv

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.KeyStore
import java.security.cert.X509Certificate

class MicIdentityTest {
    @get:Rule val storage = TemporaryFolder()

    @Test fun oneServerKeyForOnePrivateAddress() {
        val ip = "192.168.23.41"
        val first = MicIdentity.load(storage.root, ip)
        val second = MicIdentity.load(storage.root, ip)
        assertEquals(64, first.fingerprint.length)
        assertEquals(first.fingerprint, second.fingerprint)
        val keys = KeyStore.getInstance(KeyStore.getDefaultType())
        storage.root.resolve("phone-mic.store").inputStream().use { keys.load(it, CharArray(0)) }
        assertEquals(1, keys.size())
        val leaf = keys.getCertificate("mic") as X509Certificate
        leaf.verify(first.root.publicKey)
        assertEquals(-1, leaf.basicConstraints)
        assertEquals(0, first.root.basicConstraints)
        assertTrue(leaf.subjectAlternativeNames.any { it[0] == 7 && it[1] == ip })
        assertTrue(leaf.extendedKeyUsage.contains("1.3.6.1.5.5.7.3.1"))
        assertNotEquals(first.fingerprint, MicIdentity.load(storage.root, "192.168.23.42").fingerprint)
    }

    @Test(expected = IllegalArgumentException::class)
    fun noPublicNames() {
        MicIdentity.load(storage.root, "example.com")
    }
}
