package com.example.fupan.data.stock

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 预置的 A 股代码表（只读）。
 *
 * 存在的唯一目的是消灭录入摩擦：让用户敲 3~4 个拼音字母就能选中股票，
 * 而不是背 6 位数字代码。这是「手动录入」这条路线能否活下来的关键（design 风险表）。
 *
 * 随 APK 打包、完全离线（spec stock-lookup）。数据由 tools/gen_stocks.py 生成。
 */
@Entity(
    tableName = "stock_info",
    indices = [
        Index(value = ["pinyin_abbr"]),
        Index(value = ["name"]),
    ],
)
data class StockInfo(
    @PrimaryKey
    @ColumnInfo(name = "code")
    val code: String,

    @ColumnInfo(name = "name")
    val name: String,

    /** SH / SZ / BJ */
    @ColumnInfo(name = "market")
    val market: String,

    /** 拼音首字母，如 宁德时代 -> ndsd */
    @ColumnInfo(name = "pinyin_abbr")
    val pinyinAbbr: String,

    /** 全拼，如 宁德时代 -> ningdeshidai */
    @ColumnInfo(name = "pinyin_full")
    val pinyinFull: String,
)
