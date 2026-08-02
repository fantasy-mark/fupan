package com.example.fupan.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 日复盘 —— 一天最多一条。
 *
 * 四个内容字段按时间顺序：
 *   1. 预案        —— 盘前对今天的计划
 *   2. 今日感受    —— 盘中/收盘时对大盘的主观感受
 *   3. 复盘总结    —— 当天做对了/做错了/心态/纪律的统一总结
 *   4. 明日计划    —— 收盘后对明天的安排
 *
 * 以 epochDay 作为主键，而不是自增 id + 日期列：
 * 这让「同一天不可能出现两条记录」成为数据库层面的天然约束，
 * 而不是需要靠代码去维护的不变量（spec daily-review）。
 *
 * 仅在当天存在开仓或平仓动作时才会被创建（可能是四个字段全空的空壳），
 * 没有交易的日期不允许存在记录，也不会出现在首页时间轴上。
 */
@Entity(tableName = "daily_review")
data class DailyReview(
    /** epochDay，同时是主键 */
    @PrimaryKey
    @ColumnInfo(name = "date")
    val date: Int,

    /** 预案 —— 盘前计划 */
    @ColumnInfo(name = "preplan")
    val preplan: String? = null,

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
    /** 四个内容字段全空即为空壳，UI 可据此显示占位提示。 */
    val isBlank: Boolean
        get() = preplan.isNullOrBlank() &&
            marketNote.isNullOrBlank() &&
            reviewSummary.isNullOrBlank() &&
            tomorrowPlan.isNullOrBlank()
}
