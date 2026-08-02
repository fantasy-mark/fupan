package com.example.fupan.data.stock

import androidx.room.Dao
import androidx.room.Query

@Dao
interface StockDao {

    /**
     * 三路模糊匹配（spec stock-lookup）：代码前缀 / 拼音首字母前缀 / 名称包含。
     *
     * 排序刻意分三档，让最可能命中的排在前面：
     *   0 代码前缀   —— 用户敲数字时几乎总是想要这个
     *   1 拼音首字母 —— 敲字母时的主路径
     *   2 名称包含   —— 兜底
     *
     * LIKE 在 SQLite 中对 ASCII 大小写不敏感，因此拼音无需额外做小写化。
     */
    @Query(
        """
        SELECT * FROM stock_info
        WHERE code LIKE :query || '%'
           OR pinyin_abbr LIKE :query || '%'
           OR name LIKE '%' || :query || '%'
        ORDER BY
            CASE
                WHEN code LIKE :query || '%' THEN 0
                WHEN pinyin_abbr LIKE :query || '%' THEN 1
                ELSE 2
            END,
            code ASC
        LIMIT :limit
        """
    )
    suspend fun search(query: String, limit: Int = 30): List<StockInfo>

    @Query("SELECT * FROM stock_info WHERE code = :code")
    suspend fun getByCode(code: String): StockInfo?

    @Query("SELECT COUNT(*) FROM stock_info")
    suspend fun count(): Int
}
