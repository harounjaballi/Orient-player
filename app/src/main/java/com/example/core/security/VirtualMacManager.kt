package com.example.core.security

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.media.MediaDrm
import android.os.Build
import android.provider.Settings
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class DeviceIdentity(
    /** Secret prouvant l'identité de l'appareil auprès du serveur : ne jamais l'afficher. */
    val installationId: String,
    val virtualMac: String,
    val activationCode: String,
    val deviceKey: String,
    val deviceModel: String,
    val deviceType: String
)

/**
 * Coordonnées de l'appareil (MAC, code, clé). Elles sont calculées à partir de l'identifiant Android,
 * donc identiques après une mise à jour, un effacement des données ou une réinstallation.
 * Ne jamais modifier ce calcul : les activations et les playlists en ligne y sont rattachées.
 */
object VirtualMacManager {
    private const val PREFS_NAME = "orient_player_secure_identity"
    private const val KEY_INSTALLATION_ID = "installation_id"
    private const val KEY_VIRTUAL_MAC = "virtual_mac"
    private const val KEY_ACTIVATION_CODE = "activation_code"
    private const val KEY_DEVICE_KEY = "device_key"

    fun getOrCreateDeviceIdentity(context: Context): DeviceIdentity {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var installationId = prefs.getString(KEY_INSTALLATION_ID, null)
        var virtualMac = prefs.getString(KEY_VIRTUAL_MAC, null)
        var activationCode = prefs.getString(KEY_ACTIVATION_CODE, null)
        var deviceKey = prefs.getString(KEY_DEVICE_KEY, null)

        if (installationId == null || virtualMac == null || activationCode == null || deviceKey == null) {
            val androidId = try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
            } catch (_: Exception) {
                ""
            }
            val seed = if (androidId.length >= 8 && androidId != "9774d56d682e549c") {
                "orient-$androidId-${Build.BOARD}-${Build.MODEL}"
            } else {
                // Box sans identifiant Android : celui de la puce DRM survit aussi à une réinstallation.
                "orient-${drmId() ?: UUID.randomUUID().toString()}"
            }
            installationId = UUID.nameUUIDFromBytes(seed.toByteArray()).toString().uppercase(Locale.ROOT)
            val codes = codesFor(seed)
            virtualMac = codes.first
            activationCode = codes.second
            deviceKey = codes.third

            prefs.edit()
                .putString(KEY_INSTALLATION_ID, installationId)
                .putString(KEY_VIRTUAL_MAC, virtualMac)
                .putString(KEY_ACTIVATION_CODE, activationCode)
                .putString(KEY_DEVICE_KEY, deviceKey)
                .commit()
        }

        val deviceType = detectDeviceType(context)
        val deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

        return DeviceIdentity(
            installationId = installationId,
            virtualMac = virtualMac,
            activationCode = activationCode,
            deviceKey = deviceKey,
            deviceModel = deviceModel,
            deviceType = deviceType
        )
    }

    /** MAC, code d'activation et clé appareil pour [seed]. Vérifié par IdentityTest. */
    internal fun codesFor(seed: String): Triple<String, String, String> {
        val hash = sha256Bytes(seed).map { it.toInt() and 0xFF }
        fun sixDigits(from: Int) = ((hash[from] shl 16) or (hash[from + 1] shl 8) or hash[from + 2]) % 900000 + 100000
        // 00:1A:79 : préfixe attendu par les portails Stalker.
        val mac = String.format(Locale.ROOT, "00:1A:79:%02X:%02X:%02X", hash[0], hash[1], hash[2])
        val code = sixDigits(3)
        return Triple(mac, String.format(Locale.ROOT, "%d-%03d", code / 1000, code % 1000), sixDigits(6).toString())
    }

    private fun drmId(): String? = try {
        val drm = MediaDrm(UUID(-0x121074568629b532L, -0x5c37d8232ae2de13L)) // Widevine
        val id = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID).joinToString("") { "%02x".format(Locale.ROOT, it) }
        @Suppress("DEPRECATION") drm.release()
        id.ifEmpty { null }
    } catch (_: Throwable) {
        null
    }

    private fun detectDeviceType(context: Context): String {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return if (uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION) {
            "Android TV / Box"
        } else {
            val screenLayout = context.resources.configuration.screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK
            if (screenLayout >= Configuration.SCREENLAYOUT_SIZE_LARGE) {
                "Android Box / Tablette"
            } else {
                "Android Smartphone"
            }
        }
    }

    private fun sha256Bytes(input: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        return digest.digest(input.toByteArray(Charsets.UTF_8))
    }
}
