package com.yue.health.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.yue.health.HealthTab
import com.yue.health.core.data.NavBarConfig
import com.yue.health.core.data.SettingsStore
import com.yue.health.core.design.HealthCard
import com.yue.health.feature.lock.AppLock
import com.yue.health.feature.lock.SetPinDialog
import com.yue.health.feature.lock.VerifyPinDialog
import com.yue.health.feature.lock.canUseBiometric
import com.yue.health.feature.med.MedReminderScheduler
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenCycleSettings: () -> Unit,
    onOpenDataSync: () -> Unit,
    onOpenNavBar: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0.0"
    }
    val scheme = MaterialTheme.colorScheme
    val store = remember { SettingsStore(context) }
    var medReminderEnabled by remember { mutableStateOf(true) }
    var medDays by remember { mutableIntStateOf(SettingsStore.DEFAULT_MED_REMIND_DAYS) }
    val scope = rememberCoroutineScope()
    val lockEnabled by AppLock.enabled.collectAsStateWithLifecycle()
    val navConfig by store.navBarConfig.collectAsStateWithLifecycle(initialValue = NavBarConfig.DEFAULT)
    val navSummary = remember(navConfig) {
        val labels = HealthTab.entries.associate { it.route to it.label }
        val shown = navConfig.visible.mapNotNull { labels[it] }.joinToString("、")
        val hidden = navConfig.order.filter { it in navConfig.hidden }.mapNotNull { labels[it] }
        if (hidden.isEmpty()) shown else "$shown · 已隐藏：${hidden.joinToString("、")}"
    }
    val biometricOn by AppLock.biometricEnabled.collectAsStateWithLifecycle()
    val biometricAvailable = remember { canUseBiometric(context) }
    var showSetFirstPin by remember { mutableStateOf(false) }
    var showVerifyToDisable by remember { mutableStateOf(false) }
    var showVerifyToChange by remember { mutableStateOf(false) }
    var showSetNewPin by remember { mutableStateOf(false) }

    // 初始读取药品提醒设置；变更即落库并重排 WorkManager 任务
    LaunchedEffect(Unit) {
        store.medReminderEnabled.collect { medReminderEnabled = it }
    }
    LaunchedEffect(Unit) {
        store.medDefaultRemindDays.collect { medDays = it }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(text = "设置", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HealthCard {
                Text(text = "提醒与数据源", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                ActionRow(label = "经期提醒", enabled = true, onClick = onOpenCycleSettings)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("药品有效期提醒", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "每天上午 9 点前后本地检查临期 / 过期批次",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = medReminderEnabled,
                        onCheckedChange = { enabled ->
                            medReminderEnabled = enabled
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                store.setMedReminderEnabled(enabled)
                                MedReminderScheduler.schedule(context)
                            }
                        }
                    )
                }
                if (medReminderEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "默认提前天数",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val next = (medDays - 5).coerceAtLeast(1)
                                medDays = next
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                    store.setMedDefaultRemindDays(next)
                                }
                            }
                        ) { Text("−5") }
                        Text(text = "$medDays 天", style = MaterialTheme.typography.bodyLarge)
                        TextButton(
                            onClick = {
                                val next = (medDays + 5).coerceAtMost(365)
                                medDays = next
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                    store.setMedDefaultRemindDays(next)
                                }
                            }
                        ) { Text("+5") }
                    }
                }
            }

            HealthCard {
                Text(text = "导航栏", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                ActionRow(label = "底栏标签与顺序", enabled = true, onClick = onOpenNavBar)
                Text(
                    text = navSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            HealthCard {
                Text(text = "安全", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("应用锁", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (lockEnabled) "已开启：打开应用或从后台返回时需验证 4 位 PIN 码"
                            else "已关闭：开启后进入应用需输入 4 位 PIN 码",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lockEnabled,
                        onCheckedChange = { wantOn ->
                            if (wantOn) showSetFirstPin = true else showVerifyToDisable = true
                        }
                    )
                }
                if (lockEnabled) {
                    ActionRow(label = "修改 PIN 码", enabled = true, onClick = { showVerifyToChange = true })
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "生物识别解锁",
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (biometricAvailable) scheme.onSurface else scheme.onSurface.copy(alpha = 0.55f)
                            )
                            Text(
                                text = if (biometricAvailable) "进入应用时优先弹指纹 / 面容，失败可回退 PIN 码"
                                else "设备未录入指纹 / 人脸，暂时不可用",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = biometricOn && biometricAvailable,
                            enabled = biometricAvailable,
                            onCheckedChange = { on ->
                                scope.launch { AppLock.setBiometricEnabled(on) }
                            }
                        )
                    }
                    Text(
                        text = "PIN 码无法找回：忘记后只能清除应用数据重新开始，数据将无法恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                } else {
                    Text(
                        text = "默认关闭，是否开启由你决定；开启后 PIN 码只保存在本机加密存储中。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }

            HealthCard {
                Text(text = "数据与同步", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                ActionRow(label = "备份与 WebDAV 同步", enabled = true, onClick = onOpenDataSync)
                Text(
                    text = "导出 / 导入备份压缩包与 WebDAV 同步（修改后默认自动上传）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            HealthCard {
                Text(text = "关于与隐私", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                InfoRow(label = "应用名称", value = "健康手记")
                InfoRow(label = "版本", value = versionName)
                InfoRow(label = "包名", value = context.packageName)
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "所有记录默认仅保存在本机，不登录、无自有后端；仅当你主动使用 WebDAV 同步或导出功能时才会联网 / 写出文件，备份内容为明文。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "通知与健康数据权限可随时在系统设置中撤销。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }

            HealthCard {
                Text(text = "免责声明", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "经期预测基于历史记录，仅供参考，不能作为避孕或医疗依据。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }

    // 首次开启应用锁：设置 4 位 PIN 码
    if (showSetFirstPin) {
        SetPinDialog(
            title = "设置应用锁 PIN",
            onDismiss = { showSetFirstPin = false },
            onDone = { pin ->
                showSetFirstPin = false
                scope.launch {
                    AppLock.setPin(pin)
                    AppLock.enable()
                }
            }
        )
    }

    // 关闭应用锁：先验证当前 PIN 码
    if (showVerifyToDisable) {
        VerifyPinDialog(
            title = "关闭应用锁",
            subtitle = "请先验证当前 4 位 PIN 码",
            onDismiss = { showVerifyToDisable = false },
            onVerified = {
                showVerifyToDisable = false
                scope.launch { AppLock.disable() }
            }
        )
    }

    // 修改 PIN 码：先验证旧 PIN，再设置新 PIN
    if (showVerifyToChange) {
        VerifyPinDialog(
            title = "修改 PIN 码",
            subtitle = "请先验证当前 4 位 PIN 码",
            onDismiss = { showVerifyToChange = false },
            onVerified = {
                showVerifyToChange = false
                showSetNewPin = true
            }
        )
    }
    if (showSetNewPin) {
        SetPinDialog(
            title = "设置新 PIN 码",
            onDismiss = { showSetNewPin = false },
            onDone = { pin ->
                showSetNewPin = false
                scope.launch { AppLock.setPin(pin) }
            }
        )
    }
}

@Composable
private fun ActionRow(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f)
        )
        if (tag != null) {
            Surface(shape = CircleShape, color = scheme.surfaceVariant) {
                Text(
                    text = tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        if (enabled) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}
