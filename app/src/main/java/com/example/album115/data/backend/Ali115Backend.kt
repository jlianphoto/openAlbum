
package com.example.album115.data.backend

import com.example.album115.data.model.CloudFile
import com.example.album115.data.net.Http
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.FormBody
import okhttp3.Request

/**
 * 115 开放平台后端实现。
 *
 * 端点来源：OpenList 官方 SDK github.com/OpenListTeam/115-sdk-go (const.go)
 *   - 业务 API base : https://proapi.115.com
 *   - 鉴权 API base : https://passportapi.115.com
 *   - 刷新 Token    : POST /open/refreshToken  (form: refresh_token)  成功判定 code==0
 *   - 用户信息      : GET  /open/user/info     (Bearer)               成功判定 state==true
 *   - 文件列表      : GET  /open/ufile/files   (query: cid/offset/limit/show_dir)
 *   - 鉴权头        : Authorization: Bearer <access_token>
 * 文件项字段：fid/pid/fc(0目录1文件)/fn/fs/upt/thumb(缩略图URL)/uo(原图URL)/pc
 */

private const val API_BASE = "https://proapi.115.com"
private const val AUTH_BASE = "https://passportapi.115.com"
private const val UA =
    "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

// 通用响应包装 {state, code, message, data}
@Serializable
data class P115Resp(
    val state: Boolean = false,
    val code: Long = 0L,
    val message: String? = null,
    val data: JsonElement? = null
)

// 刷新 Token 响应（passportapi，成功判定 code==0，data 内含 token）
@Serializable
data class P115TokenResp(
    val state: Int = 0,
    val code: Int = -1,
    val message: String? = null,
    val error: String? = null,
    val errno: Int = 0,
    val data: P115TokenData? = null
)

@Serializable
data class P115TokenData(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long = 0L
)

// 文件列表单项（115 精简字段名）
@Serializable
data class P115FileItem(
    val fid: String = "",
    val pid: String = "",
    val fc: Int = 1,           // 0=folder, 1=file
    val fn: String = "",
    val fs: Long = 0L,
    val upt: Long = 0L,        // 修改时间(秒)
    val uet: Long = 0L,
    val thumb: String? = null, // 缩略图 URL
    val uo: String? = null,    // 原图 URL
    val pc: String? = null,    // 提取码
    val ico: String? = null    // 后缀名
)

class Ali115Backend(
    private var accessToken: String,
    private var refreshToken: String,
    private val onTokenRefreshed: (String, String, Long) -> Unit = { _, _, _ -> }
) : CloudBackend {

    override suspend fun verify(): AuthResult {
        return try {
            // 先用 access_token 拉用户信息校验
            if (fetchUserInfo()) return AuthResult.Success(user = "115 用户")

            // 失败则尝试刷新一次再校验
            if (refreshToken.isNotBlank() && refreshTokenAccessToken()) {
                if (fetchUserInfo()) return AuthResult.Success(user = "115 用户")
            }
            AuthResult.Failed("Access Token 无效或已过期，请检查 Token")
        } catch (e: Exception) {
            AuthResult.Failed("连接失败: ${e::class.simpleName} ${e.message ?: "(无详情)"}")
        }
    }

    private fun fetchUserInfo(): Boolean {
        val req = Request.Builder()
            .url("$API_BASE/open/user/info")
            .header("Authorization", "Bearer $accessToken")
            .header("User-Agent", UA)
            .get()
            .build()
        return Http.client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return@use false
            val parsed = runCatching {
                JsonCfg.decodeFromString(P115Resp.serializer(), text)
            }.getOrNull()
            parsed?.state == true
        }
    }

    /** OAuth2 refresh_token 刷新（passportapi，成功判定 code==0） */
    private fun refreshTokenAccessToken(): Boolean {
        return try {
            val form = FormBody.Builder()
                .add("refresh_token", refreshToken)
                .build()
            val req = Request.Builder()
                .url("$AUTH_BASE/open/refreshToken")
                .header("User-Agent", UA)
                .post(form)
                .build()
            Http.client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val parsed = runCatching {
                    JsonCfg.decodeFromString(P115TokenResp.serializer(), text)
                }.getOrNull()
                val d = parsed?.data
                if (parsed?.code == 0 && !d?.accessToken.isNullOrBlank()) {
                    accessToken = d!!.accessToken!!
                    refreshToken = d.refreshToken?.takeIf { it.isNotBlank() } ?: refreshToken
                    val expiresAt =
                        System.currentTimeMillis() + (d.expiresIn.coerceAtLeast(3600L)) * 1000L
                    onTokenRefreshed(accessToken, refreshToken, expiresAt)
                    true
                } else false
            }
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun listAllImages(onProgress: (Int) -> Unit): List<CloudFile> {

        val images = ArrayList<CloudFile>()
        var authInvalid = false
        // BFS 遍历目录；根目录 cid = "0"
        val dirs = ArrayDeque<String>().apply { addLast("0") }
        while (dirs.isNotEmpty()) {
            val cid = dirs.removeFirst()
            var offset = 0L
            val limit = 200L
            var refreshedOnce = false
            while (true) {
                val url = buildString {
                    append("$API_BASE/open/ufile/files")
                    append("?cid=").append(cid)
                    append("&offset=").append(offset)
                    append("&limit=").append(limit)
                    append("&show_dir=1")
                    append("&cur=0")
                    append("&asc=0")
                    append("&o=user_utime")
                }
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .header("User-Agent", UA)
                    .get()
                    .build()
                val resp = Http.client.newCall(req).execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    runCatching {
                        JsonCfg.decodeFromString(P115Resp.serializer(), text)
                    }.getOrNull()
                } ?: break

                if (resp.state != true) {
                    // 可能是 token 过期，刷新一次重试当前目录
                    if (!refreshedOnce && refreshToken.isNotBlank() && refreshTokenAccessToken()) {
                        refreshedOnce = true
                        continue
                    }
                    // 刷新后仍失败：凭据彻底失效（根目录失败标记）
                    if (cid == "0") authInvalid = true
                    break
                }
                val list = decodeFileList(resp.data) ?: break
                for (it in list) {
                    if (it.fc == 0) {
                        dirs.addLast(it.fid)
                    } else if (it.fn.isImageName()) {
                        images.add(
                            CloudFile(
                                id = it.fid,
                                name = it.fn,
                                path = it.fn,
                                size = it.fs,
                                mimeType = it.fn.toMime(),
                                isImage = true,
                                updatedAt = if (it.upt > 0) it.upt * 1000L else it.uet * 1000L,
                                thumbUrl = it.thumb,
                                rawUrl = it.uo,
                                pickCode = it.pc
                            )
                        )
                    }
                }
                onProgress(images.size)
                if (list.size < limit) break
                offset += limit
            }
        }
        if (authInvalid && images.isEmpty()) {
            throw IllegalStateException("登录已失效，请重新登录")
        }
        return images
    }

    private fun decodeFileList(el: JsonElement?): List<P115FileItem>? {
        if (el == null || el is JsonNull) return null
        return runCatching {
            JsonCfg.decodeFromJsonElement(ListSerializer(P115FileItem.serializer()), el)
        }.getOrNull()
    }

    override fun resolveThumbUrl(file: CloudFile): String {
        // 115 files 接口直接返回 thumb 缩略图 URL
        return file.thumbUrl ?: ""
    }

    override fun resolveRawUrl(file: CloudFile): String {
        // 115 files 接口直接返回 uo 原图 URL（thumb CDN，无 EXIF，仅作降级预览）
        return file.rawUrl ?: file.thumbUrl ?: ""
    }

    private val originalUrlCache = HashMap<String, String>()

    /**
     * 通过 downurl 接口换取含 EXIF 的真原图直链。
     * 实测 thumb.115.com 的 uo 会剥离 EXIF，必须走 downurl 才能拿到拍摄时间/设备。
     * pick_code 参数实际传文件提取码 pc；结果按 fid 缓存避免重复请求。
     */
    override suspend fun resolveOriginalUrl(file: CloudFile): String? {
        originalUrlCache[file.id]?.let { return it }
        val pc = file.pickCode?.takeIf { it.isNotBlank() }
        val fetched = try {
            val form = FormBody.Builder().apply {
                if (pc != null) add("pick_code", pc) else add("file_id", file.id)
            }.build()
            val req = Request.Builder()
                .url("$API_BASE/open/ufile/downurl")
                .header("Authorization", "Bearer $accessToken")
                .header("User-Agent", UA)
                .post(form)
                .build()
            Http.client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val parsed = runCatching {
                    JsonCfg.decodeFromString(P115Resp.serializer(), text)
                }.getOrNull()
                if (parsed?.state != true && parsed?.code != 0L) return@use null
                extractFirstUrl(parsed?.data)
            }
        } catch (e: Exception) {
            null
        }
        if (!fetched.isNullOrBlank()) originalUrlCache[file.id] = fetched
        return fetched ?: file.rawUrl
    }

    /**
     * 递归从 downurl 响应 data 中提取第一个真实下载直链。
     * 115 downurl 实测返回结构为 data = { "<fid>": { "file_name":..., "url":"https://..." } }，
     * url 为直接字符串；为兼容 data 为数组、url 为嵌套对象等差异，做防御性递归解析。
     */
    private fun extractFirstUrl(el: JsonElement?, depth: Int = 0): String? {
        if (el == null || el is JsonNull || depth > 6) return null
        return when (el) {
            is JsonObject -> {
                val direct = el["url"]
                if (direct is JsonPrimitive && direct.isString &&
                    direct.contentOrNull?.startsWith("http") == true) {
                    return direct.contentOrNull
                }
                for ((k, v) in el) {
                    if (v is JsonPrimitive && v.isString &&
                        v.contentOrNull?.startsWith("http") == true &&
                        k.contains("url", ignoreCase = true)) {
                        return v.contentOrNull
                    }
                }
                for ((_, v) in el) {
                    val r = extractFirstUrl(v, depth + 1)
                    if (r != null) return r
                }
                null
            }
            is kotlinx.serialization.json.JsonArray -> {
                for (item in el) {
                    val r = extractFirstUrl(item, depth + 1)
                    if (r != null) return r
                }
                null
            }
            is JsonPrimitive ->
                if (el.isString && el.contentOrNull?.startsWith("http") == true) el.contentOrNull else null
            else -> null
        }
    }

    override fun authHeaders(): Map<String, String> = mapOf(
        "Authorization" to "Bearer $accessToken",
        "User-Agent" to UA
    )
}
