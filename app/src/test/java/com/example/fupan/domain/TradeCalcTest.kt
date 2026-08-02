package com.example.fupan.domain

import com.example.fupan.data.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeCalcTest {

    private fun trade(
        openDate: Int = 20000,
        openPrice: Double = 100.0,
        quantity: Int = 100,
        closeDate: Int? = null,
        closePrice: Double? = null,
        fee: Double? = null,
    ) = Trade(
        code = "600519",
        name = "贵州茅台",
        openDate = openDate,
        openPrice = openPrice,
        quantity = quantity,
        closeDate = closeDate,
        closePrice = closePrice,
        fee = fee,
        createdAt = 0L,
        updatedAt = 0L,
    )

    // ---- design D2：状态只能由 closeDate 推导 ----

    @Test
    fun `平仓日期为空即为持仓中`() {
        val t = trade()
        assertTrue(t.isOpen)
        assertFalse(t.isClosed)
    }

    @Test
    fun `补齐平仓日期后转为已平仓`() {
        val t = trade(closeDate = 20010, closePrice = 110.0)
        assertTrue(t.isClosed)
        assertFalse(t.isOpen)
    }

    // ---- 盈亏计算口径（spec trade-record）----

    @Test
    fun `盈亏金额扣除手续费`() {
        // (110 - 100) * 100 - 30 = 970
        val t = trade(closeDate = 20010, closePrice = 110.0, fee = 30.0)
        assertEquals(970.0, t.pnl!!, 1e-9)
    }

    @Test
    fun `盈亏百分比以开仓成本为分母`() {
        // 970 / (100 * 100) = 0.097
        val t = trade(closeDate = 20010, closePrice = 110.0, fee = 30.0)
        assertEquals(0.097, t.pnlPct!!, 1e-9)
    }

    @Test
    fun `手续费为空时按零计`() {
        val t = trade(closeDate = 20010, closePrice = 110.0, fee = null)
        assertEquals(1000.0, t.pnl!!, 1e-9)
    }

    @Test
    fun `亏损为负值`() {
        val t = trade(closeDate = 20010, closePrice = 90.0, fee = 20.0)
        assertEquals(-1020.0, t.pnl!!, 1e-9)
        assertEquals(TradeOutcome.LOSS, t.outcome)
    }

    // ---- design D6：持仓中算不出浮动盈亏 ----

    @Test
    fun `持仓中的盈亏为空而非零`() {
        val t = trade()
        assertNull(t.pnl)
        assertNull(t.pnlPct)
        assertNull(t.holdDays)
        assertNull(t.outcome)
    }

    // ---- 边界：盈亏恰好为零单独计为平局（spec trade-statistics）----

    @Test
    fun `盈亏为零计为平局而非盈利`() {
        val t = trade(closeDate = 20010, closePrice = 100.0, fee = 0.0)
        assertEquals(0.0, t.pnl!!, 1e-9)
        assertEquals(TradeOutcome.BREAKEVEN, t.outcome)
    }

    // ---- 持有天数 ----

    @Test
    fun `持有天数为日期相减`() {
        val t = trade(openDate = 20000, closeDate = 20014, closePrice = 110.0)
        assertEquals(14, t.holdDays)
    }

    @Test
    fun `当日买卖持有天数为零`() {
        val t = trade(openDate = 20000, closeDate = 20000, closePrice = 101.0)
        assertEquals(0, t.holdDays)
    }

    @Test
    fun `持仓中的已持有天数按传入的今天计算`() {
        val t = trade(openDate = 20000)
        assertEquals(9, t.holdDaysAsOf(20009))
    }

    // ---- design D3：改了开仓价，盈亏立即变化，不存在需要重算的中间态 ----

    @Test
    fun `修改开仓价后盈亏自动更新`() {
        val before = trade(openPrice = 100.0, closeDate = 20010, closePrice = 110.0, fee = 0.0)
        assertEquals(1000.0, before.pnl!!, 1e-9)

        val after = before.copy(openPrice = 105.0)
        assertEquals(500.0, after.pnl!!, 1e-9)
    }
}
