package com.example.fupan.data

import androidx.room.withTransaction
import com.example.fupan.domain.FeeCalculator
import com.example.fupan.domain.FeeRates
import kotlinx.coroutines.flow.Flow

/**
 * 交易回合仓库。
 *
 * 承担三件 DAO 不该管的事：
 *   1. 手续费按当前费率自动计算，但用户手工填过就不覆盖（design D10）
 *   2. 保存开仓/平仓时确保当日日复盘存在（spec daily-review）
 *   3. 删除时的文件级联清理（design D5）
 */
class TradeRepository(
    private val db: AppDatabase,
    private val dao: TradeDao,
    private val imageDao: ImageDao,
    private val fileStore: ImageFileStore,
    private val dailyReviewRepository: DailyReviewRepository,
    private val settingsRepository: SettingsRepository,
    private val backupMonitor: BackupMonitor,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    fun observeOpenTrades(): Flow<List<Trade>> = dao.observeOpenTrades()

    fun observeClosedTrades(): Flow<List<Trade>> = dao.observeClosedTrades()

    /** 收益曲线用：按平仓日期升序，便于逐笔累加。 */
    fun observeClosedTradesAsc(): Flow<List<Trade>> = dao.observeClosedTradesAsc()

    fun observeByCode(code: String): Flow<List<Trade>> = dao.observeByCode(code)

    fun observeById(id: Long): Flow<Trade?> = dao.observeById(id)

    fun observeOpenCount(): Flow<Int> = dao.observeOpenCount()

    fun observeActivityDates(): Flow<List<Int>> = dao.observeActivityDates()

    fun observeTradesOnDate(date: Int): Flow<List<Trade>> = dao.observeTradesOnDate(date)

    fun observeTradesOnDates(dates: List<Int>): Flow<List<Trade>> = dao.observeTradesOnDates(dates)

    suspend fun getById(id: Long): Trade? = dao.getById(id)

    /**
     * 新建交易回合。返回新记录的 id。
     *
     * 调用方应当已通过 TradeValidator 校验；这里不重复校验，
     * 但会补齐 fee 与时间戳，并确保相关日期的日复盘存在。
     */
    suspend fun insert(trade: Trade): Long {
        val now = nowMillis()
        val prepared = trade.copy(
            fee = resolveFee(trade),
            createdAt = now,
            updatedAt = now,
        )
        val id = dao.insert(prepared)
        ensureDailyReviews(prepared)
        backupMonitor.markDirty()
        return id
    }

    /**
     * 更新交易 —— fee **必须**保持插入时的值，不重新计算。
     *
     * 若 update 时再调 resolveFee，则费率变更后再编辑旧交易，
     * 旧交易会按新费率重算 —— 这与「改费率不回溯改写历史」的承诺冲突。
     * 已有的 fee 才是真相，applyRate 一次就锁定。
     */
    suspend fun update(trade: Trade) {
        val existing = dao.getById(trade.id)
        val prepared = trade.copy(
            fee = existing?.fee,                  // 保留历史 fee，null 也保留（罕见）
            feeManual = existing?.feeManual ?: false,
            createdAt = existing?.createdAt ?: nowMillis(),
            updatedAt = nowMillis(),
        )
        dao.update(prepared)
        ensureDailyReviews(prepared)
        backupMonitor.markDirty()
    }

    /** 两阶段录入的第二阶段：为持仓中的回合补齐平仓信息（spec trade-record）。 */
    suspend fun close(id: Long, closeDate: Int, closePrice: Double, closeReason: String? = null) {
        val trade = dao.getById(id) ?: return
        update(
            trade.copy(
                closeDate = closeDate,
                closePrice = closePrice,
                closeReason = closeReason ?: trade.closeReason,
            )
        )
    }

    // 注：close() 内部已经调 update()，会触发 markDirty()，不必重复。

    /**
     * 级联删除（design D5）。
     *
     * 顺序不可调换：先查路径 → 删文件 → 事务内删记录。
     * 若依赖数据库外键级联，行会被悄悄删掉而文件留在磁盘上，
     * 且再也无法追溯该删哪个文件 —— 这正是本项目不给 Image 建外键的原因。
     */
    suspend fun deleteTradeCascade(id: Long) {
        val trade = dao.getById(id)
        val paths = imageDao.getByOwner(ImageOwnerType.TRADE, id).map { it.relativePath }
        fileStore.deleteAll(paths)
        db.withTransaction {
            imageDao.deleteByOwnerUnsafe(ImageOwnerType.TRADE, id)
            dao.deleteByIdUnsafe(id)
        }
        // 交易没了，当天的日复盘可能变成孤儿 —— 必须在删除之后再判断（design D12b）
        trade?.let {
            cleanupOrphanReviews(listOfNotNull(it.openDate, it.closeDate))
        }
        backupMonitor.markDirty()
    }

    /**
     * 清理因交易被删而变成孤儿的**空壳**日复盘（design D12b）。
     *
     * 有内容的日复盘一律保留 —— 静默丢弃用户写过的文字是不可接受的。
     * 保留下来的日期由首页时间轴按「有内容」的规则继续展示，不会变成看不见的孤儿。
     */
    private suspend fun cleanupOrphanReviews(dates: List<Int>) {
        dates.distinct().forEach { date ->
            if (dao.countTradesOnDate(date) > 0) return@forEach
            val review = dailyReviewRepository.getByDate(date) ?: return@forEach
            if (review.isBlank) dailyReviewRepository.deleteCascade(date)
        }
    }

    /**
     * 手续费：用户手工填过就原样保留，否则按当前费率算。
     *
     * 算出来的值会落库并冻结在这一刻的费率上 —— 日后改费率不回溯改写历史交易
     * （spec trade-statistics「修改全局费率」）。
     */
    private suspend fun resolveFee(trade: Trade): Double {
        if (trade.feeManual) return trade.fee ?: 0.0
        val rates: FeeRates = settingsRepository.currentFeeRates()
        return FeeCalculator.roundTripFee(
            openPrice = trade.openPrice,
            quantity = trade.quantity,
            closePrice = trade.closePrice,
            rates = rates,
        )
    }

    /** 开仓日与平仓日都要有日复盘可写 —— 它们都会出现在首页时间轴上。 */
    private suspend fun ensureDailyReviews(trade: Trade) {
        dailyReviewRepository.ensureExists(trade.openDate)
        trade.closeDate?.let { dailyReviewRepository.ensureExists(it) }
    }
}
