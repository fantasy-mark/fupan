package com.example.fupan.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onBack: () -> Unit) {
    val s by vm.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("手续费费率", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary)
            Text(
                "新费率只影响此后新建或重新保存的交易，不会回溯改写历史交易已记录的手续费。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            RateField("佣金费率", s.commissionPerTenThousand, "万分之", vm::onCommissionChange)
            RateField("佣金最低收费", s.commissionMin, "元", vm::onCommissionMinChange)
            RateField("印花税率（仅卖出）", s.stampDutyPerThousand, "千分之", vm::onStampDutyChange)
            RateField("过户费率", s.transferPerTenThousand, "万分之", vm::onTransferChange)

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = vm::save, modifier = Modifier.weight(1f)) { Text("保存") }
                OutlinedButton(onClick = vm::resetToDefault, modifier = Modifier.weight(1f)) {
                    Text("恢复默认")
                }
            }
            if (s.savedHint) {
                Text("已保存", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }

            // 无账号无云同步的代价必须让用户知道，而不是等换手机时才发现（design 风险表）
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("关于数据", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "所有数据仅存储在本机，没有账号也不会上传云端。" +
                            "卸载应用或更换设备将导致数据丢失，且无法找回。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            // 任务 6.1：自动备份说明（spec data-backup「数据保留说明」）
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("自动备份", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "每次退到后台时，app 会把当前的全部数据自动备份到本机的应用专属存储：" +
                            "Android/data/com.example.fupan/files/backup/。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        "卸载时该目录**可能**被系统清除；若是，下次冷启动时 app 会提示你恢复。" +
                            "在 v0.2.x 系列内版本升级可恢复；schema 发生破坏性变更时旧备份不可恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RateField(
    label: String,
    value: String,
    unit: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onChange(input.filter { it.isDigit() || it == '.' }) },
        label = { Text(label) },
        prefix = { Text(unit) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
