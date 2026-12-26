package com.yue.health.feature.backup

import android.util.Base64
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class WebDavException(message: String) : Exception(message)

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

/** URL 拼装的纯函数（可单测）。 */
object WebDavPaths {
    const val FILE_NAME = "healthnote-backup.zip"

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
 * 极简 WebDAV 客户端（v1.10.0）：仅用 HttpURLConnection + Basic Auth，无额外依赖。
 * 支持 PROPFIND 元信息（失败回退 HEAD）、MKCOL 建目录、PUT 上传、GET 下载。
 * 备份为明文 zip；使用 https 时走系统 TLS（自签名证书需系统信任）。
 */
class WebDavClient(private val config: WebDavConfig) {

    private fun authHeader(): String? {
        if (config.username.isEmpty()) return null
        val token = Base64.encodeToString(
            "${config.username}:${config.password}".toByteArray(Charsets.UTF_8),
            Base64.NO_WRAP
        )
        return "Basic $token"
    }

    private fun open(method: String, url: String, body: ByteArray? = null, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        val conn = try {
            URL(url).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw WebDavException("服务器地址格式不正确")
        }
        conn.requestMethod = method
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        authHeader()?.let { conn.setRequestProperty("Authorization", it) }
        conn.setRequestProperty("User-Agent", WebDavUserAgents.resolve(config.userAgent))
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Length", body.size.toString())
            try {
                conn.outputStream.use { it.write(body) }
            } catch (e: IOException) {
                conn.disconnect()
                throw WebDavException("网络错误：${e.message ?: "发送数据失败"}")
            }
        }
        return conn
    }

    private fun httpError(code: Int, what: String): WebDavException = when (code) {
        401, 403 -> WebDavException("认证失败（用户名或密码错误，或无权访问）")
        404 -> WebDavException("远端路径不存在（404）")
        409 -> WebDavException("远端目录不存在（409），可能是 WebDAV 地址不正确")
        507 -> WebDavException("远端存储空间不足（507）")
        else -> WebDavException("$what 失败（HTTP $code）")
    }

    private fun readErrorBody(conn: HttpURLConnection): String =
        runCatching { conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8).take(200) } }.getOrNull().orEmpty()

    /** 读取远端备份元信息；不存在返回 null。 */
    fun metadata(): RemoteMeta? {
        val url = WebDavPaths.remoteFileUrl(config)
        val body = """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getlastmodified/><d:getetag/><d:getcontentlength/></d:prop></d:propfind>"""
            .toByteArray(Charsets.UTF_8)
        try {
            val conn = open("PROPFIND", url, body, mapOf("Depth" to "0", "Content-Type" to "application/xml; charset=utf-8"))
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return null
            }
            if (code == 207 || code == 200) {
                val text = runCatching { conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrDefault("")
                conn.disconnect()
                val lastMod = tagText(text, "getlastmodified")
                val etag = tagText(text, "getetag")
                val len = tagText(text, "getcontentlength").trim().toLongOrNull()
                if (lastMod.isNotEmpty() || etag.isNotEmpty() || (len != null && len >= 0)) {
                    // 部分服务器对不存在的文件也返回 207 + 404 propstat，没有属性值时回落 HEAD 判断
                    return RemoteMeta(
                        signature = WebDavPaths.signature(etag, lastMod, len),
                        lastModified = lastMod,
                        size = len ?: -1L
                    )
                }
            } else if (code == 401 || code == 403) {
                conn.disconnect()
                throw httpError(code, "读取远端信息")
            } else {
                conn.disconnect()
            }
        } catch (e: WebDavException) {
            throw e
        } catch (_: Exception) {
            // 继续尝试 HEAD
        }
        return headMetadata(url)
    }

    private fun headMetadata(url: String): RemoteMeta? {
        try {
            val conn = open("HEAD", url)
            val code = conn.responseCode
            if (code == 404) {
                conn.disconnect()
                return null
            }
            if (code in 200..299) {
                val etag = conn.getHeaderField("ETag")
                val lastMod = conn.getHeaderField("Last-Modified")
                val len = conn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()
                conn.disconnect()
                return RemoteMeta(WebDavPaths.signature(etag, lastMod, len), lastMod.orEmpty(), len ?: -1L)
            }
            conn.disconnect()
            if (code == 401 || code == 403) throw httpError(code, "读取远端信息")
            return null
        } catch (e: WebDavException) {
            throw e
        } catch (e: IOException) {
            throw WebDavException("网络错误：${e.message ?: "无法连接服务器"}")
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
                val conn = open("MKCOL", url)
                val code = conn.responseCode
                conn.disconnect()
                // 201 已创建；405/301 已存在；其余忽略，交给 PUT 报错定位
                if (code == 401 || code == 403) throw httpError(code, "创建远端目录")
            } catch (e: WebDavException) {
                throw e
            } catch (_: Exception) {
                // 忽略建目录失败，继续 PUT（有些服务器根目录即目标）
            }
        }
    }

    /** 上传备份 zip；返回上传后远端元信息（用于记录同步签名）。 */
    fun upload(bytes: ByteArray): RemoteMeta {
        ensureDirectory()
        val url = WebDavPaths.remoteFileUrl(config)
        val conn = try {
            open("PUT", url, bytes, mapOf("Content-Type" to "application/zip"))
        } catch (e: WebDavException) {
            throw e
        }
        val code = try {
            conn.responseCode
        } catch (e: IOException) {
            conn.disconnect()
            throw WebDavException("网络错误：${e.message ?: "上传失败"}")
        }
        if (code !in 200..299) {
            val detail = readErrorBody(conn)
            conn.disconnect()
            throw when (code) {
                401, 403 -> WebDavException("认证失败（用户名或密码错误，或无权写入）")
                404 -> WebDavException("远端目录不存在（404），请检查服务器地址")
                409 -> WebDavException("远端目录不存在（409），请检查远程目录名称")
                507 -> WebDavException("远端存储空间不足（507）")
                else -> WebDavException("上传失败（HTTP $code）" + if (detail.isBlank()) "" else "：$detail")
            }
        }
        val etag = conn.getHeaderField("ETag")
        val lastMod = conn.getHeaderField("Last-Modified")
        conn.disconnect()
        val sig = if (etag != null || lastMod != null) {
            WebDavPaths.signature(etag, lastMod, bytes.size.toLong())
        } else {
            // 尽量再查一次远端元信息；查不到就用长度 + 时间兜底
            runCatching { metadata()?.signature }.getOrNull()
                ?: WebDavPaths.signature(null, System.currentTimeMillis().toString(), bytes.size.toLong())
        }
        return RemoteMeta(sig, lastMod.orEmpty(), bytes.size.toLong())
    }

    /** 下载备份 zip；不存在或失败抛 [WebDavException]。 */
    fun download(): ByteArray {
        val url = WebDavPaths.remoteFileUrl(config)
        val conn = open("GET", url)
        val code = try {
            conn.responseCode
        } catch (e: IOException) {
            conn.disconnect()
            throw WebDavException("网络错误：${e.message ?: "下载失败"}")
        }
        if (code == 404) {
            conn.disconnect()
            throw WebDavException("远端还没有备份文件，请先上传")
        }
        if (code !in 200..299) {
            val detail = readErrorBody(conn)
            conn.disconnect()
            throw when (code) {
                401, 403 -> WebDavException("认证失败（用户名或密码错误）")
                else -> WebDavException("下载失败（HTTP $code）" + if (detail.isBlank()) "" else "：$detail")
            }
        }
        return try {
            conn.inputStream.use { it.readBytes() }
        } catch (e: IOException) {
            throw WebDavException("下载中断：${e.message ?: "读取失败"}")
        } finally {
            conn.disconnect()
        }
    }
}
