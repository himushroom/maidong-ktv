package com.local.ktv

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** One TV and one IP. Only the server key and public chain go into the app's no-backup directory. */
internal class MicIdentity private constructor(val tls: SSLContext, val root: X509Certificate) {
    val fingerprint = MessageDigest.getInstance("SHA-256").digest(root.encoded)
        .joinToString("") { "%02X".format(it) }

    companion object {
        private val random = SecureRandom()

        @Synchronized
        fun load(directory: File, ip: String): MicIdentity {
            require(com.local.phoneaudio.Vban.privateAddress(ip) != null)
            val file = File(directory, "phone-mic.store")
            val keys = KeyStore.getInstance(KeyStore.getDefaultType())
            // File privacy comes from the application sandbox. No shared secret is shipped in the APK.
            val password = CharArray(0)
            val valid = runCatching {
                file.inputStream().use { keys.load(it, password) }
                val leaf = keys.getCertificate("mic") as X509Certificate
                leaf.checkValidity()
                leaf.subjectAlternativeNames.any { it[0] == 7 && it[1] == ip }
            }.getOrDefault(false)
            if (!valid) {
                keys.load(null, password)
                create(keys, ip, password)
                file.outputStream().use { keys.store(it, password) }
            }
            val manager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            manager.init(keys, password)
            val context = SSLContext.getInstance("TLS")
            context.init(manager.keyManagers, null, random)
            return MicIdentity(context, keys.getCertificateChain("mic")[1] as X509Certificate)
        }

        private fun create(keys: KeyStore, ip: String, password: CharArray) {
            val generator = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
            val issuer = generator.generateKeyPair()
            val server = generator.generateKeyPair()
            val now = System.currentTimeMillis()
            val start = Date(now - 3600000L)
            val end = Date(now + 180L * 86400000)
            val name = X500Name("CN=Maidong KTV ${BigInteger(48, random).toString(16)}")
            val utils = JcaX509ExtensionUtils()
            fun sign(builder: JcaX509v3CertificateBuilder): X509Certificate {
                val signer = JcaContentSignerBuilder("SHA256withECDSA").build(issuer.private)
                val cert = builder.build(signer)
                return CertificateFactory.getInstance("X.509")
                    .generateCertificate(cert.encoded.inputStream()) as X509Certificate
            }
            val ca = JcaX509v3CertificateBuilder(name, BigInteger(128, random), start, end, name, issuer.public)
            ca.addExtension(Extension.basicConstraints, true, BasicConstraints(0))
            ca.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign))
            ca.addExtension(Extension.subjectKeyIdentifier, false, utils.createSubjectKeyIdentifier(issuer.public))
            val root = sign(ca)
            val tls = JcaX509v3CertificateBuilder(name, BigInteger(128, random), start, end,
                X500Name("CN=Maidong microphone"), server.public)
            tls.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
            tls.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
            tls.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
            tls.addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.iPAddress, ip)))
            tls.addExtension(Extension.authorityKeyIdentifier, false, utils.createAuthorityKeyIdentifier(issuer.public))
            keys.setKeyEntry("mic", server.private, password, arrayOf(sign(tls), root))
            // No more certificates can be signed with this CA once its ephemeral key is gone.
        }
    }
}
