package com.example.fupan.di

import android.content.Context
import com.example.fupan.data.AppDatabase
import com.example.fupan.data.BackupManager
import com.example.fupan.data.BackupMonitor
import com.example.fupan.data.BackupPaths
import com.example.fupan.data.DailyReviewRepository
import com.example.fupan.data.ImageFileStore
import com.example.fupan.data.ImageImporter
import com.example.fupan.data.ImageRepository
import com.example.fupan.data.SettingsRepository
import com.example.fupan.data.TradeRepository
import com.example.fupan.data.stock.StockDatabase
import com.example.fupan.data.stock.StockRepository
import java.io.File

/**
 * 手写 DI —— 沿用 SimpleNote 的做法，不引第三方 DI 框架。
 * 依赖关系一眼看得完，加一个框架带来的间接性大于收益。
 *
 * 注意这里装配了**两个** Database：用户数据与预置代码表物理隔离（design D4）。
 */
class AppContainer(private val context: Context) {

    val appDatabase: AppDatabase by lazy { AppDatabase.build(context) }

    val stockDatabase: StockDatabase by lazy { StockDatabase.build(context) }

    val imageFileStore: ImageFileStore by lazy { ImageFileStore(context.filesDir) }

    val imageImporter: ImageImporter by lazy { ImageImporter(context, imageFileStore) }

    val backupMonitor: BackupMonitor by lazy { BackupMonitor() }

    val imageRepository: ImageRepository by lazy {
        ImageRepository(
            imageDao = appDatabase.imageDao(),
            fileStore = imageFileStore,
            importer = imageImporter,
            backupMonitor = backupMonitor,
        )
    }

    val settingsRepository: SettingsRepository by lazy { SettingsRepository(context) }

    val dailyReviewRepository: DailyReviewRepository by lazy {
        DailyReviewRepository(
            db = appDatabase,
            dao = appDatabase.dailyReviewDao(),
            imageDao = appDatabase.imageDao(),
            fileStore = imageFileStore,
            backupMonitor = backupMonitor,
        )
    }

    val tradeRepository: TradeRepository by lazy {
        TradeRepository(
            db = appDatabase,
            dao = appDatabase.tradeDao(),
            imageDao = appDatabase.imageDao(),
            fileStore = imageFileStore,
            dailyReviewRepository = dailyReviewRepository,
            settingsRepository = settingsRepository,
            backupMonitor = backupMonitor,
        )
    }

    val stockRepository: StockRepository by lazy {
        StockRepository(stockDatabase.stockDao())
    }

    val backupPaths: BackupPaths by lazy { BackupPaths.create(context) }

    val backupManager: BackupManager by lazy {
        val internalImagesDir = java.io.File(context.filesDir, "images")
        val internalDbFile = java.io.File(context.getDatabasePath(AppDatabase.NAME).absolutePath)
        BackupManager(
            context = context,
            paths = backupPaths,
            internalImagesDir = internalImagesDir,
            internalDbFile = internalDbFile,
            imageFileStore = imageFileStore,
            dbProvider = { appDatabase },
        )
    }
}
