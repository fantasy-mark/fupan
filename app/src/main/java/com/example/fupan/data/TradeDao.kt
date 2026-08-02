package com.example.fupan.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TradeDao {

    /**
     * 持仓中 —— 判据是 close_date IS NULL，而非某个 status 列（design D2）。
     * 按开仓日期倒序（spec trade-record）。
     */
    @Query("SELECT * FROM trade WHERE close_date IS NULL ORDER BY open_date DESC, id DESC")
    fun observeOpenTrades(): Flow<List<Trade>>

    /** 已平仓，按平仓日期倒序（spec trade-record）。统计只吃这一批（spec trade-statistics）。 */
    @Query("SELECT * FROM trade WHERE close_date IS NOT NULL ORDER BY close_date DESC, id DESC")
    fun observeClosedTrades(): Flow<List<Trade>>

    /** 收益曲线要按平仓日期升序逐笔累加，这里直接给出正序结果避免上层再排一次。 */
    @Query("SELECT * FROM trade WHERE close_date IS NOT NULL ORDER BY close_date ASC, id ASC")
    fun observeClosedTradesAsc(): Flow<List<Trade>>

    /** 某只股票的全部历史回合，含持仓中与已平仓。 */
    @Query("SELECT * FROM trade WHERE code = :code ORDER BY open_date DESC, id DESC")
    fun observeByCode(code: String): Flow<List<Trade>>

    @Query("SELECT * FROM trade WHERE id = :id")
    fun observeById(id: Long): Flow<Trade?>

    @Query("SELECT * FROM trade WHERE id = :id")
    suspend fun getById(id: Long): Trade?

    @Query("SELECT COUNT(*) FROM trade WHERE close_date IS NULL")
    fun observeOpenCount(): Flow<Int>

    /**
     * 时间轴的日期骨架：所有发生过开仓或平仓的日期，倒序。
     * 没有交易的日期不会出现在结果里，因此时间轴天然跳过它们（spec daily-review）。
     */
    @Query(
        """
        SELECT DISTINCT d FROM (
            SELECT open_date AS d FROM trade
            UNION
            SELECT close_date AS d FROM trade WHERE close_date IS NOT NULL
        )
        ORDER BY d DESC
        """
    )
    fun observeActivityDates(): Flow<List<Int>>

    /**
     * 某一天涉及的回合。跨日回合会在开仓日和平仓日各命中一次，
     * 由上层分别标记「建仓」与「平仓」（spec daily-review）。
     */
    @Query("SELECT * FROM trade WHERE open_date = :date OR close_date = :date ORDER BY id ASC")
    fun observeTradesOnDate(date: Int): Flow<List<Trade>>

    @Query("SELECT * FROM trade WHERE open_date IN (:dates) OR close_date IN (:dates)")
    fun observeTradesOnDates(dates: List<Int>): Flow<List<Trade>>

    /** 删除交易后判断该日期是否已无任何交易，用于清理空壳日复盘（design D12b）。 */
    @Query("SELECT COUNT(*) FROM trade WHERE open_date = :date OR close_date = :date")
    suspend fun countTradesOnDate(date: Int): Int

    @Insert
    suspend fun insert(trade: Trade): Long

    @Update
    suspend fun update(trade: Trade)

    @Delete
    suspend fun delete(trade: Trade)

    /**
     * 仅供 Repository 的级联删除内部调用。
     * 直接调用会留下孤儿图片文件 —— 请用 TradeRepository.deleteTradeCascade（design D5）。
     */
    @Query("DELETE FROM trade WHERE id = :id")
    suspend fun deleteByIdUnsafe(id: Long)
}
