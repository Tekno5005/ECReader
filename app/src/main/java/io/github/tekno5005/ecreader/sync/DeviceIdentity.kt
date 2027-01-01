/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.annotation.SuppressLint
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.IOException
import java.net.Socket
import java.net.SocketException
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.ProviderException
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

/**
 * Bu cihazın doğrudan eşitlemedeki kimliği: Android Keystore'da üretilen ve cihazdan çıkarılamayan bir anahtar ile
 * onun kendinden imzalı sertifikası. Sertifikayı veren bir kurum yoktur; cihazlar birbirini açık anahtarının
 * özetinden ([id]) tanır, özet eşleştirmede kullanıcının karşılaştırdığı kodla doğrulanır.
 *
 * @throws IOException anahtar deposu çalışmıyor
 */
class DeviceIdentity {
    private val entry: KeyStore.PrivateKeyEntry = try {
        load() ?: create()
    } catch (e: GeneralSecurityException) {
        throw IOException(string(R.string.sync_keystore_unavailable, e.message), e)
    } catch (e: ProviderException) {
        throw IOException(string(R.string.sync_keystore_unavailable, e.message), e)
    }

    val id: String = idOf(entry.certificate as X509Certificate)

    /**
     * İki tarafın da sertifika gösterdiği TLS. TLS karşı tarafın anahtara gerçekten sahip olduğunu kanıtlar;
     * o anahtarın kabul edilip edilmeyeceğine [accept] karar verir.
     */
    fun tls(accept: (id: String) -> Boolean): SSLContext =
        SSLContext.getInstance("TLS").apply { init(arrayOf(OwnKey(entry)), arrayOf(KnownDevices(accept)), null) }

    private fun load(): KeyStore.PrivateKeyEntry? =
        KeyStore.getInstance(KEYSTORE).apply { load(null) }.getEntry(ALIAS, null) as? KeyStore.PrivateKeyEntry

    private fun create(): KeyStore.PrivateKeyEntry {
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            // TLS özeti kendisi hesaplar ve anahtara imzalatır: DIGEST_NONE. SHA-256 sertifikanın kendi imzası için.
            .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256)
            .setCertificateSubject(X500Principal("CN=ECReader"))
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, KEYSTORE).apply { initialize(spec) }.generateKeyPair()
        return checkNotNull(load()) { string(R.string.sync_key_failed) }
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "sync-identity"

        /** Açık anahtarın SHA-256 özeti (64 onaltılık hane). */
        fun idOf(certificate: X509Certificate): String =
            MessageDigest.getInstance("SHA-256").digest(certificate.publicKey.encoded).joinToString("") { "%02x".format(it) }

        /** TLS el sıkışması bitmiş bağlantıda karşıdaki cihaz. */
        fun peerOf(socket: SSLSocket): String = idOf(socket.session.peerCertificates.first() as X509Certificate)
    }
}

/** Android 8 ve 9'da yalnızca TLS 1.2 vardır; daha eskileri hiçbir cihazda kabul edilmez. */
private fun modern(supported: Array<String>) = supported.filter { it == "TLSv1.3" || it == "TLSv1.2" }.toTypedArray()

/** Boş bir kapı numarasında dinler ve bağlanandan sertifika ister. */
fun SSLContext.listen(): SSLServerSocket {
    val server = try {
        serverSocketFactory.createServerSocket(0)
    } catch (e: SocketException) {
        // Android 10, güncellemeyle gelen internet iznini ancak cihaz yeniden başlayınca uygular.
        // ServerSocket asıl hatayı taşımaz, kodu yalnızca iletide kalır.
        if (e.message?.contains("EPERM") != true) throw e
        throw IOException(string(R.string.sync_restart_needed), e)
    }
    return (server as SSLServerSocket).apply {
        needClientAuth = true
        enabledProtocols = modern(supportedProtocols)
    }
}

/** Bağlanmış [socket] üzerinde TLS'i başlatan taraf. */
fun SSLContext.wrap(socket: Socket): SSLSocket =
    (socketFactory.createSocket(socket, socket.inetAddress.hostAddress, socket.port, true) as SSLSocket).apply {
        useClientMode = true
        enabledProtocols = modern(supportedProtocols)
    }

private class OwnKey(private val entry: KeyStore.PrivateKeyEntry) : X509ExtendedKeyManager() {
    private fun aliasFor(keyType: String?) = if (keyType == "EC") NAME else null

    override fun chooseClientAlias(keyTypes: Array<String>?, issuers: Array<Principal>?, socket: Socket?) =
        keyTypes?.firstNotNullOfOrNull(::aliasFor)
    override fun chooseEngineClientAlias(keyTypes: Array<String>?, issuers: Array<Principal>?, engine: SSLEngine?) =
        keyTypes?.firstNotNullOfOrNull(::aliasFor)
    override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?) = aliasFor(keyType)
    override fun chooseEngineServerAlias(keyType: String?, issuers: Array<Principal>?, engine: SSLEngine?) = aliasFor(keyType)
    override fun getClientAliases(keyType: String?, issuers: Array<Principal>?) = aliasFor(keyType)?.let { arrayOf(it) }
    override fun getServerAliases(keyType: String?, issuers: Array<Principal>?) = aliasFor(keyType)?.let { arrayOf(it) }
    override fun getCertificateChain(alias: String?): Array<X509Certificate> = arrayOf(entry.certificate as X509Certificate)
    override fun getPrivateKey(alias: String?): PrivateKey = entry.privateKey

    private companion object {
        const val NAME = "ecreader"
    }
}

/** Sertifika kurumu ve son kullanma tarihi yerine anahtarın kendisine bakar. */
@SuppressLint("CustomX509TrustManager")
private class KnownDevices(private val accept: (String) -> Boolean) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String?) = check(chain)
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String?) = check(chain)
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    private fun check(chain: Array<X509Certificate>) {
        if (!accept(DeviceIdentity.idOf(chain.first()))) throw CertificateException(string(R.string.sync_not_paired_device))
    }
}
