
package com.example.album115.data.backend

import com.example.album115.data.model.CloudFile
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * OpenList / Alist 开放接口实现。
 * 文档: https://openlistteam.github.io  (Alist v3 兼容)
 * 该后端接口稳定，作为可确定跑通的演示路径。
 */

@Serializable
data class AlistLoginReq(val username: String, val password: String)

@Serializable
data class AlistLoginResp(val data: AlistToken? = null)

@Serializable
data class AlistToken(val token: String)

@Serializable
data class AlistFsListReq(
    val path: String,
    val page: Int = 1,
    @SerialName("per_page") val perPage: Int = 200,
    val refresh: Boolean = false
)

@Serializable
data class AlistFsListResp(
    val data: AlistFsData? = null
)

@Serializable
data class AlistFsData(
    val content: List<AlistFsItem> = emptyList()
)

@Serializable
data class AlistFsItem(
    val name: String,
    val path: String,
    val size: Long = 0L,
    @SerialName("last_modified") val lastModified: String? = null,
    val type: Int = 0, // 0=folder,1=file,2=other
    @SerialName("is_dir") val isDir: Boolean = false,
    @SerialName("thumb") val thumb: String? = null
)

class OpenListBackend(
    private val baseUrl: String,
    private val token: String
) : CloudBackend {

    private val normalizedBase = baseUrl.trimEnd('/')

    private fun api(path: String) = "$normalizedBase$path"

    override suspend fun verify(): AuthResult {
        return try {
            // Alist 提供 /api/me 返回当前用户
            val body = HttpGet.fetchJson(api("/api/me"), token)
            val ok = body.contains("\"success\":true")
            if (ok) AuthResult.Success(user = "OpenList") else AuthResult.Failed("Token 无效或已过期")
        } catch (e: Exception) {
            AuthResult.Failed("连接失败: ${e::class.simpleName} ${e.message ?: "(无详情)"}")
        }
    }

    override suspend fun listAllImages(onProgress: (Int) -> Unit): List<CloudFile> {
        val images = ArrayList<CloudFile>()
        val dirs = ArrayDeque<String>().apply { addLast("/") }
        while (dirs.isNotEmpty()) {
            val dir = dirs.removeFirst()
            var page = 1
            while (true) {
                val req = AlistFsListReq(path = dir, page = page, perPage = 200)
                val resp = AlistApi.list(api("/api/fs/list"), token, req) ?: break
                val content = resp.data?.content ?: break
                for (item in content) {
                    if (item.isDir) {
                        dirs.addLast(item.path)
                    } else if (item.name.isImageName()) {
                        images.add(
                            CloudFile(
                                id = item.path,
                                name = item.name,
                                path = item.path,
                                size = item.size,
                                mimeType = item.name.toMime(),
                                isImage = true,
                                updatedAt = parseIso(item.lastModified)
                            )
                        )
                    }
                }
                onProgress(images.size)
                if (content.size < 200) break
                page++
            }
        }
        return images
    }

    override fun resolveThumbUrl(file: CloudFile): String {
        // Alist 缩略图接口 /api/fs/thumb?path=xxx
        return api("/api/fs/thumb") + "?path=" + enc(file.path)
    }

    override fun resolveRawUrl(file: CloudFile): String {
        // Alist 直链 /api/fs/raw?path=xxx
        return api("/api/fs/raw") + "?path=" + enc(file.path)
    }

    override fun authHeaders(): Map<String, String> = mapOf("Authorization" to token)
}

internal fun String.isImageName(): Boolean {
    val ext = substringAfterLast('.', "").lowercase()
    return ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
}

internal fun String.toMime(): String {
    val ext = substringAfterLast('.', "").lowercase()
    return when (ext) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        else -> "image/jpeg"
    }
}

private fun parseIso(s: String?): Long {
    if (s.isNullOrBlank()) return 0L
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss"
    )
    for (p in patterns) {
        try {
            val t = java.text.SimpleDateFormat(p, java.util.Locale.US).parse(s)?.time
            if (t != null) return t
        } catch (e: Exception) {
        }
    }
    return 0L
}

private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")
