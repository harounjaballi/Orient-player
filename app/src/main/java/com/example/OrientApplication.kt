package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.core.CrashReports
import com.example.core.OldDeviceCertificates
import com.example.core.hasSmallMemory
import okhttp3.OkHttpClient

class OrientApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CrashReports(this).install()
        OldDeviceCertificates.install(this)
    }

    /** Affiches et logos : gardés sur l'appareil même quand le serveur IPTV l'interdit, et deux fois plus légers en mémoire. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { OldDeviceCertificates.applyTo(OkHttpClient.Builder()).build() }
        .respectCacheHeaders(false)
        .allowRgb565(true)
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(if (hasSmallMemory()) 0.1 else 0.2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes((if (hasSmallMemory()) 50L else 150L) * 1024 * 1024).build() }
        .build()
}
