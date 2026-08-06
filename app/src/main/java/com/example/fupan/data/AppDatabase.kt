package com.example.fupan.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 用户数据库 —— 可写，走正常 Migration 通道。
 *
 * 股票代码表刻意不放在这里，而是独立的只读 [StockDatabase]（design D4）：
 * Room 的 createFromAsset 是整库预置语义，一旦与用户表同库，
 * 每次更新代码表都要走 Migration 且必须小心保住用户数据，风险与收益不成比例。
 * 拆库后，代码表升级 = 换一个 asset 文件，用户数据在另一个文件里纹丝不动。
 *
 * exportSchema 保持开启（默认），schema 输出到 app/schemas，
 * 为后续 Migration 留下比对基准。
 *
 * 版本变更记录：
 *   v1 初始
 *   v2 daily_review 表重命名字段（mood/discipline → preplan/review_summary）
 *   v3 daily_review 表**删 preplan 列**（**DESTRUCTIVE**）：
 *      升级路径：v0.3.0 → v0.4.0，daily_review.market_note / review_summary /
 *                tomorrow_plan / image / trade 全部**保留**，preplan 字段**直接 DROP**。
 *                整张表 drop + 以 v3 schema 重建（fallbackToDestructiveMigration），
 *                实际上**没有数据保留**。
 *
 *      用户决策（restructure-daily-review）：放弃复杂的非破坏性 migration。
 *      v0.3.0 的自动备份（spec data-backup）也帮不上：v2 备份的 identityHash
 *      与 v3 不匹配，**v3 拒绝恢复 v2 备份**（IncompatibleBackupException）。
 *      实际升级路径 = 卸载 + 重装 = **数据全丢**。
 *
 *      如要保留 v0.3.0 的日复盘文本，发布 v0.4.0 之前**必须**在 v0.3.0 上加
 *      「导出日复盘」功能（task list 外、本变更外）。
 */
@Database(
    entities = [Trade::class, DailyReview::class, Image::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun tradeDao(): TradeDao
    abstract fun dailyReviewDao(): DailyReviewDao
    abstract fun imageDao(): ImageDao

    companion object {
        const val NAME = "fupan.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                // v0.3.0 → v0.4.0 走 fallback destructive：daily_review 表 drop + 重建。
                // 一切用户数据丢失（preplan 字段、其他字段也是）。
                // 用户接受这个 trade-off（restructure-daily-review proposal）。
                .fallbackToDestructiveMigration()
                .build()
    }
}
