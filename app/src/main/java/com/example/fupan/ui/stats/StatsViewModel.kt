package com.example.fupan.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.TradeRepository
import com.example.fupan.domain.TradeStatistics
import com.example.fupan.domain.TradeStats
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class StatsViewModel(
    tradeRepository: TradeRepository,
) : ViewModel() {

    val stats: StateFlow<TradeStats> = tradeRepository.observeClosedTradesAsc()
        .map { TradeStatistics.compute(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TradeStatistics.compute(emptyList()),
        )
}
