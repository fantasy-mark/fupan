package com.example.fupan.domain

import com.example.fupan.data.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeStatisticsTest {

    /** 造一笔盈亏恰好为 [pnl] 的已平仓交易（数量 100，因此价差 = pnl/100）。 */
    private fun closed(pnl: Double, closeDate: Int = 20010, id: Long = 0): Trade = Trade(
        id = id,
        code = "600519",
        name = "贵州茅台",
        openDate = 20000,
        openPrice = 100.0,
        quantity = 100,
        closeDate = closeDate,
        closePrice = 100.0 + pnl / 100.0,
        fee = 0.0,
        createdAt = 0L,
        updatedAt = 0L,
    )

    private fun open(): Trade = Trade(
        code = "300750",
        name = "宁德时代",
        openDate = 20000,
        openPrice = 100.0,
        quantity = 100,
        createdAt = 0L,
        updatedAt = 0L,
    )

    // ---- 统计范围（spec trade-statistics）----

    @Test
    fun `持仓中的回合不参与任何统计`() {
        val s = TradeStatistics.compute(
            listOf(closed(1000.0), closed(-500.0), open(), open(), open())
        )
        assertEquals(2, s.closedCount)
        assertEquals(500.0, s.totalPnl, 1e-9)
    }

    // ---- 空数据：必须是 null 而不是 0（spec trade-statistics）----

    @Test
    fun `无已平仓交易时胜率为空而非零`() {
        val s = TradeStatistics.compute(listOf(open(), open()))
        assertFalse(s.hasData)
        assertNull(s.winRate)
        assertEquals(Ratio.NotApplicable, s.byAmount.payoffRatio)
        assertNull(s.byAmount.expectancy)
        assertTrue(s.curve.isEmpty())
    }

    @Test
    fun `完全没有交易时不崩溃`() {
        val s = TradeStatistics.compute(emptyList())
        assertEquals(0, s.closedCount)
        assertNull(s.winRate)
    }

    // ---- 总盈亏（spec 场景「计算总盈亏」）----

    @Test
    fun `总盈亏为各笔之和`() {
        val s = TradeStatistics.compute(
            listOf(closed(2340.0), closed(-1120.0), closed(7212.0))
        )
        assertEquals(8432.0, s.totalPnl, 1e-9)
    }

    // ---- 胜率（spec 场景「计算胜率」）----

    @Test
    fun `胜率按笔数计算且平局单列`() {
        // 9 盈 + 10 亏 + 1 平 = 20 笔，胜率 45%
        val trades = buildList {
            repeat(9) { add(closed(100.0, id = it.toLong())) }
            repeat(10) { add(closed(-100.0, id = (100 + it).toLong())) }
            add(closed(0.0, id = 999))
        }
        val s = TradeStatistics.compute(trades)
        assertEquals(20, s.closedCount)
        assertEquals(9, s.winCount)
        assertEquals(10, s.lossCount)
        assertEquals(1, s.breakevenCount)
        assertEquals(0.45, s.winRate!!, 1e-9)
    }

    @Test
    fun `盈亏为零不计入盈利`() {
        val s = TradeStatistics.compute(listOf(closed(0.0)))
        assertEquals(0, s.winCount)
        assertEquals(1, s.breakevenCount)
        assertEquals(0.0, s.winRate!!, 1e-9)
    }

    // ---- 盈亏比（spec 场景「计算平均盈亏比」）----

    @Test
    fun `平均盈亏比等于平均盈利除以平均亏损`() {
        // 平均盈利 3000，平均亏损 1200 -> 2.5
        val s = TradeStatistics.compute(
            listOf(
                closed(3000.0, id = 1), closed(3000.0, id = 2),
                closed(-1200.0, id = 3), closed(-1200.0, id = 4),
            )
        )
        assertEquals(3000.0, s.byAmount.avgWin!!, 1e-9)
        assertEquals(1200.0, s.byAmount.avgLoss!!, 1e-9)
        assertEquals(2.5, (s.byAmount.payoffRatio as Ratio.Value).v, 1e-9)
    }

    // ---- 期望值（spec 场景「计算单笔期望值」）----

    @Test
    fun `单笔期望值由胜率与平均盈亏推导`() {
        // 20 笔：9 盈（各 3000）、11 亏（各 1200），胜率 45%
        // 0.45*3000 - 0.55*1200 = 1350 - 660 = 690
        val trades = buildList {
            repeat(9) { add(closed(3000.0, id = it.toLong())) }
            repeat(11) { add(closed(-1200.0, id = (100 + it).toLong())) }
        }
        val s = TradeStatistics.compute(trades)
        assertEquals(0.45, s.winRate!!, 1e-9)
        assertEquals(690.0, s.byAmount.expectancy!!, 1e-6)
    }

    // ---- 边界：无亏损交易时禁止除零（spec 场景）----

    @Test
    fun `全部盈利时盈亏比为无穷而非崩溃`() {
        val s = TradeStatistics.compute(
            listOf(closed(1000.0, id = 1), closed(2000.0, id = 2))
        )
        assertEquals(Ratio.Infinite, s.byAmount.payoffRatio)
        assertEquals(Ratio.Infinite, s.byAmount.profitFactor)
        assertEquals(1.0, s.winRate!!, 1e-9)
    }

    @Test
    fun `全部亏损时盈亏比为不适用`() {
        val s = TradeStatistics.compute(
            listOf(closed(-1000.0, id = 1), closed(-2000.0, id = 2))
        )
        assertEquals(Ratio.NotApplicable, s.byAmount.payoffRatio)
        assertEquals(Ratio.NotApplicable, s.byAmount.profitFactor)
        assertEquals(0.0, s.winRate!!, 1e-9)
    }

    // ---- 盈亏总额比与平均盈亏比是不同的两个数 ----

    @Test
    fun `盈亏总额比不等于平均盈亏比`() {
        // 1 笔盈 3000，3 笔亏各 500
        // 平均盈亏比 = 3000 / 500 = 6.0
        // 盈亏总额比 = 3000 / 1500 = 2.0
        val s = TradeStatistics.compute(
            listOf(
                closed(3000.0, id = 1),
                closed(-500.0, id = 2), closed(-500.0, id = 3), closed(-500.0, id = 4),
            )
        )
        assertEquals(6.0, (s.byAmount.payoffRatio as Ratio.Value).v, 1e-9)
        assertEquals(2.0, (s.byAmount.profitFactor as Ratio.Value).v, 1e-9)
    }

    // ---- 收益曲线（spec 场景「收益曲线的累加顺序」）----

    @Test
    fun `收益曲线按平仓日期升序逐笔累加`() {
        val s = TradeStatistics.compute(
            listOf(
                closed(500.0, closeDate = 20030, id = 1),
                closed(-200.0, closeDate = 20010, id = 2),
                closed(700.0, closeDate = 20020, id = 3),
            )
        )
        assertEquals(3, s.curve.size)
        assertEquals(listOf(20010, 20020, 20030), s.curve.map { it.date })
        assertEquals(-200.0, s.curve[0].cumulative, 1e-9)
        assertEquals(500.0, s.curve[1].cumulative, 1e-9)
        assertEquals(1000.0, s.curve[2].cumulative, 1e-9)
    }

    @Test
    fun `曲线终点等于总盈亏`() {
        val s = TradeStatistics.compute(
            listOf(closed(2340.0, 20010, 1), closed(-1120.0, 20020, 2), closed(7212.0, 20030, 3))
        )
        assertEquals(s.totalPnl, s.curve.last().cumulative, 1e-9)
    }

    // ---- 双口径（spec「金额与百分比双口径」）----

    @Test
    fun `百分比口径不受仓位大小影响`() {
        // 两笔都赚 10%，但一笔重仓一笔轻仓
        val heavy = Trade(
            id = 1, code = "A", name = "甲", openDate = 20000, openPrice = 100.0,
            quantity = 1000, closeDate = 20010, closePrice = 110.0, fee = 0.0,
            createdAt = 0, updatedAt = 0,
        )
        val light = Trade(
            id = 2, code = "B", name = "乙", openDate = 20000, openPrice = 100.0,
            quantity = 100, closeDate = 20010, closePrice = 110.0, fee = 0.0,
            createdAt = 0, updatedAt = 0,
        )
        val s = TradeStatistics.compute(listOf(heavy, light))
        // 金额口径的平均盈利被重仓拉高
        assertEquals(5500.0, s.byAmount.avgWin!!, 1e-9)
        // 百分比口径两笔一样，都是 10%
        assertEquals(0.10, s.byPercent.avgWin!!, 1e-9)
    }
}
