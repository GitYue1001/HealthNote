package com.yue.health.feature.cycle

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.ChoiceChip
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.HealthTimePickerDialog
import com.yue.health.core.design.SelectableRow
import com.yue.health.core.design.StepperRow
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 周期与提醒设置（方案 §2.3 / §2.4）：
 * 周期模式（自动 / 手动）、兜底或手动周期长度、经期天数；经期提醒开关（含通知权限）、提前天数、提醒时间。
 * 所有改动即时保存并重排提醒。
 */
@Composable
fun CycleSettingsScreen(
    onBack: () -> Unit,
    vm: CycleViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var showTimePicker by remember { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember { mutableStateOf(ReminderScheduler.hasNotificationPermission(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = ReminderScheduler.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            hasPermission = ReminderScheduler.hasNotificationPermission(context)
            vm.updateSettings { it.copy(reminderEnabled = true) }
        } else {
            permissionDenied = true
        }
    }

    val manualValue = settings.manualCycleLength ?: settings.cycleLength
    val reminderPlan = remember(state.records, state.settings, state.firedFor) {
        ReminderTimeResolver.resolve(
            records = state.records,
            settings = state.settings,
            now = LocalDateTime.now(),
            zone = ZoneId.systemDefault(),
            firedFor = state.firedFor
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(text = "周期与提醒", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // ---- 周期设置 ----
            HealthCard {
                Text(text = "周期设置", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "周期模式",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(
                        label = "自动（按历史平均）",
                        selected = settings.cycleMode == CycleMode.AUTO,
                        onClick = { vm.updateSettings { it.copy(cycleMode = CycleMode.AUTO) } }
                    )
                    ChoiceChip(
                        label = "手动",
                        selected = settings.cycleMode == CycleMode.MANUAL,
                        onClick = {
                            vm.updateSettings {
                                it.copy(
                                    cycleMode = CycleMode.MANUAL,
                                    manualCycleLength = it.manualCycleLength ?: it.cycleLength
                                )
                            }
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (settings.cycleMode == CycleMode.AUTO) {
                    StepperRow(
                        label = "兜底周期长度",
                        valueText = "${settings.cycleLength} 天",
                        supporting = "历史有效周期不足 2 个时使用",
                        canMinus = settings.cycleLength > 21,
                        canPlus = settings.cycleLength < 45,
                        onMinus = {
                            vm.updateSettings { it.copy(cycleLength = (it.cycleLength - 1).coerceAtLeast(21)) }
                        },
                        onPlus = {
                            vm.updateSettings { it.copy(cycleLength = (it.cycleLength + 1).coerceAtMost(45)) }
                        }
                    )
                } else {
                    StepperRow(
                        label = "手动周期长度",
                        valueText = "$manualValue 天",
                        supporting = "21–45 天",
                        canMinus = manualValue > 21,
                        canPlus = manualValue < 45,
                        onMinus = {
                            vm.updateSettings {
                                it.copy(
                                    manualCycleLength = ((it.manualCycleLength ?: it.cycleLength) - 1).coerceAtLeast(21)
                                )
                            }
                        },
                        onPlus = {
                            vm.updateSettings {
                                it.copy(
                                    manualCycleLength = ((it.manualCycleLength ?: it.cycleLength) + 1).coerceAtMost(45)
                                )
                            }
                        }
                    )
                }

                HorizontalDivider(color = scheme.outlineVariant)

                StepperRow(
                    label = "经期天数",
                    valueText = "${settings.periodLength} 天",
                    supporting = "用于预测经期天数，2–10 天",
                    canMinus = settings.periodLength > 2,
                    canPlus = settings.periodLength < 10,
                    onMinus = {
                        vm.updateSettings { it.copy(periodLength = (it.periodLength - 1).coerceAtLeast(2)) }
                    },
                    onPlus = {
                        vm.updateSettings { it.copy(periodLength = (it.periodLength + 1).coerceAtMost(10)) }
                    }
                )

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "自动模式取最近 6 个有效周期（21–35 天）的平均值并四舍五入；15–20 天或超过 35 天的周期不参与均值。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---- 经期提醒 ----
            HealthCard {
                Text(text = "经期提醒", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "开启经期提醒", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "预计经期开始前发送本地通知，只在本机提醒",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.reminderEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (ReminderScheduler.needsRuntimePermission(context)) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    permissionDenied = false
                                    vm.updateSettings { it.copy(reminderEnabled = true) }
                                }
                            } else {
                                permissionDenied = false
                                vm.updateSettings { it.copy(reminderEnabled = false) }
                            }
                        }
                    )
                }
                if (!hasPermission) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "通知权限未开启，点此去系统设置开启",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { openNotificationSettings(context) }
                            .padding(vertical = 4.dp)
                    )
                }
                if (permissionDenied) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "未获得通知权限，无法开启提醒；可到系统设置中允许通知后再开启。",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "提前天数",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "当天", 1 to "1 天", 2 to "2 天", 3 to "3 天").forEach { (days, label) ->
                        ChoiceChip(
                            label = label,
                            selected = settings.reminderDaysBefore == days,
                            onClick = { vm.updateSettings { it.copy(reminderDaysBefore = days) } }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = scheme.outlineVariant)
                SelectableRow(
                    label = "提醒时间",
                    value = settings.reminderTime,
                    onClick = { showTimePicker = true }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "对下一次预测经期首日提前 N 天在设定时间提醒；同一预测日期只提醒一次，时间已过不补发，推迟期间不提醒。",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (settings.reminderEnabled) {
                    Spacer(Modifier.height(8.dp))
                    val preview = when {
                        state.records.isEmpty() -> "还没有经期记录，暂不预约提醒"
                        reminderPlan != null ->
                            "下次提醒：${reminderPlan.remindDate.fmtMd()} ${settings.reminderTime}（预测经期 ${reminderPlan.nextPeriodStart.fmtMd()}）"
                        else -> "当前无需预约（提醒时间已过或预测经期已过）"
                    }
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showTimePicker) {
        HealthTimePickerDialog(
            initial = settings.reminderLocalTime(),
            onDismiss = { showTimePicker = false },
            onConfirm = { time ->
                showTimePicker = false
                val text = "%02d:%02d".format(time.hour, time.minute)
                vm.updateSettings { it.copy(reminderTime = text) }
            }
        )
    }
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
