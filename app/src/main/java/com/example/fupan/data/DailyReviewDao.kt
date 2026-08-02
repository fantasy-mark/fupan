package com.example.fupan.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyReviewDao {

    @Query("SELECT * FROM daily_review WHERE date = :date")
    fun observeByDate(date: Int): Flow<DailyReview?>

    @Query("SELECT * FROM daily_review WHERE date = :date")
    suspend fun getByDate(date: Int): DailyReview?

    @Query("SELECT * FROM daily_review WHERE date IN (:dates)")
    fun observeByDates(dates: List<Int>): Flow<List<DailyReview>>

    @Query("SELECT * FROM daily_review ORDER BY date DESC")
    fun observeAll(): Flow<List<DailyReview>>

    /**
     * date 是主键，因此 upsert 天然保证「一天最多一条」：
     * 同一天反复保存只会更新同一行，不可能插出第二条（spec daily-review）。
     */
    @Upsert
    suspend fun upsert(review: DailyReview)

    /**
     * 仅供 Repository 的级联删除内部调用 —— 见 DailyReviewRepository.deleteCascade（design D5）。
     */
    @Query("DELETE FROM daily_review WHERE date = :date")
    suspend fun deleteByDateUnsafe(date: Int)
}
