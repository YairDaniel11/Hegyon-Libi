package il.hegyonlibi.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

class UpdaterTest {
    @Test fun versionsAreNumbers() {
        assertTrue(Updater.newer("1.10", "1.9")); assertTrue(Updater.newer("v2", "1.9.9")); assertTrue(Updater.newer("1.4.1", "1.4"))
        assertFalse(Updater.newer("1.9", "1.10")); assertFalse(Updater.newer("v1.4", "1.4")); assertFalse(Updater.newer("1.4.0", "1.4"))
        assertFalse(Updater.newer("", "1.4"))
    }

    @Test fun aReleaseByItsPage() {
        val page = "https://github.com/YairDaniel11/Hegyon-Libi/releases"
        val r = Updater.fromPage("$page/tag/v1.5")!!
        assertEquals("1.5" to "$page/download/v1.5/hegyon-libi.apk", r.version to r.url)
        assertEquals(null, Updater.fromPage(page))
    }

    @Test fun aRelease() {
        val r = Updater.read("""{"tag_name":"v1.5","body":"חדש","assets":[{"name":"x.txt","browser_download_url":"no"},{"name":"hegyon-libi.apk","size":7,"browser_download_url":"https://github.com/a"}]}""")
        assertEquals(listOf("1.5", "חדש", "https://github.com/a", 7L), listOf(r.version, r.notes, r.url, r.size))
        try { Updater.read("""{"tag_name":"v1.5","assets":[]}"""); fail() } catch (_: java.io.IOException) { }
    }
}

/** The added roots are these and no others, and what both checks refuse is refused. */
class TlsTest {
    @Test fun theRoots() {
        val ks = Tls.roots(File("src/main/assets/update/roots.pem").inputStream())
        val got = ks.aliases().toList().map { a -> MessageDigest.getInstance("SHA-256").digest(ks.getCertificate(a).encoded).joinToString("") { "%02x".format(it) } }.toSet()
        assertEquals(setOf(
            "96bcec06264976f37460779acf28c5a7cfe8a3c0aae11a8ffcee05c0bddf08c6", // ISRG Root X1
            "69729b8e15a86efc177a57afb7171dfc64add28c2fca8cf1507e34453ccb1470", // ISRG Root X2
            "4ff460d54b9c86dabfbcfc5712e0400d2bed3fbc4d4fbdaa86e06adcd2a9ad7a", // USERTrust ECC
            "e793c9b02fd8aa13e21c31228accb08119643b749c898964b1746d46c3d4cbd2", // USERTrust RSA
            "c90f26f0fb1b4018b22227519b5ca2b53e2ca5b3be5cf18efe1bef47380c5383", // Sectigo E46
            "7bb647a62aeeac88bf257aa522d01ffea395e0ab45c73f93f65654ec38f25a06", // Sectigo R46
            "cb3ccbb76031e5e0138f8dd39a23f9de47ffc35e43c1144cea27d46a5ab1cb5f", // DigiCert Global G2
            "31ad6648f8104138c738f39ea4320133393e3a18cc02296ef97c2ac9ef6731d0", // DigiCert Global G3
        ), got)
    }

    private class Judge(val e: CertificateException?) : X509TrustManager {
        var asked = 0
        override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
        override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) { asked++; e?.let { throw it } }
        override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
    }

    @Test fun whoDecides() {
        val yes = Judge(null); val no = Judge(CertificateException("extra"))
        Tls.Trust(yes, no).checkServerTrusted(null, "RSA")
        assertEquals(1 to 0, yes.asked to no.asked)
        Tls.Trust(no, yes).checkServerTrusted(null, "RSA")
        assertEquals(2 to 1, yes.asked to no.asked)
        val first = CertificateException("system")
        try { Tls.Trust(Judge(first), no).checkServerTrusted(null, "RSA") } catch (e: CertificateException) { assertSame(first, e); return }
        fail("a certificate that both refused was accepted")
    }

    @Test fun gcmFirstAndNothingLost() {
        val s = Tls.suites(arrayOf("A", Tls.GCM[1].first, "B"))
        assertEquals(Tls.GCM.map { it.first } + listOf("A", "B"), s.toList())
    }
}
