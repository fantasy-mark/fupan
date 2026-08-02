package com.example.fupan.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/**
 * 日复盘仓库。
 *
 * 公开四个动作：
 *   · [ensureExists] 由开仓/平仓触发，确保有交易的当天有日复盘可写
 *   · [save] upsert 主键即日期，天然防重复
 *   · [deleteCascade] 删日复盘时连带清掉其图片（spec daily-review「日复盘未显示」/D5）
 *   · [getByDate] 判定空壳清理时用
 */
class DailyReviewRepository(
    private val db: AppDatabase,
    private val dao: DailyReviewDao,
    private val imageDao: ImageDao,
    private val fileStore: ImageFileStore,
    private val backupMonitor: BackupMonitor,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    fun observeByDate(date: Int): Flow<DailyReview?> = dao.observeByDate(date)

    fun observeByDates(dates: List<Int>): Flow<List<DailyReview>> = dao.observeByDates(dates)

    fun observeAll(): Flow<List<DailyReview>> = dao.observeAll()

    suspend fun getByDate(date: Int): DailyReview? = dao.getByDate(date)

    /**
     * 确保当天存在日复盘记录，不存在则建一个四字段全空的空壳。
     * 已存在时不动它 —— 否则会覆盖用户已经写好的内容。
     */
    suspend fun ensureExists(date: Int) {
        if (dao.getByDate(date) != null) return
        val now = nowMillis()
        dao.upsert(DailyReview(date = date, createdAt = now, updatedAt = now))
        backupMonitor.markDirty()
    }

    /** date 是主键，upsert 天然保证一天最多一条（spec daily-review）。 */
    suspend fun save(review: DailyReview) {
        val existing = dao.getByDate(review.date)
        dao.upsert(
            review.copy(
                createdAt = existing?.createdAt ?: nowMillis(),
                updatedAt = nowMillis(),
            )
        )
        backupMonitor.markDirty()
    }

    /**
     * 级联删除（design D5）：先删磁盘文件，再在事务内删记录。
     * 顺序反过来的话，记录没了就再也找不到该删哪些文件。
     */
    suspend fun deleteCascade(date: Int) {
        val ownerId = date.toLong()
        val paths = imageDao.getByOwner(ImageOwnerType.DAILY, ownerId).map { it.relativePath }
        fileStore.deleteAll(paths)
        db.withTransaction {
            imageDao.deleteByOwnerUnsafe(ImageOwnerType.DAILY, ownerId)
            dao.deleteByDateUnsafe(date)
        }
        backupMonitor.markDirty()
    }
}
