package com.example.fupan.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 交易回合 —— 一条记录 = 一次完整的建仓到清仓（design D1）。
 *
 * 三条必须守住的建模约束：
 *  · 没有 status 列。持仓中/已平仓一律由 [closeDate] 是否为 null 推导（design D2），
 *    这样「已平仓却没有平仓日期」在类型层面就不可表示。
 *  · 没有 pnl / pnlPct / holdDays 列。它们是派生值，读取时算（design D3），
 *    避免「改了开仓价忘了重算盈亏」这一整类 bug。
 *  · [fee] 反而必须落库。它的输入（费率）在行外且会随时间调整，
 *    不冻结的话改一次费率会静默改写全部历史盈亏（design D10）。
 *
 * 日期一律存 epochDay（LocalDate.toEpochDay），不用毫秒时间戳：
 * 交易日期是「日期」而非「时刻」，epochDay 天然没有时区与同日不同刻的相等性问题，
 * 且相减即得持有天数（design D12）。
 */
@Entity(
    tableName = "trade",
    indices = [
        Index(value = ["open_date"]),
        Index(value = ["close_date"]),
        Index(value = ["code"]),
    ],
)
data class Trade(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    // ---- 标的 ----
    @ColumnInfo(name = "code")
    val code: String,

    /** 名称快照。刻意冗余存储，使股票改名/退市后历史记录仍可读（spec stock-lookup）。 */
    @ColumnInfo(name = "name")
    val name: String,

    @ColumnInfo(name = "market")
    val market: String? = null,

    // ---- 开仓（必填）----
    @ColumnInfo(name = "open_date")
    val openDate: Int,

    @ColumnInfo(name = "open_price")
    val openPrice: Double,

    @ColumnInfo(name = "quantity")
    val quantity: Int,

    // ---- 平仓（NULL = 持仓中）----
    @ColumnInfo(name = "close_date")
    val closeDate: Int? = null,

    @ColumnInfo(name = "close_price")
    val closePrice: Double? = null,

    // ---- 成本 ----
    @ColumnInfo(name = "fee")
    val fee: Double? = null,

    /** true 表示用户手工填写过手续费，费率变更时不得覆盖（spec trade-statistics）。 */
    @ColumnInfo(name = "fee_manual")
    val feeManual: Boolean = false,

    // ---- 计划 ----
    @ColumnInfo(name = "planned_stop")
    val plannedStop: Double? = null,

    @ColumnInfo(name = "planned_target")
    val plannedTarget: Double? = null,

    // ---- 复盘文字 ----
    @ColumnInfo(name = "open_reason")
    val openReason: String? = null,

    @ColumnInfo(name = "close_reason")
    val closeReason: String? = null,

    @ColumnInfo(name = "did_right")
    val didRight: String? = null,

    @ColumnInfo(name = "did_wrong")
    val didWrong: String? = null,

    /** 自评分 1~5 */
    @ColumnInfo(name = "rating")
    val rating: Int? = null,

    // ---- 元信息 ----
    @ColumnInfo(name = "created_at")
    val createdAt: Long,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
