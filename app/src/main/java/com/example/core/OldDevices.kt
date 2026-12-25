package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.R
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

// Anciennes box et télés : peu de mémoire, et une liste de certificats qui n'est plus à jour.

private const val SMALL_MEMORY_BYTES = 1_600_000_000L

/** Box d'environ 1 Go de mémoire : images et vidéo doivent en utiliser moins. */
fun Context.hasSmallMemory(): Boolean {
    val manager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val info = ActivityManager.MemoryInfo().also(manager::getMemoryInfo)
    return manager.isLowRamDevice || info.totalMem < SMALL_MEMORY_BYTES
}

/**
 * Avant Android 7.1.1, l'autorité Let's Encrypt est inconnue : beaucoup de serveurs https seraient refusés.
 * On l'ajoute aux autorités de l'appareil, sans rien retirer aux vérifications.
 */
object OldDeviceCertificates {
    private class Trust(val context: SSLContext, val manager: X509TrustManager)

    @Volatile private var trust: Trust? = null

    /** À appeler au démarrage, avant la première connexion. */
    fun install(context: Context) {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.N_MR1 || trust != null) return
        runCatching {
            val authority = context.resources.openRawResource(R.raw.isrg_root_x1).use { CertificateFactory.getInstance("X.509").generateCertificate(it) }
            val extra = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                load(null, null)
                setCertificateEntry("isrg_root_x1", authority)
            }
            val manager = EitherTrustManager(trustManager(null), trustManager(extra))
            val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(manager), null) }
            HttpsURLConnection.setDefaultSSLSocketFactory(ssl.socketFactory)
            trust = Trust(ssl, manager)
        }
    }

    fun applyTo(builder: OkHttpClient.Builder): OkHttpClient.Builder =
        trust?.let { builder.sslSocketFactory(it.context.socketFactory, it.manager) } ?: builder

    private fun trustManager(store: KeyStore?): X509TrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
}

/** Accepte un serveur reconnu par [device] ou, à défaut, par [extra]. */
internal class EitherTrustManager(private val device: X509TrustManager, private val extra: X509TrustManager) : X509TrustManager {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = try {
        device.checkServerTrusted(chain, authType)
    } catch (_: CertificateException) {
        extra.checkServerTrusted(chain, authType)
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = device.checkClientTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = device.acceptedIssuers + extra.acceptedIssuers
}
