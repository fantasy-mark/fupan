package com.example.fupan.ui.trade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.fupan.domain.TradeField
import com.example.fupan.ui.common.DateField
import com.example.fupan.ui.image.FullScreenImageViewer
import com.example.fupan.ui.image.ImageSection
import com.example.fupan.ui.stock.StockSearchField

/**
 * 交易回合的录入与编辑。
 *
 * 布局刻意分成两段（design D15 两阶段录入）：
 *   「必填」段只有 4 个字段，30 秒能填完 —— 这是对抗弃坑的核心手段；
 *   「选填」段（平仓 / 计划 / 复盘）全部可以之后再补。
 * 把 20 个字段一次性糊在一屏上是这类应用最常见的死法。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TradeEditScreen(
    vm: TradeEditViewModel,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val s by vm.uiState.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(s.saved) { if (s.saved) onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (s.isNew) "新建交易" else "编辑交易") },
                navigationIcon = { TextButton(onClick = onBack) { Text("取消") } },
                actions = {
                    if (!s.isNew) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    }
                    TextButton(onClick = vm::save) { Text("保存") }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // ---------------- 标的 ----------------
            SectionTitle("标的")
            if (s.hasStock) {
                Card {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(s.code, style = MaterialTheme.typography.titleMedium)
                        Text(s.name, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f))
                        s.market?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                        TextButton(onClick = vm::onClearStock) { Text("更换") }
                    }
                }
            } else if (s.manualStockInput) {
                // 查不到时的兜底：新股尚未纳入代码表（spec stock-lookup）
                OutlinedTextField(
                    value = s.code,
                    onValueChange = vm::onCodeChange,
                    label = { Text("股票代码") },
                    modifier = Modifier.fillMaxWidth(),
                    isError = s.errorFor(TradeField.CODE) != null,
                    supportingText = s.errorFor(TradeField.CODE)?.let { { Text(it) } },
                )
                OutlinedTextField(
                    value = s.name,
                    onValueChange = vm::onNameChange,
                    label = { Text("股票名称") },
                    modifier = Modifier.fillMaxWidth(),
                    isError = s.errorFor(TradeField.NAME) != null,
                    supportingText = s.errorFor(TradeField.NAME)?.let { { Text(it) } },
                )
            } else {
                StockSearchField(
                    query = s.stockQuery,
                    results = s.stockResults,
                    showManualFallback = s.showManualFallback,
                    onQueryChange = vm::onStockQueryChange,
                    onPick = vm::onStockPicked,
                    onManualInput = vm::onEnterManualStockInput,
                )
                s.errorFor(TradeField.CODE)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
            }

            // ---------------- 开仓（必填）----------------
            SectionTitle("开仓")
            DateField(
                label = "开仓日期",
                epochDay = s.openDate,
                onChange = { it?.let(vm::onOpenDateChange) },
                modifier = Modifier.fillMaxWidth(),
                isError = s.errorFor(TradeField.OPEN_DATE) != null,
                supportingText = s.errorFor(TradeField.OPEN_DATE),
            )
            NumberField(
                label = "开仓价",
                value = s.openPrice,
                onChange = vm::onOpenPriceChange,
                error = s.errorFor(TradeField.OPEN_PRICE),
            )
            NumberField(
                label = "数量（股）",
                value = s.quantity,
                onChange = vm::onQuantityChange,
                error = s.errorFor(TradeField.QUANTITY),
                integerOnly = true,
            )

            // ---------------- 平仓（留空 = 持仓中）----------------
            SectionTitle("平仓")
            Text(
                "留空表示仍在持仓中，可日后再补",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DateField(
                label = "平仓日期",
                epochDay = s.closeDate,
                onChange = vm::onCloseDateChange,
                modifier = Modifier.fillMaxWidth(),
                isError = s.errorFor(TradeField.CLOSE_DATE) != null,
                supportingText = s.errorFor(TradeField.CLOSE_DATE),
                clearable = true,
            )
            NumberField(
                label = "平仓价",
                value = s.closePrice,
                onChange = vm::onClosePriceChange,
                error = s.errorFor(TradeField.CLOSE_PRICE),
            )

            // ---------------- 计划 ----------------
            SectionTitle("计划")
            NumberField(label = "计划止损价", value = s.plannedStop, onChange = vm::onPlannedStopChange)
            NumberField(label = "计划目标价", value = s.plannedTarget, onChange = vm::onPlannedTargetChange)

            // ---------------- 复盘 ----------------
            SectionTitle("复盘")
            MultilineField("为什么买", s.openReason, vm::onOpenReasonChange)
            MultilineField("为什么卖", s.closeReason, vm::onCloseReasonChange)
            MultilineField("做对了什么", s.didRight, vm::onDidRightChange)
            MultilineField("做错了什么", s.didWrong, vm::onDidWrongChange)
            RatingRow(rating = s.rating, onChange = vm::onRatingChange)

            // ---------------- 图片 ----------------
            ImageSection(
                images = s.allImages,
                onPick = vm::onPickImages,
                onRemove = vm::onRemoveImage,
                onOpenViewer = { viewerIndex = it },
                label = "截图",
            )
            if (s.isNew && s.pendingUris.isNotEmpty()) {
                Text(
                    "${s.pendingUris.size} 张图片将在保存后写入",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---------------- 手续费 ----------------
            SectionTitle("手续费")
            Text(
                if (s.feeManual) "已手工指定，不再随费率设置变化"
                else "留空则按设置中的费率自动计算",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            NumberField(
                label = "手续费",
                value = s.fee,
                onChange = vm::onFeeChange,
                error = s.errorFor(TradeField.FEE),
            )
            if (s.feeManual) {
                TextButton(onClick = vm::onResetFeeToAuto) { Text("恢复自动计算") }
            }

            Button(
                onClick = vm::save,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
            ) { Text("保存") }
        }
    }

    // 删除必须二次确认（spec trade-record）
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

    viewerIndex?.let { idx ->
        FullScreenImageViewer(
            images = s.allImages,
            initialIndex = idx,
            onDismiss = { viewerIndex = null },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    error: String? = null,
    integerOnly: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            // 只放行数字与小数点，避免用户敲出无法解析的内容
            val filtered = input.filter { it.isDigit() || (!integerOnly && it == '.') }
            onChange(filtered)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (integerOnly) KeyboardType.Number else KeyboardType.Decimal,
        ),
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
    )
}

@Composable
private fun MultilineField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 2,
        maxLines = 6,
    )
}

@Composable
private fun RatingRow(rating: Int?, onChange: (Int?) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("自评分", style = MaterialTheme.typography.bodyMedium)
        (1..5).forEach { i ->
            IconButton(onClick = { onChange(if (rating == i) null else i) }) {
                Icon(
                    imageVector = if (rating != null && i <= rating) {
                        Icons.Default.Star
                    } else {
                        Icons.Default.StarBorder
                    },
                    contentDescription = "$i 分",
                )
            }
        }
        if (rating != null) {
            AssistChip(onClick = { onChange(null) }, label = { Text("清除") })
        }
    }
}
