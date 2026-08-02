package com.example.fupan.domain

import com.example.fupan.data.Trade
import java.time.LocalDate

/**
 * 交易回合的派生值。
 *
 * 这些全部是算出来的，数据库里没有对应的列（design D3）。
 * 冗余存储的经典失败模式是「改了开仓价但忘了重算盈亏」，
 * 派生计算让这一整类 bug 消失。
 *
 * 数量级上，个人交易者一年几百笔，全量读进内存计算是毫秒级；
 * 只有当回合数超过 1 万条时才需要重新评估（design D3）。
 */

/** 持仓中 / 已平仓 —— 唯一判据是 closeDate 是否为 null（design D2）。 */
val Trade.isClosed: Boolean
    get() = closeDate != null

val Trade.isOpen: Boolean
    get() = closeDate == null

/** 开仓成本（不含费用）。 */
val Trade.costBasis: Double
    get() = openPrice * quantity

/**
 * 盈亏金额 = (平仓价 − 开仓价) × 数量 − 手续费。
 * 持仓中返回 null —— 本应用不接行情，浮动盈亏算不出来也不该显示（design D6）。
 */
val Trade.pnl: Double?
    get() {
        val close = closePrice ?: return null
        if (closeDate == null) return null
        return (close - openPrice) * quantity - (fee ?: 0.0)
    }

/** 盈亏百分比（0.082 表示 +8.2%）。分母为开仓成本。 */
val Trade.pnlPct: Double?
    get() {
        val p = pnl ?: return null
        val basis = costBasis
        if (basis == 0.0) return null
        return p / basis
    }

/**
 * 持有天数 = 平仓日 − 开仓日（epochDay 相减）。
 * 当日买卖为 0 天。持仓中的回合返回「至今持有天数」需要当前日期，见 [holdDaysAsOf]。
 */
val Trade.holdDays: Int?
    get() = closeDate?.let { it - openDate }

/** 持仓中回合的「已持有天数」，需要外部传入今天以保持可测试性。 */
fun Trade.holdDaysAsOf(today: Int): Int = (closeDate ?: today) - openDate

/** 盈利 / 亏损 / 平局。盈亏恰好为零单独计为平局，不计入盈利（spec trade-statistics）。 */
enum class TradeOutcome { WIN, LOSS, BREAKEVEN }

val Trade.outcome: TradeOutcome?
    get() = pnl?.let {
        when {
            it > 0 -> TradeOutcome.WIN
            it < 0 -> TradeOutcome.LOSS
            else -> TradeOutcome.BREAKEVEN
        }
    }

// ---------------------------------------------------------------- 日期工具

/** epochDay -> LocalDate */
fun Int.toLocalDate(): LocalDate = LocalDate.ofEpochDay(this.toLong())

/** LocalDate -> epochDay */
fun LocalDate.toEpochDayInt(): Int = this.toEpochDay().toInt()
