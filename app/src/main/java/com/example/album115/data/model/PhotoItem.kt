package com.example.album115.data.model

import kotlinx.serialization.Serializable

/**
 * 相册照片项 = 文件 + 拍摄时间 + 已解析的可加载地址。
 * captureTime 优先取 EXIF 拍摄时间，缺失时回退文件名时间戳/网盘更新时间。
 * @Serializable 用于本地缓存持久化。
 */
@Serializable
data class PhotoItem(
    val file: CloudFile,
    val captureTime: Long,
    val thumbUrl: String,
    val rawUrl: String,
    val originalUrl: String? = null, // 含 EXIF 的真原图（115 downurl 换取）
    val device: String? = null
) {
    val id: String get() = file.id
    val name: String get() = file.name
}
