package com.example.fupan.data.stock

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 股票代码库 —— 独立于用户数据库的只读预置库（design D4）。
 *
 * 拆库的理由：Room 的 createFromAsset 是整库预置语义。若代码表与用户表同库，
 * 每次想更新代码表都要走 Migration 且必须小心翼翼保住用户数据；
 * 拆开后代码表升级 = 换一个 asset 文件，用户数据在 fupan.db 里纹丝不动。
 *
 * assets/stocks.db 由 tools/gen_stocks.py 生成，该脚本直接读取本类导出的
 * schema JSON 来构造建表语句与 identity hash，因此预置库的 schema
 * 不可能与本类的定义漂移 —— 改了 [StockInfo] 只需重跑脚本。
 */
@Database(
    entities = [StockInfo::class],
    version = 1,
    exportSchema = true,
)
abstract class StockDatabase : RoomDatabase() {

    abstract fun stockDao(): StockDao

    companion object {
        const val NAME = "stocks.db"
        const val ASSET_PATH = "stocks.db"

        fun build(context: Context): StockDatabase =
            Room.databaseBuilder(context, StockDatabase::class.java, NAME)
                .createFromAsset(ASSET_PATH)
                // 只读：任何写入都是 bug，不给它 Migration 通道。
                // 版本升级时整包替换 asset 即可。
                .fallbackToDestructiveMigration()
                .build()
    }
}
