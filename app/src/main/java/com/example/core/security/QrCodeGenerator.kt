package com.example.core.security

import android.graphics.Bitmap
import android.graphics.Color
import com.example.BuildConfig
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object QrCodeGenerator {
    fun generateActivationQrBitmap(
        virtualMac: String,
        activationCode: String,
        deviceKey: String,
        sizePx: Int = 512
    ): Bitmap {
        // Les identifiants suivent le # : ils ne sont donc jamais envoyés au serveur web ni journalisés.
        val site = BuildConfig.CLIENT_SITE_URL.trim().trimEnd('/')
        val payload = if (site.startsWith("https://")) "$site/#mac=$virtualMac&key=$deviceKey"
        else "orientplayer://activate?mac=$virtualMac&code=$activationCode&key=$deviceKey"
        return bitmap(payload, sizePx)
    }

    fun bitmap(payload: String, sizePx: Int = 512): Bitmap {
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val bitMatrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val width = bitMatrix.width
            val height = bitMatrix.height
            val pixels = IntArray(width * height)
            val darkColor = Color.parseColor("#050914")
            val lightColor = Color.parseColor("#F4F8FF")

            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (bitMatrix.get(x, y)) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, width, 0, 0, width, height)
            }
        } catch (_: Exception) {
            Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        }
    }
}
