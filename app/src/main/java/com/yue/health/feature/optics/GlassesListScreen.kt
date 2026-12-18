package com.yue.health.feature.optics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yue.health.core.design.HealthCard
import com.yue.health.core.design.InkPillButton

/**
 * 眼镜记录页：按当前佩戴优先、配镜日期倒序展示全部眼镜（标题直接为配镜日期），
 * 点击编辑，支持设为当前与删除二次确认（删除当前佩戴后不再有当前佩戴）。
 */
@Composable
fun GlassesListScreen(
    onBack: () -> Unit,
    onAddGlasses: () -> Unit,
    onOpenGlasses: (Long) -> Unit,
    vm: OpticsViewModel = viewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<Glasses?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        OpticsTopBar(
            title = "眼镜记录",
            onBack = onBack
        ) {
            TextButton(onClick = onAddGlasses) {
                Text("＋ 新增", style = MaterialTheme.typography.labelLarge)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.loading && state.glasses.isEmpty()) {
                item {
                    HealthCard {
                        Text("还没有眼镜记录", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "可以新增验光记录后一键带入，也可以直接手动新增一副眼镜。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            items(state.glasses, key = { it.id }) { g ->
                GlassesListCard(
                    glasses = g,
                    onClick = { onOpenGlasses(g.id) },
                    onSetCurrent = { vm.setCurrentGlasses(g.id) },
                    onDelete = { pendingDelete = g }
                )
            }
            item {
                InkPillButton(
                    text = "＋ 新增眼镜",
                    onClick = onAddGlasses,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    val del = pendingDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除眼镜「${del.displayName}」？") },
            text = { Text("删除后无法恢复；如果它是当前佩戴，删除后将不再有当前佩戴眼镜。") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteGlasses(del.id)
                    pendingDelete = null
                }) { Text("删除", color = scheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}
