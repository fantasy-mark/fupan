package com.example.fupan.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.example.fupan.data.stock.StockDatabase
import com.example.fupan.data.stock.StockRepository
import com.example.fupan.domain.FeeRates
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * TradeRepository 的费用与级联逻辑（spec trade-record / spec trade-statistics）。
 *
 * 之前用纯单元测试只能测纯函数；这一组靠 Robolectric 跑 Room in-memory 数据库，
 * 才能验证 resolveFee 和级联删除的真实路径。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TradeRepositoryFeeTest {

    private lateinit var db: AppDatabase
    private lateinit var tradeRepository: TradeRepository
    private lateinit var dailyReviewRepository: DailyReviewRepository
    private lateinit var fileStore: ImageFileStore
    private lateinit var settings: SettingsRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fileStore = ImageFileStore(File(ctx.cacheDir, "test-images"))
        settings = SettingsRepository(ctx)

        // DataStore 跨测试持久化（Robolectric 共享 filesDir），
        // 任何改了费率的测试都会污染后续测试。这里强制恢复默认。
        runBlocking { settings.resetFeeRates() }

        dailyReviewRepository = DailyReviewRepository(
            db = db,
            dao = db.dailyReviewDao(),
            imageDao = db.imageDao(),
            fileStore = fileStore,
            backupMonitor = com.example.fupan.data.BackupMonitor(),
        )
        tradeRepository = TradeRepository(
            db = db,
            dao = db.tradeDao(),
            imageDao = db.imageDao(),
            fileStore = fileStore,
            dailyReviewRepository = dailyReviewRepository,
            settingsRepository = settings,
            backupMonitor = com.example.fupan.data.BackupMonitor(),
        )
    }

    @After
    fun tearDown() { db.close() }

    private fun newTrade(feeManual: Boolean = false, fee: Double? = null) = Trade(
        code = "600519",
        name = "贵州茅台",
        openDate = 20000,
        openPrice = 100.0,
        quantity = 100,
        closeDate = 20010,
        closePrice = 110.0,
        fee = fee,
        feeManual = feeManual,
        createdAt = 0L,
        updatedAt = 0L,
    )

    // ---- spec trade-statistics「修改全局费率」----

    @Test
    fun `插入未手动指定手续费时按当时费率计算`() = runTest {
        val id = tradeRepository.insert(newTrade(feeManual = false, fee = null))
        val saved = tradeRepository.getById(id)!!

        // 默认费率下：
        //   买入 (openPrice=100, qty=100, amount=10000)
        //     佣金 = max(10000×0.00025, 5) = 5
        //     过户 = 10000×0.00001 = 0.1
        //   卖出 (closePrice=110, amount=11000)
        //     佣金 = max(11000×0.00025, 5) = 5
        //     过户 = 11000×0.00001 = 0.11
        //     印花税 = 11000×0.0005 = 5.5
        //   合计 = 5.1 + 10.61 = 15.71
        assertEquals(15.71, saved.fee!!, 1e-6)
    }

    @Test
    fun `手工指定的手续费不会被自动计算覆盖`() = runTest {
        val id = tradeRepository.insert(newTrade(feeManual = true, fee = 999.99))
        val saved = tradeRepository.getById(id)!!

        // 当时默认费率算出来是 15.71，但用户手填了 999.99，保存后原样保留
        assertEquals(999.99, saved.fee!!, 1e-6)
    }

    @Test
    fun `改全局费率后重保存未手填的旧交易不会改变其 fee`() = runTest {
        // 1. 旧费率下插入
        val id = tradeRepository.insert(newTrade(feeManual = false))
        val before = tradeRepository.getById(id)!!
        assertEquals(15.71, before.fee!!, 1e-6)

        // 2. 把全局费率改成十倍
        settings.updateFeeRates(FeeRates(commissionRate = 0.0025, commissionMin = 5.0))
        tradeRepository.update(before.copy(openPrice = 100.0))   // 改个无害的字段触发 save

        val after = tradeRepository.getById(id)!!
        assertEquals(
            "费率变更不应回溯改写历史 fee（spec trade-statistics）",
            15.71, after.fee!!, 1e-6,
        )
    }

    // ---- spec daily-review「删除日复盘时连带清理图片」----

    @Test
    fun `删除日复盘会清理其图片记录与磁盘文件`() = runTest {
        // 准备：写一个图片到 DAILY/date
        val date = 20010
        val path = fileStore.newRelativePath(java.time.LocalDate.ofEpochDay(date.toLong()))
        fileStore.resolve(path).writeText("fake")
        db.imageDao().insert(
            Image(
                relativePath = path,
                ownerType = ImageOwnerType.DAILY,
                ownerId = date.toLong(),
                sortOrder = 0,
                createdAt = 0L,
            )
        )
        assertNotNull(db.imageDao().getById(db.imageDao().allPaths().size.toLong()))

        dailyReviewRepository.deleteCascade(date)

        // 记录没了，文件也没了
        val remaining = db.imageDao().allPaths()
        assertEquals(0, remaining.size)
        assertEquals(false, fileStore.exists(path))
    }
}
