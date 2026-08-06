package com.example.fupan.ui.daily

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.DailyReview
import com.example.fupan.data.DailyReviewRepository
import com.example.fupan.data.ImageOwnerType
import com.example.fupan.data.ImageRepository
import com.example.fupan.ui.image.DisplayImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DailyReviewUiState(
    val date: Int = 0,
    /** 今日大盘感受 */
    val marketNote: String = "",
    /** 复盘总结 */
    val reviewSummary: String = "",
    /** 明日计划 —— 唯一有跨日价值的字段，昨天写的会在今天首页 banner 展示 */
    val tomorrowPlan: String = "",
    val images: List<DisplayImage> = emptyList(),
    val loaded: Boolean = false,
)

/**
 * 日复盘编辑。
 *
 * 自动保存而非显式保存按钮（spec daily-review「日复盘的编辑」）：
 * 盘后随手记两句是这个页面的主要用法，让用户记得点保存只会导致内容丢失。
 *
 * 两条保障：
 *   · 输入停止 [DEBOUNCE_MS] 后落盘，避免每敲一个字写一次库
 *   · 离页时 [flush] 强制落盘，防抖窗口内的最后一次修改不会丢
 */
class DailyReviewViewModel(
    private val repository: DailyReviewRepository,
    private val imageRepository: ImageRepository,
    private val date: Int,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DailyReviewUiState(date = date))
    val uiState: StateFlow<DailyReviewUiState> = _uiState.asStateFlow()

    private var saveJob: Job? = null

    init {
        loadExisting()
        // 日复盘的 ownerId 就是日期本身，不像交易那样要等 id，可以直接观察
        imageRepository.observe(ImageOwnerType.DAILY, date.toLong())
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

    private fun loadExisting() {
        viewModelScope.launch {
            val existing = repository.getByDate(date)
            _uiState.value = _uiState.value.copy(
                date = date,
                marketNote = existing?.marketNote.orEmpty(),
                reviewSummary = existing?.reviewSummary.orEmpty(),
                tomorrowPlan = existing?.tomorrowPlan.orEmpty(),
                loaded = true,
            )
        }
    }

    /**
     * 用户主动为任意日期创建日复盘（含无交易 / 未来日期）。
     * design D6：选日期时**立即** ensureExists 创建空壳，避免下次访问丢。
     */
    fun onCreateForDate(targetDate: Int) {
        viewModelScope.launch {
            repository.ensureExists(targetDate)
            loadExisting()
        }
    }

    fun onPickImages(uris: List<Uri>) {
        viewModelScope.launch {
            // 图片归档到复盘所属的那一天，而不是导入当天
            repository.ensureExists(date)
            imageRepository.importAll(
                uris = uris,
                ownerType = ImageOwnerType.DAILY,
                ownerId = date.toLong(),
                date = LocalDate.ofEpochDay(date.toLong()),
            )
        }
    }

    fun onRemoveImage(item: DisplayImage) {
        item.imageId?.let { id -> viewModelScope.launch { imageRepository.delete(id) } }
    }

    fun onMarketNoteChange(v: String) = update { it.copy(marketNote = v) }
    fun onReviewSummaryChange(v: String) = update { it.copy(reviewSummary = v) }
    fun onTomorrowPlanChange(v: String) = update { it.copy(tomorrowPlan = v) }

    private fun update(transform: (DailyReviewUiState) -> DailyReviewUiState) {
        _uiState.value = transform(_uiState.value)
        scheduleSave()
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(DEBOUNCE_MS)
            persist()
        }
    }

    /** 离页时调用，把防抖窗口内还没写的内容强制落盘。 */
    fun flush() {
        saveJob?.cancel()
        viewModelScope.launch { persist() }
    }

    private suspend fun persist() {
        val s = _uiState.value
        if (!s.loaded) return
        repository.save(
            DailyReview(
                date = s.date,
                marketNote = s.marketNote.trimOrNull(),
                reviewSummary = s.reviewSummary.trimOrNull(),
                tomorrowPlan = s.tomorrowPlan.trimOrNull(),
                createdAt = 0L,   // Repository 保留原值
                updatedAt = 0L,
            )
        )
    }

    companion object {
        const val DEBOUNCE_MS = 500L
    }
}

private fun String.trimOrNull(): String? = trim().ifBlank { null }
