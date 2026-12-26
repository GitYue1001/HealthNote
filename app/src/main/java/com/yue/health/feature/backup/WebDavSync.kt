package com.yue.health.feature.backup

import com.yue.health.HealthApp
import com.yue.health.core.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed class SyncOutcome {
    data class UpToDate(val message: String) : SyncOutcome()
    data class Uploaded(val message: String, val warnings: List<String> = emptyList()) : SyncOutcome()
    data class Downloaded(val message: String, val warnings: List<String> = emptyList()) : SyncOutcome()
    data class Conflict(val message: String) : SyncOutcome()
    data class Error(val message: String) : SyncOutcome()
}

/**
 * WebDAV 同步控制器（v1.10.0）：
 * - 远端只保存一个 `healthnote-backup.zip`（与本地备份压缩包格式一致，明文）；
 * - 手动：上传 / 下载 / 立即同步；立即同步按「上次同步记录」判断本机与远端是否各自有变化，冲突时返回 Conflict 由界面让用户选；
 * - 自动：「修改后自动上传」默认开启，数据库变化后延迟 3 秒上传（失败静默记录到 lastError）；
 * - 密码密文由 SecretCrypto 用本机 Keystore 加密存储。
 */
object WebDavSync {
    private const val AUTO_UPLOAD_DEBOUNCE_MS = 3000L
    private const val RESTORE_SETTLE_MS = 350L

    private var app: HealthApp? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var autoJob: Job? = null

    /** 恢复数据期间暂停脏标记 / 自动上传，避免刚恢复又被判为「本机有新修改」。 */
    @Volatile
    var suppressTracking: Boolean = false
        private set

    fun init(application: HealthApp) {
        if (app != null) return
        app = application
    }

    private fun store(): SettingsStore? = app?.settingsStore

    private fun repo(): BackupRepository? = app?.let { BackupRepository(it) }

    /** 数据库出现写入（Room 失效通知）：记录本机变更时间，并按开关调度自动上传。 */
    fun onLocalDataChanged() {
        if (suppressTracking) return
        val store = store() ?: return
        scope.launch {
            if (suppressTracking) return@launch
            store.setLastLocalChangeAt(System.currentTimeMillis())
            if (!store.isWebDavAutoUpload()) return@launch
            if (store.getWebDavUrl().isBlank()) return@launch
            autoJob?.cancel()
            autoJob = scope.launch {
                delay(AUTO_UPLOAD_DEBOUNCE_MS)
                if (suppressTracking) return@launch
                runCatching { autoUpload() }.onFailure { e ->
                    store.setWebDavLastError("自动上传失败：${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
    }

    private suspend fun loadConfig(store: SettingsStore): WebDavConfig? {
        val url = store.getWebDavUrl()
        if (url.isBlank()) return null
        val password = SecretCrypto.decrypt(store.getWebDavPasswordCipherOnce()).orEmpty()
        return WebDavConfig(
            baseUrl = url,
            username = store.getWebDavUser(),
            password = password,
            dir = store.getWebDavDir().ifBlank { SettingsStore.DEFAULT_WEBDAV_DIR },
            userAgent = store.getWebDavUa()
        )
    }

    suspend fun storedPassword(store: SettingsStore): String =
        SecretCrypto.decrypt(store.getWebDavPasswordCipherOnce()).orEmpty()

    suspend fun uploadNow(): SyncOutcome = withContext(Dispatchers.IO) { mutex.withLock { uploadLocked() } }

    suspend fun downloadNow(): SyncOutcome = withContext(Dispatchers.IO) { mutex.withLock { downloadLocked() } }

    suspend fun syncNow(): SyncOutcome = withContext(Dispatchers.IO) { mutex.withLock { syncLocked() } }

    private suspend fun syncLocked(): SyncOutcome {
        val s = store() ?: return SyncOutcome.Error("应用未初始化")
        val r = repo() ?: return SyncOutcome.Error("应用未初始化")
        val cfg = loadConfig(s) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        val client = WebDavClient(cfg)
        val meta = try {
            client.metadata()
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            s.setWebDavLastError(msg)
            return SyncOutcome.Error("连接云端失败：$msg")
        }
        val lastSyncAt = s.getWebDavLastSyncAtOnce()
        val lastRemoteSig = s.getWebDavRemoteSig()
        val localDirty = s.getLastLocalChangeAt() > lastSyncAt
        val remoteDirty = meta != null && meta.signature != lastRemoteSig

        if (lastSyncAt == 0L) {
            return when {
                meta == null -> uploadLocked()
                else -> SyncOutcome.Conflict("本机尚未与云端同步过，且云端已有备份。请选择保留哪一边。")
            }
        }
        if (meta == null) {
            // 远端备份被删除：重新上传本机数据
            return uploadLocked()
        }
        return when {
            localDirty && remoteDirty -> SyncOutcome.Conflict("本机和云端都有新变化，请选择保留哪一边。")
            localDirty -> uploadLocked()
            remoteDirty -> downloadLocked()
            else -> SyncOutcome.UpToDate("已是最新，无需同步")
        }
    }

    private suspend fun uploadLocked(): SyncOutcome {
        val s = store() ?: return SyncOutcome.Error("应用未初始化")
        val r = repo() ?: return SyncOutcome.Error("应用未初始化")
        val cfg = loadConfig(s) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        return try {
            val export = r.buildZipBytes()
            val meta = WebDavClient(cfg).upload(export.bytes)
            s.setWebDavLastSync(System.currentTimeMillis(), meta.signature)
            SyncOutcome.Uploaded("已上传到云端：${export.summary}", export.warnings)
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            s.setWebDavLastError(msg)
            SyncOutcome.Error("上传失败：$msg")
        }
    }

    private suspend fun downloadLocked(): SyncOutcome {
        val s = store() ?: return SyncOutcome.Error("应用未初始化")
        val r = repo() ?: return SyncOutcome.Error("应用未初始化")
        val cfg = loadConfig(s) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        val client = WebDavClient(cfg)
        return try {
            val bytes = client.download()
            val meta = runCatching { client.metadata() }.getOrNull()
            suppressTracking = true
            val res = withContext(Dispatchers.IO) { r.importZipBytes(bytes) }
            delay(RESTORE_SETTLE_MS)
            if (!res.ok) {
                suppressTracking = false
                return SyncOutcome.Error("恢复失败：${res.message}")
            }
            s.setWebDavLastSync(
                System.currentTimeMillis(),
                meta?.signature ?: WebDavPaths.signature(null, null, bytes.size.toLong())
            )
            suppressTracking = false
            SyncOutcome.Downloaded("已从云端恢复：${res.message}", res.errors)
        } catch (e: Exception) {
            suppressTracking = false
            val msg = e.message ?: e.javaClass.simpleName
            s.setWebDavLastError(msg)
            SyncOutcome.Error("下载失败：$msg")
        }
    }

    private suspend fun autoUpload() {
        val s = store() ?: return
        val r = repo() ?: return
        if (suppressTracking) return
        val cfg = loadConfig(s) ?: return
        val export = r.buildZipBytes()
        val meta = WebDavClient(cfg).upload(export.bytes)
        s.setWebDavLastSync(System.currentTimeMillis(), meta.signature)
    }
}
