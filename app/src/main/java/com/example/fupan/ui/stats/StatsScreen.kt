package com.example.fupan.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.fupan.domain.Ratio
import com.example.fupan.domain.RatioMetrics
import com.example.fupan.domain.TradeStats
import com.example.fupan.ui.common.Formatters
import com.example.fupan.ui.theme.FlatGrey
import com.example.fupan.ui.theme.pnlColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(vm: StatsViewModel, onBack: () -> Unit) {
    val s by vm.stats.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("统计") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        },
    ) { padding ->
        if (!s.hasData) {
            EmptyStats(Modifier.fillMaxSize().padding(padding))
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TotalPnlCard(s)
            CurveCard(s)
            WinRateCard(s)
            RatioCard("金额口径", s.byAmount, isPercent = false)
            RatioCard("百分比口径", s.byPercent, isPercent = true)
        }
    }
}

@Composable
private fun TotalPnlCard(s: TradeStats) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            // 「已实现」三个字不能省：曲线不含持仓中的浮盈，
            // 不标注会被误读成账户净值曲线（design 风险表）
            Text("累计已实现盈亏", style = MaterialTheme.typography.labelLarge)
            Text(
                Formatters.signedMoney(s.totalPnl),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = pnlColor(s.totalPnl),
            )
            Text(
                "基于 ${s.closedCount} 笔已平仓交易 · 持仓中的浮动盈亏不计入",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CurveCard(s: TradeStats) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("已实现收益曲线", style = MaterialTheme.typography.labelLarge)
            Text(
                "横轴为平仓日期",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            PnlCurve(
                values = s.curve.map { it.cumulative },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    Formatters.date(s.curve.first().date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    Formatters.date(s.curve.last().date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * 手绘折线（design D11）。
 *
 * 本期只有这一张图且形态固定，为它引入一个图表库不划算。
 * 若图表种类增长到 3 种以上，再评估。
 */
@Composable
private fun PnlCurve(values: List<Double>, modifier: Modifier = Modifier) {
    val lineColor = pnlColor(values.lastOrNull() ?: 0.0)
    val zeroColor = FlatGrey

    Canvas(modifier = modifier) {
        if (values.isEmpty()) return@Canvas

        val minV = minOf(values.min(), 0.0)
        val maxV = maxOf(values.max(), 0.0)
        val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0

        fun yOf(v: Double) = (size.height * (1 - (v - minV) / span)).toFloat()
        fun xOf(i: Int) =
            if (values.size == 1) size.width / 2f
            else size.width * i / (values.size - 1)

        // 零轴 —— 盈亏分界线，比任何刻度都重要
        val zeroY = yOf(0.0)
        drawLine(
            color = zeroColor,
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 1f,
        )

        if (values.size == 1) {
            drawCircle(color = lineColor, radius = 5f, center = Offset(xOf(0), yOf(values[0])))
            return@Canvas
        }

        val path = Path().apply {
            moveTo(xOf(0), yOf(values[0]))
            values.forEachIndexed { i, v -> if (i > 0) lineTo(xOf(i), yOf(v)) }
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 4f))
        drawCircle(
            color = lineColor,
            radius = 6f,
            center = Offset(xOf(values.lastIndex), yOf(values.last())),
        )
    }
}

@Composable
private fun WinRateCard(s: TradeStats) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("胜率", style = MaterialTheme.typography.labelLarge)
            Text(
                s.winRate?.let { Formatters.percent(it) } ?: "—",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
            )
            Text(
                "盈利 ${s.winCount} · 亏损 ${s.lossCount} · 平局 ${s.breakevenCount}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RatioCard(title: String, m: RatioMetrics, isPercent: Boolean) {
    fun fmt(v: Double?) = when {
        v == null -> "—"
        isPercent -> Formatters.percent(v, decimals = 2)
        else -> Formatters.money(v)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            MetricRow("平均盈利", fmt(m.avgWin))
            MetricRow("平均亏损", fmt(m.avgLoss))
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            MetricRow("平均盈亏比", m.payoffRatio.display())
            MetricRow("盈亏总额比", m.profitFactor.display())
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            MetricRow(
                label = "单笔期望值",
                value = m.expectancy?.let {
                    if (isPercent) Formatters.signedPercent(it) else Formatters.signedMoney(it)
                } ?: "—",
                emphasize = true,
                valueColor = m.expectancy?.let { pnlColor(it) },
            )
            Text(
                "期望值为正说明这套打法长期能赚钱",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 无穷与不适用必须显示成不同的东西（spec trade-statistics）。 */
private fun Ratio.display(): String = when (this) {
    is Ratio.Value -> Formatters.ratio(v)
    Ratio.Infinite -> "∞（无亏损交易）"
    Ratio.NotApplicable -> "—（数据不足）"
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    emphasize: Boolean = false,
    valueColor: androidx.compose.ui.graphics.Color? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = if (emphasize) {
                MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
            },
            color = valueColor ?: MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 空状态必须是引导，不能显示总盈亏 0 / 胜率 0%（spec trade-statistics）。 */
@Composable
private fun EmptyStats(modifier: Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("还没有已平仓的交易", style = MaterialTheme.typography.titleMedium)
        Text(
            "统计只基于已平仓的回合。给持仓中的交易补上平仓价，这里就会出现总盈亏、胜率和盈亏比。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
