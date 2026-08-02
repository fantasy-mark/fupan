package com.example.fupan.data.stock

import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

class StockRepository(private val dao: StockDao) {

    /**
     * 少于 [MIN_QUERY_LENGTH] 个字符直接返回空，不下探数据库（spec stock-lookup）。
     * 5500 行的表虽然不大，但单字符查询会命中几百条，
     * 既没有参考价值又会让列表抖动。
     */
    suspend fun search(query: String, limit: Int = DEFAULT_LIMIT): List<StockInfo> {
        val q = query.trim()
        if (q.length < MIN_QUERY_LENGTH) return emptyList()
        return dao.search(q, limit)
    }

    suspend fun getByCode(code: String): StockInfo? = dao.getByCode(code.trim())

    suspend fun count(): Int = dao.count()

    /**
     * 输入流 -> 结果流。防抖 + 去重 + 取消上一次查询三件事一起做完，
     * 避免每个 ViewModel 各写一遍。
     */
    @OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun searchFlow(queryFlow: Flow<String>, limit: Int = DEFAULT_LIMIT): Flow<List<StockInfo>> =
        queryFlow
            .map { it.trim() }
            .distinctUntilChanged()
            .debounce(DEBOUNCE_MS)
            .mapLatest { search(it, limit) }

    companion object {
        const val MIN_QUERY_LENGTH = 2
        const val DEBOUNCE_MS = 200L
        const val DEFAULT_LIMIT = 30
    }
}
