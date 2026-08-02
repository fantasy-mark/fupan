package com.example.fupan.ui.stock

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.fupan.data.stock.StockInfo

/**
 * 股票检索输入框 + 结果列表（spec stock-lookup）。
 *
 * 这是整个应用对抗「录入摩擦」的第一道防线：让用户敲 3~4 个拼音字母
 * 就能选中股票，而不是背 6 位数字代码。
 */
@Composable
fun StockSearchField(
    query: String,
    results: List<StockInfo>,
    showManualFallback: Boolean,
    onQueryChange: (String) -> Unit,
    onPick: (StockInfo) -> Unit,
    modifier: Modifier = Modifier,
    onManualInput: (() -> Unit)? = null,
) {
    Column(modifier = modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("股票代码 / 名称 / 拼音首字母") },
            placeholder = { Text("如 600519、茅台、gzmt") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "清空")
                    }
                }
            },
        )

        if (results.isNotEmpty()) {
            // 刻意用 Column + forEach 而不是 LazyColumn：
            // 本组件会被嵌进 Modifier.verticalScroll 的表单里，
            // LazyColumn 在这种父容器下会拿到无限高约束并直接崩溃。
            // 结果本来就有 30 条上限（StockRepository.DEFAULT_LIMIT），不需要懒加载。
            Card(modifier = Modifier.padding(top = 8.dp)) {
                Column {
                    results.forEach { stock ->
                        StockRow(stock = stock, onClick = { onPick(stock) })
                        HorizontalDivider()
                    }
                }
            }
        }

        // 新股尚未纳入代码表时的兜底（spec stock-lookup「查不到时的手工兜底」）
        if (showManualFallback && onManualInput != null) {
            Text(
                text = "没找到「$query」？点此手工输入代码与名称",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clickable { onManualInput() },
            )
        }
    }
}

@Composable
private fun StockRow(stock: StockInfo, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stock.code,
            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        )
        Text(
            text = stock.name,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stock.market,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
