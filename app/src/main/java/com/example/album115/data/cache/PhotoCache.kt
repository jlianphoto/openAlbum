package com.example.album115.data.cache

import android.content.Context
import com.example.album115.data.model.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 图片列表本地持久化缓存。
 * 根治"切后台重开丢数据"：冷启动先秒显缓存，后台再静默刷新；
 * 刷新失败时保留缓存，不再退化为"暂无图片"。
 */
class PhotoCache(context: Context) {

    private val file = File(context.filesDir, "photo_cache.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(PhotoItem.serializer())

    suspend fun load(): List<PhotoItem> = withContext(Dispatchers.IO) {
        runCatching {
            if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun save(photos: List<PhotoItem>) {
        if (photos.isEmpty()) return // 空结果不覆盖已有缓存，避免误清
        withContext(Dispatchers.IO) {
            runCatching { file.writeText(json.encodeToString(serializer, photos)) }
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        runCatching { if (file.exists()) file.delete() }
    }
}
