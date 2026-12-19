package com.yue.health.feature.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.PlainField
import com.yue.health.feature.lock.AppLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/**
 * 数据与同步（v1.10.0，入口在设置页）：
 * 1) 本地备份压缩包（JSON + PDF）导出 / 导入覆盖恢复；
 * 2) Excel 导出 / 模板下载 / 覆盖导入（仅结构化数据 + 体检元数据，不含 PDF）；
 * 3) WebDAV 同步（本机密码 Keystore 加密存储，默认开启「修改后自动上传」）。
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
    var passwordInput by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf(SettingsStore.DEFAULT_WEBDAV_DIR) }
    var passwordSaved by remember { mutableStateOf(false) }

    var pendingZip by remember { mutableStateOf<Uri?>(null) }
    var pendingExcel by remember { mutableStateOf<Uri?>(null) }
    var confirmDownload by remember { mutableStateOf(false) }
    var conflictMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        url = store.getWebDavUrl()
        user = store.getWebDavUser()
        dir = store.getWebDavDir()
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
    val createXlsx = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { showImportResult(repo.exportExcelTo(uri)) } finally { busy = false }
        }
    }
    val createTemplate = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try { showImportResult(repo.exportTemplateTo(uri)) } finally { busy = false }
        }
    }
    val openZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingZip = uri
    }
    val openXlsx = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingExcel = uri
    }

    /** 保存 WebDAV 配置；密码留空表示不修改已有密文。返回 null 成功，否则为错误文案。 */
    suspend fun persistConfig(): String? {
        val trimmedUrl = url.trim().trimEnd('/')
        if (trimmedUrl.isEmpty()) return "请先填写 WebDAV 服务器地址"
        if (!trimmedUrl.startsWith("http://") && !trimmedUrl.startsWith("https://")) {
            return "服务器地址需以 http:// 或 https:// 开头"
        }
        val cipher = if (passwordInput.isNotEmpty()) SecretCrypto.encrypt(passwordInput) else null
        val cleanedDir = dir.trim().trim('/').ifBlank { SettingsStore.DEFAULT_WEBDAV_DIR }
        store.setWebDavConfig(trimmedUrl, user.trim(), cipher, cleanedDir, store.isWebDavAutoUpload())
        url = trimmedUrl
        dir = cleanedDir
        if (cipher != null) {
            passwordSaved = true
            passwordInput = ""
        }
        return null
    }

    suspend fun currentConfig(): WebDavConfig? {
        if (persistConfig() != null) return null
        return WebDavConfig(
            baseUrl = url,
            username = user.trim(),
            password = WebDavSync.storedPassword(store),
            dir = dir
        )
    }

    fun launchOp(block: suspend () -> Unit) {
        if (busy) return
        scope.launch {
            busy = true
            try { block() } finally { busy = false }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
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

            // ---------------- 本地备份与 Excel ----------------
            HealthCard {
                Text("备份与 Excel", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "备份压缩包（.zip）为明文，包含 backup.json（全部结构化数据及体检报告日期/机构/备注等元数据）和 PDF 文件；Excel（.xlsx）不含 PDF 文件，仅含体检报告元数据。",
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
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        createXlsx.launch("HealthNote-数据-${todayStamp()}.xlsx")
                    }, enabled = !busy) { Text("导出 Excel") }
                    TextButton(onClick = {
                        createTemplate.launch("HealthNote-Excel模板.xlsx")
                    }, enabled = !busy) { Text("下载模板") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        openXlsx.launch(
                            arrayOf(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-excel",
                                "*/*"
                            )
                        )
                    }, enabled = !busy) { Text("从 Excel 覆盖导入") }
                }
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
                PlainField(
                    label = "服务器地址（WebDAV 根地址）",
                    value = url,
                    onChange = { url = it },
                    placeholder = "https://nas.example.com/dav/",
                    keyboardType = KeyboardType.Uri,
                    maxLength = 300
                )
                Spacer(Modifier.height(4.dp))
                PlainField(label = "用户名（可留空）", value = user, onChange = { user = it }, maxLength = 100)
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "密码（可留空）",
                    value = passwordInput,
                    onChange = { passwordInput = it },
                    placeholder = if (passwordSaved) "已加密保存，留空保持不变" else "输入 WebDAV 密码",
                    supporting = if (passwordSaved) "已用本机 Keystore 加密保存；输入新密码并保存可替换" else null,
                    keyboardType = KeyboardType.Password,
                    maxLength = 200
                )
                Spacer(Modifier.height(4.dp))
                PlainField(
                    label = "远程目录",
                    value = dir,
                    onChange = { dir = it },
                    placeholder = SettingsStore.DEFAULT_WEBDAV_DIR,
                    supporting = "会保存在 <服务器地址>/<远程目录>/${WebDavPaths.FILE_NAME}",
                    maxLength = 100
                )
                Spacer(Modifier.height(4.dp))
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
                            val err = persistConfig()
                            if (err != null) { showResult(false, err); return@launchOp }
                            val cfg = WebDavConfig(url, user.trim(), WebDavSync.storedPassword(store), dir)
                            try {
                                showResult(true, withContext(Dispatchers.IO) { WebDavClient(cfg).testConnection() })
                            } catch (e: Exception) {
                                showResult(false, "测试连接失败：${e.message ?: e.javaClass.simpleName}")
                            }
                        }
                    }, enabled = !busy) { Text("保存并测试连接") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = {
                        launchOp {
                            val cfg = currentConfig()
                            if (cfg == null) { showResult(false, "请先填写正确的 WebDAV 服务器地址"); return@launchOp }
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
                            if (cfg == null) { showResult(false, "请先填写正确的 WebDAV 服务器地址"); return@launchOp }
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
        pendingExcel?.let { uri ->
            AlertDialog(
                onDismissRequest = { if (!busy) pendingExcel = null },
                title = { Text("从 Excel 覆盖导入") },
                text = {
                    Text("将按 Excel 模板内容覆盖本机各模块数据；体检报告只恢复元数据（PDF 不在 Excel 中）。校验不通过时不会改动任何数据，确定继续？")
                },
                confirmButton = {
                    TextButton(enabled = !busy, onClick = {
                        pendingExcel = null
                        launchOp {
                            showImportResult(repo.importExcelFrom(uri))
                        }
                    }) { Text("覆盖导入") }
                },
                dismissButton = { TextButton(onClick = { pendingExcel = null }) { Text("取消") } }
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
                            if (cfg == null) { showResult(false, "请先填写正确的 WebDAV 服务器地址"); return@launchOp }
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
