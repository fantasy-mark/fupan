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
 *   v2 daily_review 表重命名字段（mood/discipline → preplan/review_summary），
 *      预发布阶段，采用 destructive migration（fallbackToDestructiveMigration）。
 *      一旦发布，再补正式的 Migration 对象。
 */
@Database(
    entities = [Trade::class, DailyReview::class, Image::class],
    version = 2,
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
                // v1→v2 临时手段，预发布（versionCode=1）期间无用户数据可丢
                // TODO: 正式发布前移除，写成 Migration(1, 2) 对象保留 v1 数据
                .fallbackToDestructiveMigration()
                .build()
    }
}
