package com.example.album115.data.backend

import com.example.album115.data.model.CloudFile

/**
 * 云盘后端统一接口。115 开放平台与 OpenList(Alist) 各自实现。
 */
interface CloudBackend {

    /** 校验登录凭据，返回账号信息 */
    suspend fun verify(): AuthResult

    /** 递归拉取全部图片文件（内部处理分页），onProgress 回调已发现数量 */
    suspend fun listAllImages(onProgress: (Int) -> Unit = {}): List<CloudFile>

    /** 解析可直接加载的缩略图 URL（处理签名/鉴权） */
    fun resolveThumbUrl(file: CloudFile): String


    /** 解析原图 URL */
    fun resolveRawUrl(file: CloudFile): String

    /**
     * 解析含 EXIF 的真原图 URL（用于拍摄时间/设备解析与大图原图预览）。
     * 默认回退到 resolveRawUrl；115 需通过 downurl 接口换取真原图直链。
     */
    suspend fun resolveOriginalUrl(file: CloudFile): String? = resolveRawUrl(file)

    /** 图片请求需要附加的鉴权头（供 Coil ImageLoader 使用） */
    fun authHeaders(): Map<String, String>
}

sealed class AuthResult {
    data class Success(val user: String, val totalBytes: Long = 0L) : AuthResult()
    data class Failed(val message: String) : AuthResult()
}
