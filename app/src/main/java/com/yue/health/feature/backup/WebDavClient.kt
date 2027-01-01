package com.yue.health.feature.backup

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class WebDavException(message: String, val httpCode: Int? = null) : Exception(message)

/** WebDAV 配置（password 为已解密明文，仅在内存中使用）。 */
data class WebDavConfig(
    val baseUrl: String,
    val username: String,
    val password: String,
    val dir: String = "HealthNote",
    val userAgent: String = ""
)

/** WebDAV User-Agent 取值：留空（或仅空白）用默认；提供 Zotero 8 预设供服务器校验客户端类型时使用。 */
object WebDavUserAgents {
    const val DEFAULT = "HealthNote/1.10"
    const val ZOTERO_8 = "Zotero/8.0"

    fun resolve(custom: String): String = custom.trim().ifBlank { DEFAULT }
}

/** 远端备份文件元信息：signature 用 ETag / Last-Modified / 长度组合，用于判断远端是否变化。 */
data class RemoteMeta(
    val signature: String,
    val lastModified: String = "",
    val size: Long = -1L
)

/** 下载结果：字节 + 下载响应头给出的元信息（没有 ETag / Last-Modified 时为 null）。 */
data class DownloadedBackup(val bytes: ByteArray, val meta: RemoteMeta?)

/** URL 拼装的纯函数（可单测）。 */
object WebDavPaths {
    const val FILE_NAME = "healthnote-backup.zip"

    /**
     * 上传中的临时文件名：先 PUT 到临时文件再 MOVE 覆盖正式文件（v1.17.2）。
     * 必须以 `.zip` 结尾：部分网盘（如中国科技云数据胶囊）只允许 WebDAV 上传 .zip / .prop，其它后缀直接 403。
     */
    const val TEMP_FILE_NAME = "healthnote-backup.uploading.zip"

    fun encodeSegment(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun normalizeBase(url: String): String = url.trim().trimEnd('/')

    fun joinUrl(base: String, vararg segments: String): String {
        val sb = StringBuilder(normalizeBase(base))
        for (seg in segments) {
            for (part in seg.split('/')) {
                if (part.isBlank()) continue
                if (sb.isNotEmpty()) sb.append('/')
                sb.append(encodeSegment(part))
            }
        }
        return sb.toString()
    }

    fun remoteFileUrl(config: WebDavConfig): String =
        joinUrl(config.baseUrl, config.dir, FILE_NAME)

    /** 上传临时文件 URL（与正式文件同目录，MOVE 才能原子替换）。 */
    fun tempFileUrl(config: WebDavConfig): String =
        joinUrl(config.baseUrl, config.dir, TEMP_FILE_NAME)

    /** 远端目录逐级 URL（用于 MKCOL 建目录，含远程目录嵌套的情况）。 */
    fun dirUrls(config: WebDavConfig): List<String> {
        val parts = config.dir.split('/').filter { it.isNotBlank() }
        if (parts.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val acc = ArrayList<String>()
        for (p in parts) {
            acc.add(p)
            out.add(joinUrl(config.baseUrl, acc.joinToString("/")))
        }
        return out
    }

    fun signature(etag: String?, lastModified: String?, length: Long?): String =
        listOf(etag.orEmpty().trim(), lastModified.orEmpty().trim(), length?.takeIf { it >= 0 }?.toString().orEmpty())
            .joinToString("|")
}

/**
 * WebDAV 客户端（v1.10.0；v1.17.2 起改用 OkHttp，支持 PROPFIND / MKCOL / MOVE / DELETE 等非标准方法）：
 * 说明：Android 自带 HttpURLConnection 会拒绝 GET/POST/PUT/DELETE/HEAD 之外的方法
 * （PROPFIND、MKCOL、MOVE 都收不到响应），所以原实现里 PROPFIND 一直静默退化成 HEAD、MKCOL 从未真正建目录。
 * 支持 PROPFIND 元信息（失败回退 HEAD）、MKCOL 建目录、原子上传（PUT 临时文件 + MOVE 覆盖）、GET 下载。
 * 备份为明文 zip；使用 https 时走系统 TLS（自签名证书需系统信任）。
 */
class WebDavClient(private val config: WebDavConfig) {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun authHeader(): String? {
        if (config.username.isEmpty()) return null
        val token = Base64.encodeToString(
            "${config.username}:${config.password}".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        return "Basic $token"
    }

    private fun requestBuilder(url: String): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", WebDavUserAgents.resolve(config.userAgent))
        authHeader()?.let { builder.header("Authorization", it) }
        return builder
    }

    private fun execute(request: Request): Response = try {
        client.newCall(request).execute()
    } catch (e: IOException) {
        throw WebDavException("网络错误：${e.message ?: "无法连接服务器"}")
    } catch (e: IllegalArgumentException) {
        throw WebDavException("服务器地址格式不正确")
    }

    private fun httpError(code: Int, what: String): WebDavException = when (code) {
        401, 403 -> WebDavException("认证失败（用户名或密码错误，或无权访问）")
        404 -> WebDavException("远端路径不存在（404）")
        409 -> WebDavException("远端目录不存在（409），可能是 WebDAV 地址不正确")
        507 -> WebDavException("远端存储空间不足（507）")
        else -> WebDavException("$what 失败（HTTP $code）")
    }

    private fun readErrorBody(response: Response): String =
        runCatching { response.body?.string().orEmpty().take(200) }.getOrDefault("")

    /** 读取远端备份元信息；不存在返回 null。 */
    fun metadata(): RemoteMeta? {
        val url = WebDavPaths.remoteFileUrl(config)
        val body = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getlastmodified/><d:getetag/><d:getcontentlength/></d:prop></d:propfind>"""
            .toByteArray(Charsets.UTF_8)
        try {
            val request = requestBuilder(url)
                .method("PROPFIND", body.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .header("Depth", "0")
                .build()
            execute(request).use { response ->
                val code = response.code
                if (code == 404) return null
                if (code == 401 || code == 403) throw httpError(code, "读取远端信息")
                if (code == 207 || code == 200) {
                    val text = runCatching { response.body?.string().orEmpty() }.getOrDefault("")
                    val lastMod = tagText(text, "getlastmodified")
                    val etag = tagText(text, "getetag")
                    val len = tagText(text, "getcontentlength").trim().toLongOrNull()
                    if (lastMod.isNotEmpty() || etag.isNotEmpty() || (len != null && len >= 0)) {
                        return RemoteMeta(
                            signature = WebDavPaths.signature(etag, lastMod, len),
                            lastModified = lastMod,
                            size = len ?: -1L
                        )
                    }
                }
            }
        } catch (e: WebDavException) {
            throw e
        } catch (_: Exception) {
            // 继续尝试 HEAD
        }
        return headMetadata(url)
    }

    private fun headMetadata(url: String): RemoteMeta? {
        val request = requestBuilder(url).head().build()
        execute(request).use { response ->
            val code = response.code
            if (code == 404) return null
            if (code in 200..299) {
                val etag = response.header("ETag")
                val lastMod = response.header("Last-Modified")
                val len = response.header("Content-Length")?.trim()?.toLongOrNull()
                return RemoteMeta(WebDavPaths.signature(etag, lastMod, len), lastMod.orEmpty(), len ?: -1L)
            }
            if (code == 401 || code == 403) throw httpError(code, "读取远端信息")
            return null
        }
    }

    private fun tagText(xml: String, localName: String): String =
        Regex("(?i)<(?:[A-Za-z0-9_]+:)?${Regex.escape(localName)}[^>]*>([^<]*)</").find(xml)?.groupValues?.get(1)?.trim().orEmpty()

    /** 测试连接：返回给用户看的成功说明，失败抛 [WebDavException]。 */
    fun testConnection(): String {
        val meta = metadata()
        return if (meta == null) "连接成功（远端尚无备份文件）" else "连接成功（远端已有备份）"
    }

    private fun ensureDirectory() {
        for (url in WebDavPaths.dirUrls(config)) {
            try {
                val request = requestBuilder(url).method("MKCOL", null).build()
                execute(request).use { response ->
                    if (response.code == 401 || response.code == 403) throw httpError(response.code, "创建远端目录")
                }
            } catch (e: WebDavException) {
                throw e
            } catch (_: Exception) {
                // 忽略建目录失败，继续 PUT（有些服务器根目录即目标）
            }
        }
    }

    /**
     * 原子上传备份 zip（v1.17.2）：
     * 先 PUT 到同目录临时文件 `healthnote-backup.uploading.zip`，成功后再 MOVE 覆盖正式文件
     * （`Overwrite: T`），上传中断不会损坏云端唯一的备份；
     * 服务器不接受临时文件名（400/403/405/415，如只允许上传 .zip/.prop 的网盘）时删除临时文件并降级为直接 PUT 正式文件；
     * 服务器不支持 MOVE 时同样删除临时文件并降级为直接 PUT 正式文件。
     * 返回上传后服务端当前元信息（统一以 PROPFIND 为准，避免响应头签名与下次查询不一致）。
     */
    fun upload(bytes: ByteArray): RemoteMeta {
        ensureDirectory()
        val tempUrl = WebDavPaths.tempFileUrl(config)
        val finalUrl = WebDavPaths.remoteFileUrl(config)
        val tempPutOk = try {
            putBytes(tempUrl, bytes, "上传失败")
            true
        } catch (e: WebDavException) {
            // 仅「服务器不接受该临时文件名/类型」（400/403/405/415）时降级直传正式文件；
            // 401 认证失败、404/409 目录问题、507 空间不足、网络错误都直接报，不重复上传
            val code = e.httpCode
            if (code == null || code !in intArrayOf(400, 403, 405, 415)) throw e
            false
        }
        if (!tempPutOk) {
            runCatching {
                execute(requestBuilder(tempUrl).delete().build()).close()
            }
            putBytes(finalUrl, bytes, "上传失败")
            return refreshedMeta(bytes)
        }
        if (moveOverwrite(tempUrl, finalUrl)) {
            return refreshedMeta(bytes)
        }
        runCatching {
            execute(requestBuilder(tempUrl).delete().build()).close()
        }
        putBytes(finalUrl, bytes, "上传失败")
        return refreshedMeta(bytes)
    }

    /** PUT 字节到指定 URL；2xx 成功，失败抛 [WebDavException]（携带 HTTP 状态码供调用方决定是否降级）。 */
    private fun putBytes(url: String, bytes: ByteArray, what: String): RemoteMeta? {
        val request = requestBuilder(url)
            .put(bytes.toRequestBody("application/zip".toMediaType()))
            .build()
        execute(request).use { response ->
            if (!response.isSuccessful) {
                val code = response.code
                val detail = readErrorBody(response)
                throw when (code) {
                    401 -> WebDavException("认证失败（用户名或密码错误）", code)
                    403 -> WebDavException(
                        "无权写入，或被服务器拒绝（403）；部分网盘仅允许上传 .zip 等指定文件类型",
                        code
                    )
                    404 -> WebDavException("远端目录不存在（404），请检查服务器地址", code)
                    409 -> WebDavException("远端目录不存在（409），请检查远程目录名称", code)
                    507 -> WebDavException("远端存储空间不足（507）", code)
                    else -> WebDavException(
                        "$what（HTTP $code）" + if (detail.isBlank()) "" else "：$detail",
                        code
                    )
                }
            }
            val etag = response.header("ETag")
            val lastMod = response.header("Last-Modified")
            return if (etag != null || lastMod != null) {
                RemoteMeta(WebDavPaths.signature(etag, lastMod, bytes.size.toLong()), lastMod.orEmpty(), bytes.size.toLong())
            } else {
                null
            }
        }
    }

    /** MOVE 临时文件覆盖正式文件：2xx 成功；401/507 直接报错；其余状态视为不支持 MOVE，由调用方降级。 */
    private fun moveOverwrite(fromUrl: String, toUrl: String): Boolean {
        val request = requestBuilder(fromUrl)
            .header("Destination", toUrl)
            .header("Overwrite", "T")
            .method("MOVE", null)
            .build()
        execute(request).use { response ->
            val code = response.code
            if (code in 200..299) return true
            if (code == 401 || code == 507) throw httpError(code, "上传失败")
            return false
        }
    }

    /** 上传完成后的权威元信息：查不到时用长度 + 时间兜底（下次同步会按云端当前签名判为有变化）。 */
    private fun refreshedMeta(bytes: ByteArray): RemoteMeta {
        val fresh = runCatching { metadata() }.getOrNull()
        if (fresh != null) return fresh
        return RemoteMeta(WebDavPaths.signature(null, System.currentTimeMillis().toString(), bytes.size.toLong()), "", bytes.size.toLong())
    }

    /** 下载备份 zip（含下载响应头元信息）；不存在或失败抛 [WebDavException]。 */
    fun download(): DownloadedBackup {
        val url = WebDavPaths.remoteFileUrl(config)
        val request = requestBuilder(url).get().build()
        execute(request).use { response ->
            val code = response.code
            if (code == 404) throw WebDavException("远端还没有备份文件，请先上传")
            if (!response.isSuccessful) {
                val detail = readErrorBody(response)
                throw when (code) {
                    401, 403 -> WebDavException("认证失败（用户名或密码错误）")
                    else -> WebDavException("下载失败（HTTP $code）" + if (detail.isBlank()) "" else "：$detail")
                }
            }
            val bytes = try {
                response.body?.bytes() ?: ByteArray(0)
            } catch (e: IOException) {
                throw WebDavException("下载中断：${e.message ?: "读取失败"}")
            }
            val etag = response.header("ETag")
            val lastMod = response.header("Last-Modified")
            val meta = if (etag != null || lastMod != null) {
                RemoteMeta(WebDavPaths.signature(etag, lastMod, bytes.size.toLong()), lastMod.orEmpty(), bytes.size.toLong())
            } else {
                null
            }
            return DownloadedBackup(bytes, meta)
        }
    }
}
