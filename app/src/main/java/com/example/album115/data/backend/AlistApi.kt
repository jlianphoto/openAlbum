
package com.example.album115.data.backend

import com.example.album115.data.net.Http
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** 共享 JSON 解析配置（忽略未知字段，适配不同版本返回结构） */
val JsonCfg = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

/** 简单 GET 取原始文本，用于轻量校验接口 */
object HttpGet {
    fun fetchJson(url: String, token: String): String {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", token)
            .get()
            .build()
        Http.client.newCall(req).execute().use { resp ->
            return resp.body?.string().orEmpty()
        }
    }
}

/** Alist/OpenList 接口封装 */
object AlistApi {

    private val jsonMediaType = JSON_MEDIA

    fun list(url: String, token: String, req: AlistFsListReq): AlistFsListResp? {
        val body = Json.encodeToString(AlistFsListReq.serializer(), req).toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(url)
            .header("Authorization", token)
            .post(body)
            .build()
        return Http.client.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) null else runCatching {
                JsonCfg.decodeFromString(AlistFsListResp.serializer(), text)
            }.getOrNull()
        }
    }
}
