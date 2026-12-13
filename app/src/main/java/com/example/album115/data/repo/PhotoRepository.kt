
package com.example.album115.data.repo

import android.content.Context
import androidx.exifinterface.media.ExifInterface
import com.example.album115.data.backend.CloudBackend
import com.example.album115.data.model.CloudFile
import com.example.album115.data.model.PhotoItem
import com.example.album115.data.net.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * 图片仓库：拉取全量图片 -> 取含 EXIF 真原图 -> 解析拍摄时间/设备 -> 排序。
 * 输出为 Flow，支持加载进度回调。
 *
 * 拍摄时间优先级：EXIF DateTimeOriginal > 文件名时间戳(IMG_YYYYMMDD_HHMMSS) > 网盘更新时间。
 * 设备信息仅来自真原图 EXIF（115 thumb CDN 的 uo 会剥离 EXIF，需走 downurl 取原图）。
 */
class PhotoRepository(private val context: Context) {

    fun loadPhotos(backend: CloudBackend): Flow<LoadState> = flow {
        emit(LoadState.Progress(0, "正在扫描网盘图片…"))
        val files = backend.listAllImages { }
        emit(LoadState.Progress(files.size, "共发现 ${files.size} 张图片，正在读取拍摄信息…"))

        // 限制并发，避免瞬时打满连接池与临时文件
        val sem = Semaphore(8)
        val photos = coroutineScope {
            files.map { file ->
                async(Dispatchers.IO) {
                    sem.withPermit { buildPhoto(backend, file) }
                }
            }.awaitAll()
        }.sortedByDescending { it.captureTime }

        emit(LoadState.Done(photos))
    }.flowOn(Dispatchers.IO)

    private suspend fun buildPhoto(backend: CloudBackend, file: CloudFile): PhotoItem {
        val thumbUrl = backend.resolveThumbUrl(file)
        val rawUrl = backend.resolveRawUrl(file)
        // 含 EXIF 的真原图（115 走 downurl，其它后端回退 rawUrl）
        val originalUrl = runCatching { backend.resolveOriginalUrl(file) }.getOrNull()
        val exifSource = originalUrl ?: rawUrl

        var captureTime = parseNameTime(file.name) ?: file.updatedAt
        var device: String? = null

        if (!exifSource.isNullOrBlank()) {
            runCatching {
                val req = Request.Builder().apply {
                    url(exifSource)
                    header("User-Agent", "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36")
                    header("Referer", "https://115.com/")
                    backend.authHeaders().forEach { (k, v) -> header(k, v) }
                }.build()
                Http.client.newCall(req).execute().use { resp ->
                    resp.body?.byteStream()?.use { input ->
                        val tmp = File(context.cacheDir, "exif_${file.id.hashCode()}.img")
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0
                            var n = input.read(buf)
                            while (n > 0 && total < 256 * 1024) { // EXIF APP1 段通常 <256KB，足够且省流量
                                out.write(buf, 0, n)
                                total += n
                                n = input.read(buf)
                            }
                        }
                        tmp.inputStream().use { fis ->
                            val exif = ExifInterface(fis)
                            val dt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                            captureTime = parseExifDate(dt)
                                ?: parseNameTime(file.name)
                                ?: file.updatedAt
                            val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
                            val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
                            device = listOfNotNull(make, model).joinToString(" ").ifBlank { null }
                        }
                        tmp.delete()
                    }
                }
            }
        }
        return PhotoItem(
            file = file,
            captureTime = captureTime,
            thumbUrl = thumbUrl,
            rawUrl = rawUrl,
            originalUrl = originalUrl,
            device = device
        )
    }

    /** 从文件名解析拍摄时间，兼容 IMG_20261209_183219 / 2026-12-09 18:32:19 等。 */
    private fun parseNameTime(name: String): Long? {
        val m = NAME_TIME.find(name) ?: return null
        val (y, mo, d, h, mi, s) = m.destructured
        return runCatching {
            val cal = Calendar.getInstance()
            cal.set(y.toInt(), mo.toInt() - 1, d.toInt(), h.toInt(), mi.toInt(), s.toInt())
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }.getOrNull()
    }

    private fun parseExifDate(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        val patterns = listOf("yyyy:MM:dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss")
        for (p in patterns) {
            runCatching {
                return SimpleDateFormat(p, Locale.US).parse(s)?.time
            }
        }
        return null
    }

    companion object {
        private val NAME_TIME = Regex(
            "(\\d{4})[-_]?(\\d{2})[-_]?(\\d{2})[-_T ](\\d{2})[-_:]?(\\d{2})[-_:]?(\\d{2})"
        )
    }
}

sealed class LoadState {
    data class Progress(val count: Int, val message: String) : LoadState()
    data class Done(val photos: List<PhotoItem>) : LoadState()
    data class Error(val message: String) : LoadState()
}
