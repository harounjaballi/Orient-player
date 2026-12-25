package com.example

import com.example.core.EitherTrustManager
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

class OldDevicesTest {
    private fun manager(accepts: Boolean) = object : X509TrustManager {
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) { if (!accepts) throw CertificateException() }
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = checkServerTrusted(chain, authType)
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun check(device: Boolean, extra: Boolean) =
        EitherTrustManager(manager(device), manager(extra)).checkServerTrusted(emptyArray(), "RSA")

    @Test
    fun unCertificatInconnuResteRefuse() {
        check(device = true, extra = false)
        check(device = false, extra = true)
        assertThrows(CertificateException::class.java) { check(device = false, extra = false) }
    }
}
