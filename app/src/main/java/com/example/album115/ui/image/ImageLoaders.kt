
package com.example.album115.ui.image

import android.content.Context
import coil.ImageLoader
import com.example.album115.data.backend.CloudBackend
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 构建带鉴权头的 Coil ImageLoader。
 * 网盘图片直链通常需要 Authorization / Cookie 头，这里统一注入。
 */
object ImageLoaders {

    fun build(context: Context, backend: CloudBackend?): ImageLoader {
        val base = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                var req = chain.request()
                backend?.authHeaders()?.forEach { (k, v) ->
                    req = req.newBuilder().header(k, v).build()
                }
                chain.proceed(req)
            }
            .build()

        return ImageLoader.Builder(context)
            .okHttpClient(base)
            .respectCacheHeaders(false)
            .build()
    }
}
