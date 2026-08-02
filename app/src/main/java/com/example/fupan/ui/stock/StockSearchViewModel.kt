package com.example.fupan.ui.stock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.stock.StockInfo
import com.example.fupan.data.stock.StockRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class StockSearchUiState(
    val query: String = "",
    val results: List<StockInfo> = emptyList(),
    val totalCount: Int = 0,
    /** 输入够长但一条都没匹配到 —— UI 据此给出「手工输入」的兜底入口。 */
    val showManualFallback: Boolean = false,
)

class StockSearchViewModel(
    private val repository: StockRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")

    private val _uiState = MutableStateFlow(StockSearchUiState())
    val uiState: StateFlow<StockSearchUiState> = _uiState.asStateFlow()

    init {
        // 防抖 + 短路 + 取消上一次查询都在 repository 里做掉了（spec stock-lookup）
        repository.searchFlow(queryFlow)
            .onEach { results ->
                val q = queryFlow.value.trim()
                _uiState.value = _uiState.value.copy(
                    results = results,
                    showManualFallback = q.length >= StockRepository.MIN_QUERY_LENGTH &&
                        results.isEmpty(),
                )
            }
            .launchIn(viewModelScope)

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(totalCount = repository.count())
        }
    }

    fun onQueryChange(value: String) {
        queryFlow.value = value
        _uiState.value = _uiState.value.copy(query = value)
        if (value.trim().length < StockRepository.MIN_QUERY_LENGTH) {
            // 短路时立刻清空，否则上一次的结果会停留在屏幕上
            _uiState.value = _uiState.value.copy(results = emptyList(), showManualFallback = false)
        }
    }

    fun clear() {
        queryFlow.value = ""
        _uiState.value = _uiState.value.copy(
            query = "", results = emptyList(), showManualFallback = false,
        )
    }
}
