package com.example.fupan.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 日复盘 —— 一天最多一条。
 *
 * 三个内容字段按时间顺序：
 *   1. 今日感受    —— 盘中/收盘时对大盘的主观感受
 *   2. 复盘总结    —— 当天做对了/做错了/心态/纪律的统一总结
 *   3. 明日计划    —— 收盘后对明天的安排（**唯一有跨日价值**——
 *                    昨天写的"明日计划"会在今天首页 banner 展示）
 *
 * 以 epochDay 作为主键，而不是自增 id + 日期列：
 * 这让「同一天不可能出现两条记录」成为数据库层面的天然约束，
 * 而不是需要靠代码去维护的不变量（spec daily-review）。
 *
 * 创建条件：当天有交易时**自动**创建空壳；用户也可以**主动**为任意日期
 * （含无交易 / 未来日期）创建日复盘（spec daily-review「无交易时主动创建」）。
 */
@Entity(tableName = "daily_review")
data class DailyReview(
    /** epochDay，同时是主键 */
    @PrimaryKey
    @ColumnInfo(name = "date")
    val date: Int,

    /** 今日大盘感受 */
    @ColumnInfo(name = "market_note")
    val marketNote: String? = null,

    /** 复盘总结 —— 做对/做错/心态/纪律 */
    @ColumnInfo(name = "review_summary")
    val reviewSummary: String? = null,

    /** 明日计划 */
    @ColumnInfo(name = "tomorrow_plan")
    val tomorrowPlan: String? = null,

    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
) {
    /** 三个内容字段全空即为空壳，UI 可据此显示占位提示。 */
    val isBlank: Boolean
        get() = marketNote.isNullOrBlank() &&
            reviewSummary.isNullOrBlank() &&
            tomorrowPlan.isNullOrBlank()
}
