package com.example.fupan.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeeCalculatorTest {

    private val rates = FeeRates.DEFAULT

    @Test
    fun `买入费用等于佣金加过户费`() {
        // 100 元 * 1000 股 = 100000
        // 佣金 100000 * 0.00025 = 25（高于最低 5）
        // 过户费 100000 * 0.00001 = 1
        val fee = FeeCalculator.buyFee(100_000.0, rates)
        assertEquals(26.0, fee, 1e-9)
    }

    @Test
    fun `卖出费用额外含印花税`() {
        // 佣金 25 + 过户费 1 + 印花税 100000 * 0.0005 = 50
        val fee = FeeCalculator.sellFee(100_000.0, rates)
        assertEquals(76.0, fee, 1e-9)
    }

    @Test
    fun `小额交易触发佣金最低收费`() {
        // 2000 * 0.00025 = 0.5，低于最低 5 元，应取 5
        val fee = FeeCalculator.buyFee(2_000.0, rates)
        assertEquals(5.0 + 0.02, fee, 1e-9)
    }

    @Test
    fun `持仓中只计买入一侧费用`() {
        val open = FeeCalculator.roundTripFee(
            openPrice = 100.0, quantity = 1000, closePrice = null, rates = rates,
        )
        assertEquals(FeeCalculator.buyFee(100_000.0, rates), open, 1e-9)
    }

    @Test
    fun `已平仓计双边费用`() {
        val total = FeeCalculator.roundTripFee(
            openPrice = 100.0, quantity = 1000, closePrice = 110.0, rates = rates,
        )
        val expected = FeeCalculator.buyFee(100_000.0, rates) +
            FeeCalculator.sellFee(110_000.0, rates)
        assertEquals(expected, total, 1e-9)
    }

    @Test
    fun `费率可被用户改写`() {
        val cheap = FeeRates(commissionRate = 0.0001, commissionMin = 1.0)
        val fee = FeeCalculator.buyFee(100_000.0, cheap)
        // 佣金 10 + 过户费 1
        assertEquals(11.0, fee, 1e-9)
        assertTrue(fee < FeeCalculator.buyFee(100_000.0, rates))
    }

    @Test
    fun `金额为零不产生费用`() {
        assertEquals(0.0, FeeCalculator.buyFee(0.0, rates), 1e-9)
        assertEquals(0.0, FeeCalculator.sellFee(0.0, rates), 1e-9)
    }
}
