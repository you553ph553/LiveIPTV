package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.ChannelLogoResolver
import com.example.data.NetworkClient
import com.example.player.PlayerHolder
import com.example.service.KeepAliveService
import java.util.concurrent.TimeUnit

class LiveIptvApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        CrashDiagnostics.installUncaughtExceptionHandler(this)
    }

    /**
     * Smooth in-session RAM cache + fresh web fetching (no stale disk cache) with snappy
     * timeouts and SVG support so channel logos always load from the web without stuttering.
     */
    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = NetworkClient.okHttp.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host.lowercase()
                val builder = req.newBuilder()
                if (req.header("User-Agent") == null) {
                    val ua = if (host.contains("wikimedia.org") || host.contains("wikipedia.org")) {
                        "LiveIPTV/${BuildConfig.VERSION_NAME} (https://github.com/you553ph553/LiveIPTV; Android)"
                    } else {
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                    }
                    builder.header("User-Agent", ua)
                }
                if (req.header("Accept") == null) {
                    builder.header("Accept", "image/webp,image/png,image/jpeg,image/svg+xml,image/*,*/*;q=0.8")
                }
                chain.proceed(builder.build())
            }
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient { imageHttpClient }
            .components {
                add(SvgDecoder.Factory(useViewBoundsAsIntrinsicSize = false))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizeBytes(14 * 1024 * 1024)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .allowHardware(true)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            ChannelLogoResolver.trimMemory(aggressive = true)
            Coil.imageLoader(this).memoryCache?.clear()
            if (!KeepAliveService.isRecordingActive && !PlayerHolder.keepAlive) {
                PlayerHolder.release(this)
            }
        } else if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE) {
            ChannelLogoResolver.trimMemory(aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
            val memCache = Coil.imageLoader(this).memoryCache
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                memCache?.clear()
            } else {
                memCache?.trimMemory(level)
            }
        }
    }
}
