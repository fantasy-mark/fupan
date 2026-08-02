package com.example.fupan.ui.trade

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.ImageOwnerType
import com.example.fupan.data.ImageRepository
import com.example.fupan.data.Trade
import com.example.fupan.data.TradeRepository
import com.example.fupan.data.stock.StockInfo
import com.example.fupan.data.stock.StockRepository
import com.example.fupan.domain.TradeField
import com.example.fupan.domain.TradeValidator
import com.example.fupan.domain.ValidationResult
import com.example.fupan.domain.toEpochDayInt
import com.example.fupan.ui.image.DisplayImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 表单状态。
 *
 * 数字字段一律用 String 而非 Double —— 用户输入「1.」「」「-」这类中间态时，
 * Double 无法表示，强行转换会让光标跳动、内容被吞。校验时才解析。
 */
data class TradeEditUiState(
    val id: Long = 0L,
    val isNew: Boolean = true,

    // 标的
    val code: String = "",
    val name: String = "",
    val market: String? = null,
    val stockQuery: String = "",
    val stockResults: List<StockInfo> = emptyList(),
    val showManualFallback: Boolean = false,
    /** 手工兜底模式：代码表里查不到，允许直接输入代码与名称 */
    val manualStockInput: Boolean = false,

    // 开仓（必填）
    val openDate: Int = LocalDate.now().toEpochDayInt(),
    val openPrice: String = "",
    val quantity: String = "",

    // 平仓（可空 = 持仓中）
    val closeDate: Int? = null,
    val closePrice: String = "",

    // 计划
    val plannedStop: String = "",
    val plannedTarget: String = "",

    // 复盘
    val openReason: String = "",
    val closeReason: String = "",
    val didRight: String = "",
    val didWrong: String = "",
    val rating: Int? = null,

    // 手续费
    val fee: String = "",
    val feeManual: Boolean = false,

    /** 已落盘的图片（编辑既有交易时） */
    val images: List<DisplayImage> = emptyList(),
    /**
     * 新建交易时选中但尚未落盘的图片。
     * 新交易还没有 id，图片没有归属可挂，只能先攥着，保存拿到 id 后再导入。
     */
    val pendingUris: List<Uri> = emptyList(),

    val validation: ValidationResult = ValidationResult(),
    val saved: Boolean = false,
) {
    val hasStock: Boolean get() = code.isNotBlank() && name.isNotBlank()
    fun errorFor(field: TradeField): String? = validation.errorFor(field)

    /** 缩略图要把「已落盘」和「待导入」两拨合起来显示，用户不该感知这个区别。 */
    val allImages: List<DisplayImage>
        get() = images + pendingUris.map {
            DisplayImage(key = "pending-$it", model = it, imageId = null)
        }
}

class TradeEditViewModel(
    private val tradeRepository: TradeRepository,
    private val stockRepository: StockRepository,
    private val imageRepository: ImageRepository,
    private val tradeId: Long,
) : ViewModel() {

    private val stockQueryFlow = MutableStateFlow("")

    private val _uiState = MutableStateFlow(TradeEditUiState(isNew = tradeId == 0L))
    val uiState: StateFlow<TradeEditUiState> = _uiState.asStateFlow()

    init {
        stockRepository.searchFlow(stockQueryFlow)
            .onEach { results ->
                val q = stockQueryFlow.value.trim()
                _uiState.value = _uiState.value.copy(
                    stockResults = results,
                    showManualFallback = q.length >= StockRepository.MIN_QUERY_LENGTH &&
                        results.isEmpty(),
                )
            }
            .launchIn(viewModelScope)

        if (tradeId != 0L) {
            viewModelScope.launch { loadExisting(tradeId) }
            imageRepository.observe(ImageOwnerType.TRADE, tradeId)
                .onEach { list ->
                    _uiState.value = _uiState.value.copy(
                        images = list.map {
                            DisplayImage(
                                key = "img-${it.id}",
                                model = imageRepository.resolve(it.relativePath),
                                imageId = it.id,
                            )
                        },
                    )
                }
                .launchIn(viewModelScope)
        }
    }

    private suspend fun loadExisting(id: Long) {
        val t = tradeRepository.getById(id) ?: return
        _uiState.value = _uiState.value.copy(
            id = t.id,
            isNew = false,
            code = t.code,
            name = t.name,
            market = t.market,
            openDate = t.openDate,
            openPrice = t.openPrice.toPlainString(),
            quantity = t.quantity.toString(),
            closeDate = t.closeDate,
            closePrice = t.closePrice?.toPlainString().orEmpty(),
            plannedStop = t.plannedStop?.toPlainString().orEmpty(),
            plannedTarget = t.plannedTarget?.toPlainString().orEmpty(),
            openReason = t.openReason.orEmpty(),
            closeReason = t.closeReason.orEmpty(),
            didRight = t.didRight.orEmpty(),
            didWrong = t.didWrong.orEmpty(),
            rating = t.rating,
            fee = t.fee?.toPlainString().orEmpty(),
            feeManual = t.feeManual,
        )
    }

    // ---------------------------------------------------------- 标的

    fun onStockQueryChange(value: String) {
        stockQueryFlow.value = value
        _uiState.value = _uiState.value.copy(stockQuery = value)
        if (value.trim().length < StockRepository.MIN_QUERY_LENGTH) {
            _uiState.value = _uiState.value.copy(
                stockResults = emptyList(), showManualFallback = false,
            )
        }
    }

    /** 选中后写入名称快照 —— 展示时不再回查代码表（spec stock-lookup）。 */
    fun onStockPicked(stock: StockInfo) {
        _uiState.value = _uiState.value.copy(
            code = stock.code,
            name = stock.name,
            market = stock.market,
            stockQuery = "",
            stockResults = emptyList(),
            showManualFallback = false,
            manualStockInput = false,
        )
        stockQueryFlow.value = ""
    }

    fun onEnterManualStockInput() {
        _uiState.value = _uiState.value.copy(
            manualStockInput = true,
            code = _uiState.value.stockQuery.trim(),
            stockResults = emptyList(),
            showManualFallback = false,
        )
    }

    fun onClearStock() {
        _uiState.value = _uiState.value.copy(
            code = "", name = "", market = null, manualStockInput = false,
        )
    }

    fun onCodeChange(v: String) { _uiState.value = _uiState.value.copy(code = v.trim()) }
    fun onNameChange(v: String) { _uiState.value = _uiState.value.copy(name = v) }

    // ---------------------------------------------------------- 各字段

    fun onOpenDateChange(v: Int) { _uiState.value = _uiState.value.copy(openDate = v) }
    fun onOpenPriceChange(v: String) { _uiState.value = _uiState.value.copy(openPrice = v) }
    fun onQuantityChange(v: String) { _uiState.value = _uiState.value.copy(quantity = v) }
    fun onCloseDateChange(v: Int?) { _uiState.value = _uiState.value.copy(closeDate = v) }
    fun onClosePriceChange(v: String) { _uiState.value = _uiState.value.copy(closePrice = v) }
    fun onPlannedStopChange(v: String) { _uiState.value = _uiState.value.copy(plannedStop = v) }
    fun onPlannedTargetChange(v: String) { _uiState.value = _uiState.value.copy(plannedTarget = v) }
    fun onOpenReasonChange(v: String) { _uiState.value = _uiState.value.copy(openReason = v) }
    fun onCloseReasonChange(v: String) { _uiState.value = _uiState.value.copy(closeReason = v) }
    fun onDidRightChange(v: String) { _uiState.value = _uiState.value.copy(didRight = v) }
    fun onDidWrongChange(v: String) { _uiState.value = _uiState.value.copy(didWrong = v) }
    fun onRatingChange(v: Int?) { _uiState.value = _uiState.value.copy(rating = v) }

    /** 手工填写手续费即视为覆盖，此后费率变更不再影响这一笔（design D10）。 */
    fun onFeeChange(v: String) {
        _uiState.value = _uiState.value.copy(fee = v, feeManual = v.isNotBlank())
    }

    fun onResetFeeToAuto() {
        _uiState.value = _uiState.value.copy(fee = "", feeManual = false)
    }

    // ---------------------------------------------------------- 图片

    fun onPickImages(uris: List<Uri>) {
        val s = _uiState.value
        if (s.id == 0L) {
            // 还没有 id，先攥着，save() 之后再导入
            _uiState.value = s.copy(pendingUris = s.pendingUris + uris)
        } else {
            viewModelScope.launch {
                imageRepository.importAll(uris, ImageOwnerType.TRADE, s.id, openDateAsLocalDate())
            }
        }
    }

    fun onRemoveImage(item: DisplayImage) {
        val id = item.imageId
        if (id == null) {
            _uiState.value = _uiState.value.copy(
                pendingUris = _uiState.value.pendingUris.filterNot { it == item.model },
            )
        } else {
            viewModelScope.launch { imageRepository.delete(id) }
        }
    }

    /** 图片按交易的开仓日期归档，而不是按导入当天 —— 目录结构才对得上业务语义。 */
    private fun openDateAsLocalDate(): LocalDate =
        LocalDate.ofEpochDay(_uiState.value.openDate.toLong())

    // ---------------------------------------------------------- 保存

    fun save() {
        val s = _uiState.value
        val result = TradeValidator.validate(
            code = s.code,
            name = s.name,
            openDate = s.openDate,
            openPrice = s.openPrice.toDoubleOrNull(),
            quantity = s.quantity.toIntOrNull(),
            closeDate = s.closeDate,
            closePrice = s.closePrice.toDoubleOrNull(),
            rating = s.rating,
            fee = s.fee.toDoubleOrNull(),
        )
        _uiState.value = s.copy(validation = result)
        if (!result.isValid) return

        val trade = Trade(
            id = s.id,
            code = s.code.trim(),
            name = s.name.trim(),
            market = s.market,
            openDate = s.openDate,
            openPrice = s.openPrice.toDouble(),
            quantity = s.quantity.toInt(),
            closeDate = s.closeDate,
            closePrice = s.closePrice.toDoubleOrNull(),
            fee = s.fee.toDoubleOrNull(),
            feeManual = s.feeManual,
            plannedStop = s.plannedStop.toDoubleOrNull(),
            plannedTarget = s.plannedTarget.toDoubleOrNull(),
            openReason = s.openReason.trimOrNull(),
            closeReason = s.closeReason.trimOrNull(),
            didRight = s.didRight.trimOrNull(),
            didWrong = s.didWrong.trimOrNull(),
            rating = s.rating,
            createdAt = 0L,   // Repository 补齐
            updatedAt = 0L,
        )

        viewModelScope.launch {
            if (s.isNew) {
                val newId = tradeRepository.insert(trade)
                // 拿到 id 才能给图片定归属
                if (s.pendingUris.isNotEmpty()) {
                    imageRepository.importAll(
                        uris = s.pendingUris,
                        ownerType = ImageOwnerType.TRADE,
                        ownerId = newId,
                        date = LocalDate.ofEpochDay(s.openDate.toLong()),
                    )
                }
            } else {
                tradeRepository.update(trade)
            }
            _uiState.value = _uiState.value.copy(saved = true)
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = _uiState.value.id
        if (id == 0L) return
        viewModelScope.launch {
            tradeRepository.deleteTradeCascade(id)
            onDone()
        }
    }
}

private fun String.trimOrNull(): String? = trim().ifBlank { null }

/** 避免 100.0 被显示成 "100.0" 而 117.5 显示成 "117.5" 的不一致。 */
private fun Double.toPlainString(): String =
    if (this % 1.0 == 0.0) toLong().toString() else toString()
