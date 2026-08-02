package com.example.fupan.ui.trade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.fupan.data.Trade
import com.example.fupan.domain.TradeField
import com.example.fupan.domain.TradeValidator
import com.example.fupan.domain.toEpochDayInt
import com.example.fupan.ui.common.DateField
import com.example.fupan.ui.common.Formatters
import java.time.LocalDate

/**
 * 平仓补录（design D15 两阶段录入的第二阶段）。
 *
 * 只要两个字段。刻意做成对话框而不是跳转到完整编辑页：
 * 卖出当天用户往往只想把价格记下来，让他面对一屏 20 个字段会直接劝退。
 * 复盘文字随时可以回到编辑页补。
 */
@Composable
fun CloseTradeDialog(
    trade: Trade,
    onDismiss: () -> Unit,
    onConfirm: (closeDate: Int, closePrice: Double, closeReason: String?) -> Unit,
) {
    var closeDate by remember { mutableStateOf<Int?>(LocalDate.now().toEpochDayInt()) }
    var closePrice by remember { mutableStateOf("") }
    var closeReason by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf<Map<TradeField, String>>(emptyMap()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("平仓 ${trade.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "开仓 ${Formatters.date(trade.openDate)} " +
                        "@${Formatters.price(trade.openPrice)} " +
                        "× ${trade.quantity}股",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                DateField(
                    label = "平仓日期",
                    epochDay = closeDate,
                    onChange = { closeDate = it },
                    modifier = Modifier.fillMaxWidth(),
                    isError = errors.containsKey(TradeField.CLOSE_DATE),
                    supportingText = errors[TradeField.CLOSE_DATE],
                )
                OutlinedTextField(
                    value = closePrice,
                    onValueChange = { input ->
                        closePrice = input.filter { it.isDigit() || it == '.' }
                    },
                    label = { Text("平仓价") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = errors.containsKey(TradeField.CLOSE_PRICE),
                    supportingText = errors[TradeField.CLOSE_PRICE]?.let { { Text(it) } },
                )
                OutlinedTextField(
                    value = closeReason,
                    onValueChange = { closeReason = it },
                    label = { Text("为什么卖（可选）") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val result = TradeValidator.validate(
                    code = trade.code,
                    name = trade.name,
                    openDate = trade.openDate,
                    openPrice = trade.openPrice,
                    quantity = trade.quantity,
                    closeDate = closeDate,
                    closePrice = closePrice.toDoubleOrNull(),
                )
                if (result.isValid) {
                    onConfirm(closeDate!!, closePrice.toDouble(), closeReason.trim().ifBlank { null })
                } else {
                    errors = result.errors.associate { it.field to it.message }
                }
            }) { Text("确认平仓") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
