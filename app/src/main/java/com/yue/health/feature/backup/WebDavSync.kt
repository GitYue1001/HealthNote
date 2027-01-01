package com.yue.health.feature.backup

import com.yue.health.HealthApp
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.data.WebDavState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

sealed class SyncOutcome {
    data class UpToDate(val message: String) : SyncOutcome()
    data class Uploaded(val message: String, val warnings: List<String> = emptyList()) : SyncOutcome()
    data class Downloaded(val message: String, val warnings: List<String> = emptyList()) : SyncOutcome()
    data class Conflict(val message: String) : SyncOutcome()
    data class Error(val message: String) : SyncOutcome()
}

/** 保存 WebDAV 配置的结果：targetChanged 表示同步位置变了、旧基线已作废。 */
data class SaveConfigResult(val config: WebDavConfig, val targetChanged: Boolean)

/**
 * WebDAV 同步控制器（v1.10.0，v1.17.2 重写同步状态与并发处理）：
 * - 远端只保存一个 `healthnote-backup.zip`（与本地备份压缩包格式一致，明文）；
 * - 同步基线（上次同步时间 + 远端签名）与同步目标（地址 / 目录 / 用户名）绑定，
 *   更换服务器或远程目录即作废旧基线，下次同步必须由用户选择保留哪一边，不会静默覆盖本机；
 * - 手动上传 / 下载 / 立即同步与自动上传共用同一把互斥锁；自动上传前会先查云端是否变化，冲突时跳过不覆盖；
 * - 基线时间取「本次快照开始时刻」，上传期间产生的新改动仍会被下一次自动上传覆盖；
 * - 密码密文由 SecretCrypto 用本机 Keystore 加密存储。
 */
object WebDavSync {
    private const val AUTO_UPLOAD_DEBOUNCE_MS = 3000L
    private const val RESTORE_SETTLE_MS = 350L

    private var app: HealthApp? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var autoDebounceJob: Job? = null

    /** 恢复数据期间的抑制计数（支持嵌套，避免并发读取到中间状态）。 */
    private val suppressCount = AtomicInteger(0)

    /** 恢复成功后的一段静默窗口：Room 失效通知是异步回调的，晚到的回调也不算新的本机改动。 */
    @Volatile
    private var ignoreLocalChangesUntil = 0L

    /** 恢复数据期间暂停脏标记 / 自动上传，避免刚恢复又被判为「本机有新修改」。 */
    val suppressTracking: Boolean
        get() = suppressCount.get() > 0

    private fun isTrackingSuppressed(): Boolean =
        suppressTracking || System.currentTimeMillis() < ignoreLocalChangesUntil

    fun init(application: HealthApp) {
        if (app != null) return
        app = application
    }

    private fun store(): SettingsStore? = app?.settingsStore

    private fun repo(): BackupRepository? = app?.let { BackupRepository(it) }

    private fun targetKeyOf(st: WebDavState): String =
        WebDavSyncPolicy.targetKey(st.url, st.dir, st.user)

    private suspend fun configOf(st: WebDavState): WebDavConfig? {
        if (st.url.isBlank()) return null
        return WebDavConfig(
            baseUrl = st.url,
            username = st.user,
            password = SecretCrypto.decrypt(st.passwordCipher).orEmpty(),
            dir = st.dir.ifBlank { SettingsStore.DEFAULT_WEBDAV_DIR },
            userAgent = st.ua
        )
    }

    /** 数据库出现写入（Room 失效通知）：记录本机变更时间，并按开关调度自动上传。 */
    fun onLocalDataChanged() {
        if (isTrackingSuppressed()) return
        val store = store() ?: return
        scope.launch {
            if (isTrackingSuppressed()) return@launch
            store.setLastLocalChangeAt(System.currentTimeMillis())
            val st = store.getWebDavState()
            if (!st.autoUpload || st.url.isBlank()) return@launch
            scheduleAutoUpload()
        }
    }

    /** 重新开始防抖计时；已在进行的上传不受影响（各次上传在锁内复查状态）。 */
    private fun scheduleAutoUpload() {
        autoDebounceJob?.cancel()
        autoDebounceJob = scope.launch {
            delay(AUTO_UPLOAD_DEBOUNCE_MS)
            if (suppressTracking) return@launch
            // 上传独立于防抖计时器：新改动取消计时器时不会打断正在进行的上传
            scope.launch {
                try {
                    autoUpload()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    store()?.setWebDavLastError("自动上传失败：${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
    }

    private fun cancelPendingAutoUpload() {
        autoDebounceJob?.cancel()
        autoDebounceJob = null
    }

    suspend fun storedPassword(store: SettingsStore): String =
        SecretCrypto.decrypt(store.getWebDavPasswordCipherOnce()).orEmpty()

    /**
     * 保存 WebDAV 设置（设置弹窗「保存并测试连接」唯一入口）：
     * 同步位置（地址 / 目录 / 用户名）变化时作废旧基线；更换服务器主机且密码留空时丢弃旧密码，
     * 避免把旧密码发给新服务器。地址不合法返回 null。
     */
    suspend fun saveConfig(
        rawUrl: String, rawUser: String, passwordInput: String, rawDir: String, rawUa: String
    ): SaveConfigResult? = withContext(Dispatchers.IO) {
        val s = store() ?: return@withContext null
        val url = rawUrl.trim().trimEnd('/')
        if (url.isEmpty()) return@withContext null
        if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext null
        val user = rawUser.trim()
        val dir = rawDir.trim().trim('/').ifBlank { SettingsStore.DEFAULT_WEBDAV_DIR }
        val ua = rawUa.trim()
        cancelPendingAutoUpload()
        mutex.withLock {
            val old = s.getWebDavState()
            val oldKey = if (old.url.isBlank()) "" else targetKeyOf(old)
            val newKey = WebDavSyncPolicy.targetKey(url, dir, user)
            val targetChanged = oldKey.isNotEmpty() && oldKey != newKey
            val hostChanged = old.url.isNotBlank() &&
                WebDavSyncPolicy.normalizeHost(old.url) != WebDavSyncPolicy.normalizeHost(url)
            val cipher = if (passwordInput.isNotEmpty()) SecretCrypto.encrypt(passwordInput) else null
            if (targetChanged) {
                // 保留旧目标标识：下次同步能区分「换过同步位置」与「从未同步过」，冲突弹窗文案更准确
                s.resetWebDavBaseline(keepTarget = old.syncTarget.ifEmpty { oldKey })
            }
            s.setWebDavConfig(url, user, cipher, dir, old.autoUpload, ua)
            if (hostChanged && cipher == null) s.clearWebDavPassword()
            val password = when {
                passwordInput.isNotEmpty() -> passwordInput
                hostChanged -> ""
                else -> SecretCrypto.decrypt(s.getWebDavPasswordCipherOnce()).orEmpty()
            }
            SaveConfigResult(WebDavConfig(url, user, password, dir, ua), targetChanged)
        }
    }

    suspend fun uploadNow(): SyncOutcome = withContext(Dispatchers.IO) {
        cancelPendingAutoUpload()
        mutex.withLock { uploadLocked() }
    }

    suspend fun downloadNow(): SyncOutcome = withContext(Dispatchers.IO) {
        cancelPendingAutoUpload()
        mutex.withLock { downloadLocked() }
    }

    suspend fun syncNow(): SyncOutcome = withContext(Dispatchers.IO) {
        cancelPendingAutoUpload()
        mutex.withLock { syncLocked() }
    }

    /**
     * 本机备份压缩包恢复（覆盖本机全部数据）：与 WebDAV 同步共用互斥锁并抑制自动上传，
     * 成功后作废同步基线——恢复的内容不会在 3 秒后被自动传上云，下次「立即同步」由用户选择保留哪一边。
     */
    suspend fun withLocalRestore(block: suspend () -> BackupResult): BackupResult = withContext(Dispatchers.IO) {
        cancelPendingAutoUpload()
        mutex.withLock {
            suppressCount.incrementAndGet()
            try {
                val res = block()
                if (res.ok) {
                    store()?.resetWebDavBaseline()
                    // 等 Room 失效通知回调跑完，避免恢复期间的写入被记成「新的本机改动」
                    ignoreLocalChangesUntil = System.currentTimeMillis() + RESTORE_SETTLE_MS + 650L
                    delay(RESTORE_SETTLE_MS)
                }
                res
            } finally {
                suppressCount.decrementAndGet()
            }
        }
    }

    private suspend fun syncLocked(): SyncOutcome {
        val s = store() ?: return SyncOutcome.Error("应用未初始化")
        val st = s.getWebDavState()
        val cfg = configOf(st) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        val target = targetKeyOf(st)
        val client = WebDavClient(cfg)
        val meta = try {
            client.metadata()
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            s.setWebDavLastError(msg)
            return SyncOutcome.Error("连接云端失败：$msg")
        }
        val decision = WebDavSyncPolicy.decide(
            lastSyncAt = st.lastSyncAt,
            baselineTarget = st.syncTarget,
            currentTarget = target,
            lastRemoteSig = st.remoteSig,
            remoteExists = meta != null,
            remoteSig = meta?.signature,
            localDirty = st.lastLocalChangeAt > st.lastSyncAt
        )
        return when (decision.action) {
            SyncAction.UPLOAD -> uploadLocked()
            SyncAction.DOWNLOAD -> downloadLocked()
            SyncAction.UP_TO_DATE -> SyncOutcome.UpToDate("已是最新，无需同步")
            SyncAction.CONFLICT -> SyncOutcome.Conflict(WebDavSyncPolicy.conflictMessage(decision.reason))
        }
    }

    private suspend fun uploadLocked(): SyncOutcome {
        val s = store() ?: return SyncOutcome.Error("应用未初始化")
        val r = repo() ?: return SyncOutcome.Error("应用未初始化")
        val st = s.getWebDavState()
        val cfg = configOf(st) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        val target = targetKeyOf(st)
        return try {
            // 基线时间取「快照开始时刻」：此次上传覆盖的本机改动都早于它，之后的改动仍会被视为待同步
            val startedAt = System.currentTimeMillis()
            val export = r.buildZipBytes()
            val meta = WebDavClient(cfg).upload(export.bytes)
            if (WebDavSyncPolicy.shouldRecordBaseline(target, targetKeyOf(s.getWebDavState()))) {
                s.setWebDavLastSync(startedAt, meta.signature, target)
            }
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
        val st = s.getWebDavState()
        val cfg = configOf(st) ?: return SyncOutcome.Error("请先填写并保存 WebDAV 服务器地址")
        val target = targetKeyOf(st)
        val client = WebDavClient(cfg)
        return try {
            val downloaded = client.download()
            val startedAt = System.currentTimeMillis()
            suppressCount.incrementAndGet()
            try {
                val res = r.importZipBytes(downloaded.bytes)
                if (!res.ok) {
                    return SyncOutcome.Error("恢复失败：${res.message}")
                }
                ignoreLocalChangesUntil = System.currentTimeMillis() + RESTORE_SETTLE_MS + 650L
                delay(RESTORE_SETTLE_MS)
                // 基线记「实际导入的那一版」（取自下载响应头），不把下载后云端的新版本误记为已同步
                val sig = downloaded.meta?.signature
                    ?: WebDavPaths.signature(null, null, downloaded.bytes.size.toLong())
                if (WebDavSyncPolicy.shouldRecordBaseline(target, targetKeyOf(s.getWebDavState()))) {
                    s.setWebDavLastSync(startedAt, sig, target)
                }
                SyncOutcome.Downloaded("已从云端恢复：${res.message}", res.errors)
            } finally {
                suppressCount.decrementAndGet()
            }
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            s.setWebDavLastError(msg)
            SyncOutcome.Error("下载失败：$msg")
        }
    }

    /** 自动上传：锁内复查基线 / 脏标记 / 云端是否变化，任何一项不满足都跳过，不覆盖云端。 */
    private suspend fun autoUpload() {
        val s = store() ?: return
        val r = repo() ?: return
        mutex.withLock {
            if (suppressTracking) return@withLock
            val st = s.getWebDavState()
            val cfg = configOf(st) ?: return@withLock
            val target = targetKeyOf(st)
            val client = WebDavClient(cfg)
            // 云端变化检测失败按网络异常抛出，由调用方记录「自动上传失败」
            val meta = client.metadata()
            val action = WebDavSyncPolicy.decideAutoUpload(
                lastSyncAt = st.lastSyncAt,
                baselineTarget = st.syncTarget,
                currentTarget = target,
                localDirty = st.lastLocalChangeAt > st.lastSyncAt,
                remoteExists = meta != null,
                remoteSig = meta?.signature,
                lastRemoteSig = st.remoteSig
            )
            when (action) {
                AutoAction.UPLOAD -> {
                    val startedAt = System.currentTimeMillis()
                    val export = r.buildZipBytes()
                    val uploaded = client.upload(export.bytes)
                    if (WebDavSyncPolicy.shouldRecordBaseline(target, targetKeyOf(s.getWebDavState()))) {
                        s.setWebDavLastSync(startedAt, uploaded.signature, target)
                    }
                }
                AutoAction.SKIP_NOT_DIRTY -> Unit
                AutoAction.SKIP_NO_BASELINE ->
                    s.setWebDavLastError("尚未与当前云端建立同步基线，自动上传已暂停；请点击「立即同步」确认")
                AutoAction.SKIP_REMOTE_CHANGED ->
                    s.setWebDavLastError("云端有新的变化，自动上传已跳过；请点击「立即同步」处理冲突")
            }
        }
    }
}
