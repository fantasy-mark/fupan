package com.example.fupan.ui.home

import com.example.fupan.data.DailyReview
import com.example.fupan.data.Trade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineBuilderTest {

    private fun trade(
        id: Long,
        openDate: Int,
        closeDate: Int? = null,
        name: String = "贵州茅台",
    ) = Trade(
        id = id,
        code = "600519",
        name = name,
        openDate = openDate,
        openPrice = 100.0,
        quantity = 100,
        closeDate = closeDate,
        closePrice = closeDate?.let { 110.0 },
        createdAt = 0L,
        updatedAt = 0L,
    )

    private fun review(date: Int, note: String? = null) = DailyReview(
        date = date,
        marketNote = note,
        createdAt = 0L,
        updatedAt = 0L,
    )

    private fun build(trades: List<Trade>, reviews: List<DailyReview> = emptyList()) =
        HomeViewModel.buildTimeline(trades, reviews.associateBy { it.date })

    // ---- 跨日回合出现两次（spec daily-review）----

    @Test
    fun `跨日回合在开仓日与平仓日各出现一次`() {
        val days = build(listOf(trade(1, openDate = 20000, closeDate = 20009)))

        assertEquals(listOf(20009, 20000), days.map { it.date })
        assertEquals(TradeRole.CLOSE, days[0].entries.single().role)
        assertEquals(TradeRole.OPEN, days[1].entries.single().role)
    }

    @Test
    fun `当日买卖在同一节点下出现两条`() {
        val days = build(listOf(trade(1, openDate = 20000, closeDate = 20000)))

        assertEquals(1, days.size)
        assertEquals(2, days[0].entries.size)
        assertEquals(
            setOf(TradeRole.OPEN, TradeRole.CLOSE),
            days[0].entries.map { it.role }.toSet(),
        )
    }

    @Test
    fun `持仓中的回合只在开仓日出现`() {
        val days = build(listOf(trade(1, openDate = 20000)))

        assertEquals(1, days.size)
        assertEquals(TradeRole.OPEN, days[0].entries.single().role)
    }

    // ---- 无交易的日期不出现 ----

    @Test
    fun `没有交易也没有内容的日期不产生节点`() {
        val days = build(
            trades = listOf(trade(1, openDate = 20000)),
            reviews = listOf(review(20000), review(20005)),   // 20005 是空壳
        )

        assertEquals(listOf(20000), days.map { it.date })
    }

    @Test
    fun `完全没有数据时时间轴为空`() {
        assertTrue(build(emptyList()).isEmpty())
    }

    // ---- design D12b：有内容但已无交易的日期仍要显示 ----

    @Test
    fun `有文字但无交易的日期仍出现在时间轴`() {
        val days = build(
            trades = emptyList(),
            reviews = listOf(review(20000, "今天空仓，题材退潮")),
        )

        assertEquals(1, days.size)
        assertEquals(20000, days[0].date)
        assertTrue("该节点不应挂任何交易", days[0].entries.isEmpty())
        assertEquals("今天空仓，题材退潮", days[0].review?.marketNote)
    }

    @Test
    fun `有内容的日期与有交易的日期混排且按日期倒序`() {
        val days = build(
            trades = listOf(trade(1, openDate = 20001)),
            reviews = listOf(review(20003, "空仓观望"), review(20001)),
        )

        assertEquals(listOf(20003, 20001), days.map { it.date })
        assertTrue(days[0].entries.isEmpty())
        assertEquals(1, days[1].entries.size)
    }

    // ---- 节点上挂着的日复盘 ----

    @Test
    fun `节点携带当日的日复盘`() {
        val days = build(
            trades = listOf(trade(1, openDate = 20000)),
            reviews = listOf(review(20000, "缩量")),
        )

        assertEquals("缩量", days.single().review?.marketNote)
    }

    @Test
    fun `没有日复盘记录的日期节点 review 为空`() {
        val days = build(listOf(trade(1, openDate = 20000)))

        assertEquals(null, days.single().review)
    }
}
