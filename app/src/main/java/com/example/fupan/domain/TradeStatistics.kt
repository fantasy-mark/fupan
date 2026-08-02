package com.example.fupan.domain

import com.example.fupan.data.Trade
import kotlin.math.abs

/**
 * 比率的三种状态。
 *
 * 做成 sealed 而不是 Double? 是刻意的：盈亏比在「有盈利但一笔没亏过」时
 * 数学上是无穷大，而在「压根没有已平仓交易」时是不适用。
 * 这两种情况在 UI 上必须显示不同的东西，用 null 表示会把它们混成一个
 * （spec trade-statistics「无亏损交易时的盈亏比」）。
 */
sealed interface Ratio {
    data class Value(val v: Double) : Ratio

    /** 有盈利、无亏损 —— 分母为零 */
    data object Infinite : Ratio

    /** 数据不足，无法计算 */
    data object NotApplicable : Ratio
}

/** 一组比率指标，按金额口径或百分比口径各算一份。 */
data class RatioMetrics(
    /** 平均盈利（正数） */
    val avgWin: Double?,
    /** 平均亏损（正数，已取绝对值） */
    val avgLoss: Double?,
    /** 平均盈亏比 = 平均盈利 ÷ 平均亏损 */
    val payoffRatio: Ratio,
    /** 盈亏总额比 = 盈利总额 ÷ 亏损总额绝对值 */
    val profitFactor: Ratio,
    /** 单笔期望值 = 胜率 × 平均盈利 − (1 − 胜率) × 平均亏损 */
    val expectancy: Double?,
)

/** 收益曲线上的一个点：截至该平仓日的累计已实现盈亏。 */
data class CurvePoint(val date: Int, val cumulative: Double)

data class TradeStats(
    val closedCount: Int,
    val winCount: Int,
    val lossCount: Int,
    val breakevenCount: Int,

    /** 总盈亏（金额）。注意是**已实现**，持仓中的浮盈不在内（design D6）。 */
    val totalPnl: Double,

    /** 胜率。无已平仓交易时为 null，UI 必须显示空状态而非 0%（spec trade-statistics）。 */
    val winRate: Double?,

    val byAmount: RatioMetrics,
    val byPercent: RatioMetrics,

    val curve: List<CurvePoint>,
) {
    val hasData: Boolean get() = closedCount > 0
}

object TradeStatistics {

    /**
     * 计算全部统计指标。
     *
     * 只吃已平仓交易 —— 持仓中的回合禁止参与任何指标
     * （spec trade-statistics「统计范围限定于已平仓交易」）。
     */
    fun compute(trades: List<Trade>): TradeStats {
        val closed = trades.filter { it.isClosed && it.pnl != null }

        if (closed.isEmpty()) {
            return TradeStats(
                closedCount = 0,
                winCount = 0, lossCount = 0, breakevenCount = 0,
                totalPnl = 0.0,
                winRate = null,
                byAmount = emptyMetrics(),
                byPercent = emptyMetrics(),
                curve = emptyList(),
            )
        }

        val amounts = closed.mapNotNull { it.pnl }
        val percents = closed.mapNotNull { it.pnlPct }

        val wins = amounts.filter { it > 0 }
        val losses = amounts.filter { it < 0 }
        val breakevens = amounts.filter { it == 0.0 }

        // 胜率按笔数算，平局单独计，不进分子（spec trade-statistics）
        val winRate = wins.size.toDouble() / closed.size

        return TradeStats(
            closedCount = closed.size,
            winCount = wins.size,
            lossCount = losses.size,
            breakevenCount = breakevens.size,
            totalPnl = amounts.sum(),
            winRate = winRate,
            byAmount = metricsOf(amounts, winRate),
            byPercent = metricsOf(percents, winRate),
            curve = buildCurve(closed),
        )
    }

    /**
     * 收益曲线：按平仓日期升序逐笔累加
     * （spec trade-statistics「收益曲线的累加顺序」）。
     */
    private fun buildCurve(closed: List<Trade>): List<CurvePoint> {
        var cumulative = 0.0
        return closed
            .sortedWith(compareBy({ it.closeDate }, { it.id }))
            .map { t ->
                cumulative += t.pnl ?: 0.0
                CurvePoint(date = t.closeDate!!, cumulative = cumulative)
            }
    }

    private fun metricsOf(values: List<Double>, winRate: Double): RatioMetrics {
        val wins = values.filter { it > 0 }
        val losses = values.filter { it < 0 }

        val avgWin = wins.takeIf { it.isNotEmpty() }?.average()
        val avgLoss = losses.takeIf { it.isNotEmpty() }?.let { abs(it.average()) }

        val payoff = when {
            avgWin == null -> Ratio.NotApplicable
            avgLoss == null -> Ratio.Infinite          // 有盈利、无亏损
            avgLoss == 0.0 -> Ratio.Infinite
            else -> Ratio.Value(avgWin / avgLoss)
        }

        val sumWin = wins.sum()
        val sumLoss = abs(losses.sum())
        val factor = when {
            wins.isEmpty() -> Ratio.NotApplicable
            sumLoss == 0.0 -> Ratio.Infinite
            else -> Ratio.Value(sumWin / sumLoss)
        }

        // 期望值需要平均盈利与平均亏损都存在才有意义；
        // 缺一边时用 0 代入，语义上等价于「那一侧没有发生过」
        val expectancy = if (avgWin == null && avgLoss == null) {
            null
        } else {
            winRate * (avgWin ?: 0.0) - (1 - winRate) * (avgLoss ?: 0.0)
        }

        return RatioMetrics(
            avgWin = avgWin,
            avgLoss = avgLoss,
            payoffRatio = payoff,
            profitFactor = factor,
            expectancy = expectancy,
        )
    }

    private fun emptyMetrics() = RatioMetrics(
        avgWin = null,
        avgLoss = null,
        payoffRatio = Ratio.NotApplicable,
        profitFactor = Ratio.NotApplicable,
        expectancy = null,
    )
}
