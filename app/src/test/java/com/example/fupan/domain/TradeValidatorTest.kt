package com.example.fupan.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeValidatorTest {

    private fun validate(
        code: String = "600519",
        name: String = "贵州茅台",
        openDate: Int? = 20000,
        openPrice: Double? = 100.0,
        quantity: Int? = 100,
        closeDate: Int? = null,
        closePrice: Double? = null,
        rating: Int? = null,
        fee: Double? = null,
    ) = TradeValidator.validate(
        code, name, openDate, openPrice, quantity, closeDate, closePrice, rating, fee,
    )

    // ---- 两阶段录入：只填开仓信息必须能过（spec trade-record）----

    @Test
    fun `仅填开仓信息即通过校验`() {
        assertTrue(validate().isValid)
    }

    @Test
    fun `缺少开仓价被拦下并定位到该字段`() {
        val r = validate(openPrice = null)
        assertFalse(r.isValid)
        assertNotNull(r.errorFor(TradeField.OPEN_PRICE))
    }

    // ---- 数值校验（spec trade-record）----

    @Test
    fun `价格为负被拒绝`() {
        val r = validate(openPrice = -10.0)
        assertEquals("价格必须为正数", r.errorFor(TradeField.OPEN_PRICE))
    }

    @Test
    fun `价格为零被拒绝`() {
        assertFalse(validate(openPrice = 0.0).isValid)
    }

    @Test
    fun `数量为零或负被拒绝`() {
        assertEquals("数量必须为正整数", validate(quantity = 0).errorFor(TradeField.QUANTITY))
        assertEquals("数量必须为正整数", validate(quantity = -100).errorFor(TradeField.QUANTITY))
    }

    // ---- 日期校验 ----

    @Test
    fun `平仓日期早于开仓日期被拒绝`() {
        val r = validate(openDate = 20002, closeDate = 20000, closePrice = 110.0)
        assertEquals("平仓日期不得早于开仓日期", r.errorFor(TradeField.CLOSE_DATE))
    }

    @Test
    fun `平仓日期等于开仓日期是合法的当日买卖`() {
        val r = validate(openDate = 20000, closeDate = 20000, closePrice = 110.0)
        assertTrue(r.isValid)
    }

    // ---- design D2：不允许出现「半个平仓」这种自相矛盾的输入 ----

    @Test
    fun `只填平仓日期不填平仓价被拒绝`() {
        val r = validate(closeDate = 20010, closePrice = null)
        assertNotNull(r.errorFor(TradeField.CLOSE_PRICE))
    }

    @Test
    fun `只填平仓价不填平仓日期被拒绝`() {
        val r = validate(closeDate = null, closePrice = 110.0)
        assertNotNull(r.errorFor(TradeField.CLOSE_DATE))
    }

    // ---- 其余字段 ----

    @Test
    fun `评分超出范围被拒绝`() {
        assertNotNull(validate(rating = 0).errorFor(TradeField.RATING))
        assertNotNull(validate(rating = 6).errorFor(TradeField.RATING))
        assertNull(validate(rating = 3).errorFor(TradeField.RATING))
    }

    @Test
    fun `手续费为负被拒绝`() {
        assertNotNull(validate(fee = -1.0).errorFor(TradeField.FEE))
    }

    @Test
    fun `股票代码为空被拒绝`() {
        assertNotNull(validate(code = "  ").errorFor(TradeField.CODE))
    }

    @Test
    fun `多个错误同时返回`() {
        val r = validate(code = "", openPrice = -1.0, quantity = 0)
        assertEquals(3, r.errors.size)
    }
}
