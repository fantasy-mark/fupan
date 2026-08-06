package com.example.fupan.ui.home

import com.example.fupan.data.DailyReview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComputeTomorrowPlanBannerTest {

    private fun review(date: Int, tomorrowPlan: String?) = DailyReview(
        date = date,
        tomorrowPlan = tomorrowPlan,
        createdAt = 0L,
        updatedAt = 0L,
    )

    @Test
    fun `昨天有明日计划`() {
        val today = 20000
        val reviews = listOf(
            review(today - 1, "关注美联储议息结果"),
            review(today - 2, "过期的"),
        )
        assertEquals("关注美联储议息结果", computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `昨天没日复盘`() {
        val today = 20000
        val reviews = listOf(
            review(today - 2, "前天"),
            review(today + 1, "明天还没到"),
        )
        assertNull(computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `昨天有日复盘但明日计划为空字符串`() {
        val today = 20000
        val reviews = listOf(review(today - 1, ""))
        assertNull(computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `昨天有日复盘但明日计划只有空白字符`() {
        val today = 20000
        val reviews = listOf(review(today - 1, "   \n\t  "))
        assertNull(computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `昨天有日复盘但明日计划 null`() {
        val today = 20000
        val reviews = listOf(review(today - 1, null))
        assertNull(computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `空 reviews 列表`() {
        assertNull(computeTomorrowPlanBanner(emptyList(), 20000))
    }

    @Test
    fun `前天的日复盘不算昨天`() {
        // 跨日边界：reviews 里只有 2 天前的记录 → 找不到昨天 → 无 banner
        val today = 20000
        val reviews = listOf(review(today - 2, "前天写的明日计划"))
        assertNull(computeTomorrowPlanBanner(reviews, today))
    }

    @Test
    fun `明日计划带前后空白被 trim`() {
        // String.trim() 只去前后空白不去中间空白
        val today = 20000
        val reviews = listOf(review(today - 1, "  关注盘前  "))
        // 前后 2 空格去掉，无中间内容
        assertEquals("关注盘前", computeTomorrowPlanBanner(reviews, today))
    }
}
