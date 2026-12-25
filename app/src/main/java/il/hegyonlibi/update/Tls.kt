package il.hegyonlibi.update

import android.os.Build
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * A secure connection to GitHub from old phones (up to Android 7.1); from Android 8 nothing is touched.
 * The same as in the user's other apps (ozer-notes-android).
 *
 * Android 4.4 lacks three things:
 * 1. TLS 1.2 is there, but off.
 * 2. GitHub takes only GCM ciphers. The phone's OpenSSL knows them, but the table of names of the Java side
 *    does not, so they cannot be asked for. Their names are added to the table.
 * 3. The roots that sign GitHub's certificates today (missing up to Android 7.1): assets/update/roots.pem.
 *
 * Certificates are checked in full: first by the phone (also with one that the user installed, as of a filtered
 * network), and only when it does not know who signed, by the same check with these roots. The name of the
 * server is checked by HttpsURLConnection as always.
 */
object Tls {
    /** The name in Java and the name in OpenSSL. */
    internal val GCM = listOf(
        "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256" to "ECDHE-ECDSA-AES128-GCM-SHA256",
        "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256" to "ECDHE-RSA-AES128-GCM-SHA256",
        "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384" to "ECDHE-ECDSA-AES256-GCM-SHA384",
        "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384" to "ECDHE-RSA-AES256-GCM-SHA384",
    )

    private var factory: SSLSocketFactory? = null

    /** Before the connection is made. If it cannot be prepared, it stays as the phone makes it. */
    @Synchronized fun prepare(c: HttpsURLConnection, roots: () -> InputStream) {
        if (Build.VERSION.SDK_INT >= 26) return
        try {
            c.sslSocketFactory = factory ?: create(roots).also { factory = it }
        } catch (t: Throwable) {
            android.util.Log.w("hegyon", "[hegyon] tls: $t")
        }
    }

    private fun create(roots: () -> InputStream): SSLSocketFactory {
        val ctx = SSLContext.getInstance("TLSv1.2")
        ctx.init(null, arrayOf(Trust(manager(null), manager(roots().use { roots(it) }))), null)
        return ctx.socketFactory.let { if (Build.VERSION.SDK_INT < 21) Old(it) else it }
    }

    /** null: the certificates of the phone and of the user. */
    private fun manager(ks: KeyStore?): X509TrustManager {
        val f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        f.init(ks)
        return f.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    internal fun roots(pem: InputStream): KeyStore {
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        val cf = CertificateFactory.getInstance("X.509")
        val all = Regex("-----BEGIN CERTIFICATE-----[^-]+-----END CERTIFICATE-----").findAll(pem.bufferedReader().readText())
        all.forEachIndexed { i, m -> ks.setCertificateEntry("root$i", cf.generateCertificate(m.value.byteInputStream())) }
        return ks
    }

    /** First the phone, and if it refuses, the roots above. What both refuse is refused. */
    internal class Trust(private val system: X509TrustManager, private val extra: X509TrustManager) : X509TrustManager {
        override fun checkServerTrusted(chain: Array<X509Certificate>?, auth: String?) {
            try { system.checkServerTrusted(chain, auth) } catch (e: CertificateException) {
                try { extra.checkServerTrusted(chain, auth) } catch (_: CertificateException) { throw e }
            }
        }
        override fun checkClientTrusted(chain: Array<X509Certificate>?, auth: String?) = system.checkClientTrusted(chain, auth)
        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers + extra.acceptedIssuers
    }

    // ---------- Android 4.4 ----------

    /** The GCM ciphers first, then those that were on before (an old filter of a network may need them). */
    internal fun suites(enabled: Array<String>): Array<String> = (GCM.map { it.first } + enabled).distinct().toTypedArray()

    /** Adds the GCM ciphers to the phone's tables of names. [socket] is one of the phone's, to find its package by. */
    @Suppress("UNCHECKED_CAST")
    private fun teachGcm(socket: Socket) {
        val cls = socket.javaClass
        val n = Class.forName(cls.name.substringBeforeLast('.') + ".NativeCrypto", true, cls.classLoader)
        fun table(name: String) = n.getDeclaredField(name).apply { isAccessible = true }.get(null) as MutableMap<String, String>
        val toOpenssl = table("STANDARD_TO_OPENSSL_CIPHER_SUITES")
        val toStandard = table("OPENSSL_TO_STANDARD_CIPHER_SUITES")
        for ((java, openssl) in GCM) { toStandard[openssl] = java; toOpenssl[java] = openssl }
    }

    private class Old(private val base: SSLSocketFactory) : SSLSocketFactory() {
        private var gcm: Boolean? = null

        @Synchronized private fun fix(s: Socket): Socket {
            if (s !is SSLSocket) return s
            s.enabledProtocols = s.supportedProtocols.filter { it.startsWith("TLS") }.toTypedArray()
            if (gcm != false) try {
                if (gcm == null) teachGcm(s)
                s.enabledCipherSuites = suites(s.enabledCipherSuites)
                gcm = true
            } catch (t: Throwable) {
                gcm = false
                android.util.Log.w("hegyon", "[hegyon] gcm: $t")
            }
            return s
        }

        override fun getDefaultCipherSuites(): Array<String> = base.defaultCipherSuites
        override fun getSupportedCipherSuites(): Array<String> = base.supportedCipherSuites
        override fun createSocket(): Socket = fix(base.createSocket())
        override fun createSocket(s: Socket?, host: String?, port: Int, close: Boolean): Socket = fix(base.createSocket(s, host, port, close))
        override fun createSocket(host: String?, port: Int): Socket = fix(base.createSocket(host, port))
        override fun createSocket(host: String?, port: Int, from: InetAddress?, fromPort: Int): Socket = fix(base.createSocket(host, port, from, fromPort))
        override fun createSocket(host: InetAddress?, port: Int): Socket = fix(base.createSocket(host, port))
        override fun createSocket(host: InetAddress?, port: Int, from: InetAddress?, fromPort: Int): Socket = fix(base.createSocket(host, port, from, fromPort))
    }
}
