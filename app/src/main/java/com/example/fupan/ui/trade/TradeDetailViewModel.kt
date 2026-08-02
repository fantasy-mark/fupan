package com.example.fupan.ui.trade

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.ImageOwnerType
import com.example.fupan.data.ImageRepository
import com.example.fupan.data.Trade
import com.example.fupan.data.TradeRepository
import com.example.fupan.ui.image.DisplayImage
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TradeDetailViewModel(
    private val tradeRepository: TradeRepository,
    private val imageRepository: ImageRepository,
    private val tradeId: Long,
) : ViewModel() {

    val trade: StateFlow<Trade?> = tradeRepository.observeById(tradeId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = null,
        )

    val images: StateFlow<List<DisplayImage>> =
        imageRepository.observe(ImageOwnerType.TRADE, tradeId)
            .map { list ->
                list.map {
                    DisplayImage(
                        key = "img-${it.id}",
                        model = imageRepository.resolve(it.relativePath),
                        imageId = it.id,
                    )
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = emptyList(),
            )

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            tradeRepository.deleteTradeCascade(tradeId)
            onDone()
        }
    }

    fun close(closeDate: Int, closePrice: Double, closeReason: String?) {
        viewModelScope.launch {
            tradeRepository.close(tradeId, closeDate, closePrice, closeReason)
        }
    }
}
