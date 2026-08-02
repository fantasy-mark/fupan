package com.example.fupan.ui.trade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.fupan.data.Trade
import com.example.fupan.domain.costBasis
import com.example.fupan.domain.holdDaysAsOf
import com.example.fupan.domain.isClosed
import com.example.fupan.domain.pnl
import com.example.fupan.domain.pnlPct
import com.example.fupan.domain.toEpochDayInt
import com.example.fupan.ui.common.Formatters
import com.example.fupan.ui.image.FullScreenImageViewer
import com.example.fupan.ui.image.ImageSection
import com.example.fupan.ui.theme.pnlColor
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeDetailScreen(
    vm: TradeDetailViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
) {
    val trade by vm.trade.collectAsStateWithLifecycle()
    val images by vm.images.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCloseDialog by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val today = LocalDate.now().toEpochDayInt()

    val t = trade
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t?.name ?: "交易详情") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
                actions = {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "编辑")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "删除")
                    }
                },
            )
        },
    ) { padding ->
        if (t == null) return@Scaffold

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeaderCard(t, today, onClose = { showCloseDialog = true })
            PositionCard(t)
            if (t.plannedStop != null || t.plannedTarget != null) PlanCard(t)
            ReviewCard(t)

            if (images.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        ImageSection(
                            images = images,
                            onPick = {},          // 详情页只读，添加走编辑页
                            onRemove = {},
                            onOpenViewer = { viewerIndex = it },
                            label = "截图",
                            readOnly = true,
                        )
                    }
                }
            }
        }
    }

    viewerIndex?.let { idx ->
        FullScreenImageViewer(
            images = images,
            initialIndex = idx,
            onDismiss = { viewerIndex = null },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这条交易？") },
            text = { Text("该回合的复盘文字与图片会一并删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    vm.delete(onDeleted)
                }) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }

    if (showCloseDialog && t != null) {
        CloseTradeDialog(
            trade = t,
            onDismiss = { showCloseDialog = false },
            onConfirm = { date, price, reason ->
                vm.close(date, price, reason)
                showCloseDialog = false
            },
        )
    }
}

/** 盈亏是详情页的头条信息；持仓中则明确说明为什么没有盈亏（design D6）。 */
@Composable
private fun HeaderCard(t: Trade, today: Int, onClose: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t.code,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                )
                t.market?.let {
                    Text(
                        "  $it",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (t.isClosed) {
                val p = t.pnl ?: 0.0
                Text(
                    Formatters.signedMoney(p),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = pnlColor(p),
                )
                t.pnlPct?.let {
                    Text(
                        Formatters.signedPercent(it),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = pnlColor(p),
                    )
                }
                Text(
                    "持有 ${t.holdDaysAsOf(today)} 天",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "持仓中 · 已持有 ${t.holdDaysAsOf(today)} 天",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    // 不接行情就诚实说明，而不是显示一个占位符或 0
                    "本应用不接行情，浮动盈亏请查看券商 App",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onClose, modifier = Modifier.padding(top = 8.dp)) {
                    Text("补录平仓")
                }
            }
        }
    }
}

@Composable
private fun PositionCard(t: Trade) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel("开仓")
            InfoRow("日期", Formatters.date(t.openDate))
            InfoRow("价格", Formatters.price(t.openPrice))
            InfoRow("数量", "${t.quantity} 股")
            InfoRow("成本", Formatters.money(t.costBasis))

            if (t.isClosed) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                SectionLabel("平仓")
                InfoRow("日期", Formatters.date(t.closeDate!!))
                InfoRow("价格", Formatters.price(t.closePrice!!))
                InfoRow("金额", Formatters.money(t.closePrice * t.quantity))
            }

            t.fee?.let {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                InfoRow(
                    label = if (t.feeManual) "手续费（手工）" else "手续费（自动）",
                    value = Formatters.money(it),
                )
            }
        }
    }
}

@Composable
private fun PlanCard(t: Trade) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel("计划")
            t.plannedStop?.let { InfoRow("计划止损", Formatters.price(it)) }
            t.plannedTarget?.let { InfoRow("计划目标", Formatters.price(it)) }
        }
    }
}

/** 复盘文字是这个 app 存在的理由；没填的字段弱化但不隐藏，提醒用户可以补。 */
@Composable
private fun ReviewCard(t: Trade) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            SectionLabel("复盘")
            TextBlock("为什么买", t.openReason)
            TextBlock("为什么卖", t.closeReason)
            TextBlock("做对了什么", t.didRight)
            TextBlock("做错了什么", t.didWrong)

            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("自评分", style = MaterialTheme.typography.bodyMedium)
                if (t.rating == null) {
                    AssistChip(onClick = {}, label = { Text("未评分") },
                        modifier = Modifier.padding(start = 8.dp))
                } else {
                    (1..5).forEach { i ->
                        Icon(
                            imageVector = if (i <= t.rating) Icons.Default.Star
                            else Icons.Default.StarBorder,
                            contentDescription = null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        )
    }
}

@Composable
private fun TextBlock(label: String, value: String?) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value ?: "未填写",
            style = MaterialTheme.typography.bodyLarge,
            color = if (value == null) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}
