package com.example.album115.data.model

import kotlinx.serialization.Serializable

/**
 * 网盘文件的统一抽象，屏蔽 115 开放平台 / OpenList(Alist) 的差异。
 * @Serializable 用于本地缓存持久化。
 */
@Serializable
data class CloudFile(
    val id: String,           // 唯一标识（115 file_id / OpenList path）
    val name: String,         // 文件名
    val path: String,         // 完整路径
    val size: Long,           // 字节
    val mimeType: String? = null,    // MIME 类型
    val isImage: Boolean = true,     // 是否图片
    val updatedAt: Long = 0L,      // 网盘更新时间(ms)
    val eTag: String? = null,
    val thumbUrl: String? = null, // 后端直接返回的缩略图 URL（115 thumb）
    val rawUrl: String? = null,   // 后端直接返回的原图 URL（115 uo，无 EXIF，仅作降级预览）
    val pickCode: String? = null  // 115 提取码(pc)，用于 downurl 取含 EXIF 的真原图
)
