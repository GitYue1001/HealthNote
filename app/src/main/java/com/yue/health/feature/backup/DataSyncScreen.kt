package com.yue.health.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.PlainField
import com.yue.health.core.design.bindField
import com.yue.health.core.design.rememberFormFocus
import com.yue.health.feature.lock.AppLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * 数据与同步（v1.10.0 起，入口在设置页）：
 * 1) 本地备份压缩包（JSON + PDF）导出 / 导入覆盖恢复；
 * 2) WebDAV 同步（本机密码 Keystore 加密存储，默认开启「修改后自动上传」）。
 * v1.16.0：服务器设置（含自定义 UA）收进「WebDAV 设置」弹窗，卡片只留入口与同步操作。
 */
@Composable
fun DataSyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val repo = remember { BackupRepository(context) }
    val store = remember { SettingsStore(context) }
    val locked by AppLock.locked.collectAsStateWithLifecycle()
    val lastSyncAt by store.webDavLastSyncAt.collectAsStateWithLifecycle(initialValue = 0L)
    val lastError by store.webDavLastError.collectAsStateWithLifecycle(initialValue = "")
    val autoUpload by store.webDavAutoUpload.collectAsStateWithLifecycle(initialValue = true)

    var busy by remember { mutableStateOf(false) }
    var statusOk by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusDetails by remember { mutableStateOf<List<String>>(emptyList()) }

    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf(SettingsStore.DEFAULT_WEBDAV_DIR) }
    var ua by remember { mutableStateOf("") }
    var passwordSaved by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    var pendingZip by remember { mutableStateOf<Uri?>(null) }
    var confirmDownload by remember { mutableStateOf(false) }
    var conflictMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        url = store.getWebDavUrl()
        user = store.getWebDavUser()
        dir = store.getWebDavDir()
        ua = store.getWebDavUa()
        passwordSaved = store.getWebDavPasswordCipherOnce().isNotBlank()
    }

    fun showResult(ok: Boolean, message: String, details: List<String> = emptyList()) {
        statusOk = ok
        status = message
        statusDetails = details.take(12)
    }

    fun showImportResult(r: BackupResult) {
        showResult(r.ok, r.message, r.errors)
    }

    fun todayStamp(): String = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))

    val createZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { showImportResult(repo.exportZipTo(uri)) } finally { busy = false }
        }
    }
    val openZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingZip = uri
    }

    /** 保存 WebDAV 设置弹窗的输入；密码留空表示不修改已有密文。地址非法返回 null。 */
    suspend fun saveConfig(
        rawUrl: String, rawUser: String, passwordInput: String, rawDir: String, rawUa: String
    ): WebDavConfig? {
        val trimmedUrl = rawUrl.trim().trimEnd('/')
        if (trimmedUrl.isEmpty()) return null
        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) return null
        val cipher = if (passwordInput.isNotEmpty()) SecretCrypto.encrypt(passwordInput) else null
        val cleanedUser = rawUser.trim()
        val cleanedDir = rawDir.trim().trim('/').ifBlank { SettingsStore.DEFAULT_WEBDAV_DIR }
        val cleanedUa = rawUa.trim()
        store.setWebDavConfig(trimmedUrl, cleanedUser, cipher, cleanedDir, store.isWebDavAutoUpload(), cleanedUa)
        url = trimmedUrl
        user = cleanedUser
        dir = cleanedDir
        ua = cleanedUa
        if (cipher != null) passwordSaved = true
        return WebDavConfig(trimmedUrl, cleanedUser, WebDavSync.storedPassword(store), cleanedDir, cleanedUa)
    }

    suspend fun currentConfig(): WebDavConfig? {
        val trimmedUrl = url.trim().trimEnd('/')
        if (trimmedUrl.isEmpty()) return null
        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) return null
        return WebDavConfig(trimmedUrl, user.trim(), WebDavSync.storedPassword(store), dir, ua)
    }

    fun launchOp(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try { block() } finally { busy = false }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(text = "数据与同步", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) {
                Text(
                    text = "正在处理，请稍候…",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            status?.let { msg ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (statusOk) scheme.surfaceVariant.copy(alpha = 0.55f) else scheme.error.copy(alpha = 0.12f)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (statusOk) scheme.onSurface else scheme.error
                        )
                        statusDetails.forEach { line ->
                            Text(
                                text = "· $line",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (statusOk) scheme.onSurfaceVariant else scheme.error,
                                modifier = Modifier.padding(top = 3.dp)
                            )
                        }
                    }
                }
            }

            // ---------------- 本地备份 ----------------
            HealthCard {
                Text("备份", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "备份压缩包（.zip）为明文，包含 backup.json（全部结构化数据及体检报告日期/机构/备注等元数据）和 PDF 文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        createZip.launch("HealthNote-备份-${todayStamp()}.zip")
                    }, enabled = !busy) { Text("导出备份压缩包") }
                    TextButton(onClick = {
                        openZip.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                    }, enabled = !busy) { Text("从备份导入") }
                }
                Text(
                    text = "从备份导入会覆盖本机现有数据（覆盖前已导出的备份仍可再次导回）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            // ---------------- WebDAV 同步 ----------------
            HealthCard {
                Text("WebDAV 同步", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "远端保存单个 healthnote-backup.zip（明文，与本地备份格式相同）；密码用本机 Keystore 加密保存。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                // 服务器设置入口：点击弹出「WebDAV 设置」弹窗
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showSettings = true }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("WebDAV 设置", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = url.ifBlank { "未配置服务器" },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("修改后自动上传", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "默认开启：本机数据变化后约 3 秒自动上传覆盖云端；冲突时不会自动覆盖",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoUpload,
                        onCheckedChange = { on ->
                            scope.launch { store.setWebDavAutoUpload(on) }
                        }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        launchOp {
                            val cfg = currentConfig()
                            if (cfg == null) { showResult(false, "请先在 WebDAV 设置中填写正确的服务器地址"); return@launchOp }
                            when (val o = WebDavSync.uploadNow()) {
                                is SyncOutcome.Uploaded -> showResult(true, o.message, o.warnings)
                                is SyncOutcome.Error -> showResult(false, o.message)
                                else -> Unit
                            }
                        }
                    }, enabled = !busy) { Text("上传到云端") }
                    TextButton(onClick = { confirmDownload = true }, enabled = !busy) { Text("从云端恢复") }
                    TextButton(onClick = {
                        launchOp {
                            val cfg = currentConfig()
                            if (cfg == null) { showResult(false, "请先在 WebDAV 设置中填写正确的服务器地址"); return@launchOp }
                            when (val o = WebDavSync.syncNow()) {
                                is SyncOutcome.UpToDate -> showResult(true, o.message)
                                is SyncOutcome.Uploaded -> showResult(true, o.message, o.warnings)
                                is SyncOutcome.Downloaded -> showResult(true, o.message, o.warnings)
                                is SyncOutcome.Conflict -> conflictMessage = o.message
                                is SyncOutcome.Error -> showResult(false, o.message)
                            }
                        }
                    }, enabled = !busy) { Text("立即同步") }
                }
                if (lastSyncAt > 0L) {
                    Text(
                        text = "上次同步：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(lastSyncAt))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                if (lastError.isNotBlank()) {
                    Text(
                        text = "最近同步错误：$lastError",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "安全提示：备份压缩包与 WebDAV 上的文件均为明文；http:// 地址会明文传输数据，建议使用 https://。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }

    // ---------------- WebDAV 设置弹窗 ----------------
    if (showSettings) {
        WebDavSettingsDialog(
            initialUrl = url,
            initialUser = user,
            initialDir = dir,
            initialUa = ua,
            passwordSaved = passwordSaved,
            busy = busy,
            onDismiss = { if (!busy) showSettings = false },
            onSaveAndTest = { rawUrl, rawUser, password, rawDir, rawUa ->
                showSettings = false
                launchOp {
                    val cfg = saveConfig(rawUrl, rawUser, password, rawDir, rawUa)
                    if (cfg == null) {
                        showResult(false, "请填写以 http:// 或 https:// 开头的 WebDAV 服务器地址")
                    } else {
                        try {
                            showResult(true, withContext(Dispatchers.IO) { WebDavClient(cfg).testConnection() })
                        } catch (e: Exception) {
                            showResult(false, "测试连接失败：${e.message ?: e.javaClass.simpleName}")
                        }
                    }
                }
            }
        )
    }

    // ---------------- 确认弹窗（锁定时不渲染，解锁后自动继续） ----------------
    if (!locked) {
        pendingZip?.let { uri ->
            AlertDialog(
                onDismissRequest = { if (!busy) pendingZip = null },
                title = { Text("从备份恢复") },
                text = {
                    Text("将用所选备份压缩包覆盖本机全部数据，并恢复其中的 PDF 文件。当前未导出的数据会被替换，确定继续？")
                },
                confirmButton = {
                    TextButton(enabled = !busy, onClick = {
                        pendingZip = null
                        launchOp {
                            showImportResult(repo.importZipFrom(uri))
                        }
                    }) { Text("覆盖恢复") }
                },
                dismissButton = { TextButton(onClick = { pendingZip = null }) { Text("取消") } }
            )
        }
        if (confirmDownload) {
            AlertDialog(
                onDismissRequest = { confirmDownload = false },
                title = { Text("从云端恢复") },
                text = { Text("将下载远端备份并覆盖本机全部数据（含 PDF）。确定继续？") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDownload = false
                        launchOp {
                            val cfg = currentConfig()
                            if (cfg == null) { showResult(false, "请先在 WebDAV 设置中填写正确的服务器地址"); return@launchOp }
                            when (val o = WebDavSync.downloadNow()) {
                                is SyncOutcome.Downloaded -> showResult(true, o.message, o.warnings)
                                is SyncOutcome.Error -> showResult(false, o.message)
                                else -> Unit
                            }
                        }
                    }) { Text("覆盖恢复") }
                },
                dismissButton = { TextButton(onClick = { confirmDownload = false }) { Text("取消") } }
            )
        }
        conflictMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = { conflictMessage = null },
                title = { Text("同步冲突") },
                text = { Text(msg) },
                confirmButton = {
                    Row {
                        TextButton(onClick = {
                            conflictMessage = null
                            launchOp {
                                when (val o = WebDavSync.uploadNow()) {
                                    is SyncOutcome.Uploaded -> showResult(true, o.message, o.warnings)
                                    is SyncOutcome.Error -> showResult(false, o.message)
                                    else -> Unit
                                }
                            }
                        }) { Text("用本机覆盖云端") }
                        TextButton(onClick = {
                            conflictMessage = null
                            launchOp {
                                when (val o = WebDavSync.downloadNow()) {
                                    is SyncOutcome.Downloaded -> showResult(true, o.message, o.warnings)
                                    is SyncOutcome.Error -> showResult(false, o.message)
                                    else -> Unit
                                }
                            }
                        }) { Text("用云端覆盖本机") }
                    }
                },
                dismissButton = { TextButton(onClick = { conflictMessage = null }) { Text("取消") } }
            )
        }
    }
}

/** 「WebDAV 设置」弹窗：服务器地址 / 用户名 / 密码 / 远程目录 / User-Agent（可留空或一键填 Zotero 8）。 */
@Composable
private fun WebDavSettingsDialog(
    initialUrl: String,
    initialUser: String,
    initialDir: String,
    initialUa: String,
    passwordSaved: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSaveAndTest: (url: String, user: String, password: String, dir: String, ua: String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var url by remember { mutableStateOf(initialUrl) }
    var user by remember { mutableStateOf(initialUser) }
    var password by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf(initialDir) }
    var ua by remember { mutableStateOf(initialUa) }
    var urlError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WebDAV 设置") },
        text = {
            // 回车顺序：服务器地址 → 用户名 → 密码 → 远程目录 → User-Agent（控制器在窗口内容内创建）
            val form = rememberFormFocus()
            val urlForm = form.bindField(0)
            val userForm = form.bindField(1)
            val passwordForm = form.bindField(2)
            val dirForm = form.bindField(3)
            val uaForm = form.bindField(4)
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState())
            ) {
                PlainField(
                    label = "服务器地址（WebDAV 根地址）",
                    value = url,
                    onChange = { url = it; urlError = null },
                    placeholder = "https://nas.example.com/dav/",
                    error = urlError,
                    keyboardType = KeyboardType.Uri,
                    maxLength = 300,
                    formField = urlForm
                )
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "用户名（可留空）",
                    value = user,
                    onChange = { user = it },
                    maxLength = 100,
                    formField = userForm
                )
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "密码（可留空）",
                    value = password,
                    onChange = { password = it },
                    placeholder = if (passwordSaved) "已加密保存，留空保持不变" else "输入 WebDAV 密码",
                    supporting = if (passwordSaved) "已用本机 Keystore 加密保存；输入新密码并保存可替换" else null,
                    keyboardType = KeyboardType.Password,
                    maxLength = 200,
                    formField = passwordForm
                )
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "远程目录",
                    value = dir,
                    onChange = { dir = it },
                    placeholder = SettingsStore.DEFAULT_WEBDAV_DIR,
                    supporting = "会保存在 <服务器地址>/<远程目录>/${WebDavPaths.FILE_NAME}",
                    maxLength = 100,
                    formField = dirForm
                )
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "User-Agent（UA，可留空）",
                    value = ua,
                    onChange = { ua = it },
                    placeholder = "留空使用默认 ${WebDavUserAgents.DEFAULT}",
                    maxLength = 300,
                    formField = uaForm
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "部分网盘会校验客户端类型",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { ua = WebDavUserAgents.ZOTERO_8 }) { Text("Zotero 8") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val trimmedUrl = url.trim().trimEnd('/')
                urlError = when {
                    trimmedUrl.isEmpty() -> "请先填写 WebDAV 服务器地址"
                    !trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://") ->
                        "服务器地址需以 http:// 或 https:// 开头"
                    else -> null
                }
                if (urlError == null) {
                    onSaveAndTest(trimmedUrl, user.trim(), password, dir, ua)
                }
            }) { Text("保存并测试连接") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("取消") }
        }
    )
}
