package com.example.fupan.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.BackupManager
import com.example.fupan.data.BackupSnapshot
import com.example.fupan.data.DailyReview
import com.example.fupan.data.DailyReviewRepository
import com.example.fupan.data.ImageRepository
import com.example.fupan.data.IncompatibleBackupException
import com.example.fupan.data.Trade
import com.example.fupan.data.TradeRepository
import com.example.fupan.domain.pnl
import com.example.fupan.ui.image.DisplayImage
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 一条回合在某一天扮演的角色。跨日回合会以两种角色各出现一次。 */
enum class TradeRole { OPEN, CLOSE }

data class TimelineEntry(val trade: Trade, val role: TradeRole)

data class TimelineDay(
    val date: Int,
    val review: DailyReview?,
    val entries: List<TimelineEntry>,
    val images: List<DisplayImage> = emptyList(),
)

data class HomeUiState(
    val openTrades: List<Trade> = emptyList(),
    val openCount: Int = 0,
    /** 累计已实现盈亏 —— 只含已平仓，持仓中的浮盈算不出来也不显示（design D6） */
    val realizedPnl: Double = 0.0,
    val timeline: List<TimelineDay> = emptyList(),
    val isEmpty: Boolean = false,
    val restorePrompt: BackupSnapshot? = null,
    val restoreInProgress: Boolean = false,
    /** 昨天日复盘里的「明日计划」—— 跨日工作流的核心（spec daily-review-banner）。 */
    val tomorrowPlanBanner: String? = null,
)

class HomeViewModel(
    private val tradeRepository: TradeRepository,
    private val dailyReviewRepository: DailyReviewRepository,
    private val imageRepository: ImageRepository,
    private val backupManager: BackupManager,
) : ViewModel() {

    private val restoreState = MutableStateFlow<RestoreState>(RestoreState.Idle)
    private val dismissed = MutableStateFlow(false)

    /**
     * 一次性事件流：成功/失败消息各发一次，UI 端 collect 消费后不会重复触发。
     * 用 SharedFlow 而非 MutableStateFlow —— 后者一被清空 LaunchedEffect 协程就被取消，
     * Snackbar 还没显示完就被打断。
     */
    private val _events = MutableSharedFlow<RestoreEvent>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<RestoreEvent> = _events.asSharedFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        tradeRepository.observeOpenTrades(),
        tradeRepository.observeClosedTrades(),
        dailyReviewRepository.observeAll(),
        imageRepository.observeAllDailyImages(),
        dismissed,
        restoreState,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val open = values[0] as List<Trade>
        @Suppress("UNCHECKED_CAST")
        val closed = values[1] as List<Trade>
        @Suppress("UNCHECKED_CAST")
        val reviews = values[2] as List<DailyReview>
        @Suppress("UNCHECKED_CAST")
        val dailyImages = values[3] as List<com.example.fupan.data.Image>
        val isDismissed = values[4] as Boolean
        val rs = values[5] as RestoreState
        val all = open + closed
        val reviewsByDate = reviews.associateBy { it.date }
        val imagesByDate = dailyImages.groupBy { it.ownerId.toInt() }

        val timeline = buildTimeline(all, reviewsByDate).map { day ->
            day.copy(
                images = imagesByDate[day.date].orEmpty().map {
                    DisplayImage(
                        key = "img-${it.id}",
                        model = imageRepository.resolve(it.relativePath),
                        imageId = it.id,
                    )
                },
            )
        }

        // design D3/D4：昨天按 epochDay - 1 算（无时区陷阱），banner 内容从
        // 已经在订阅的 reviews 派生（零额外查询）。
        val today: Int = java.time.LocalDate.now().toEpochDay().toInt()
        val banner: String? = computeTomorrowPlanBanner(reviews, today)

        val base = HomeUiState(
            openTrades = open,
            openCount = open.size,
            realizedPnl = closed.sumOf { it.pnl ?: 0.0 },
            timeline = timeline,
            isEmpty = all.isEmpty() && timeline.isEmpty(),
            tomorrowPlanBanner = banner,
        )

        // 恢复提示只在「内部空、外部有」时弹；恢复进行中压住提示。
        // 成功/失败走 events SharedFlow（一次性事件）—— 不与 restoreState 互相取消。
        when (rs) {
            is RestoreState.InProgress -> base.copy(restoreInProgress = true)
            RestoreState.Idle -> {
                val prompt = if (all.isEmpty() && timeline.isEmpty() && !isDismissed) {
                    backupManager.peek()?.takeIf { !it.isEmpty }
                } else null
                base.copy(restorePrompt = prompt)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun dismissRestorePrompt() {
        dismissed.value = true
        // 不在 uiState 里改：dismissed.value 改之后，viewModel 不会重发 state；
        // 这里通过 MutableStateFlow 触发新一次 combine，让 prompt 字段被重算为 null
        restoreState.value = RestoreState.Idle
    }

    fun acceptRestore() {
        val snap = uiState.value.restorePrompt
        if (snap == null) return
        restoreState.value = RestoreState.InProgress
        viewModelScope.launch {
            try {
                backupManager.restore()
                _events.tryEmit(RestoreEvent.Success(snap))
            } catch (e: IncompatibleBackupException) {
                _events.tryEmit(RestoreEvent.Error(e.message ?: "备份与当前版本不兼容"))
            } catch (e: Exception) {
                _events.tryEmit(RestoreEvent.Error(e.message ?: "恢复失败"))
            } finally {
                restoreState.value = RestoreState.Idle
            }
        }
    }

    fun clearRestoreSuccess() { restoreState.value = RestoreState.Idle }
    fun clearRestoreError() { restoreState.value = RestoreState.Idle }

    fun closeTrade(id: Long, closeDate: Int, closePrice: Double, closeReason: String?) {
        viewModelScope.launch {
            tradeRepository.close(id, closeDate, closePrice, closeReason)
        }
    }

    fun saveDailyReview(review: DailyReview) {
        viewModelScope.launch { dailyReviewRepository.save(review) }
    }

    /** 恢复流程的中间状态机（UI 状态用）。 */
    sealed interface RestoreState {
        data object Idle : RestoreState
        data object InProgress : RestoreState
    }

    /** 一次性事件（Snackbar 用），与 RestoreState 解耦避免互相取消。 */
    sealed interface RestoreEvent {
        data class Success(val snapshot: BackupSnapshot) : RestoreEvent
        data class Error(val message: String) : RestoreEvent
    }

    companion object {
        /**
         * 把交易摊到日期上。
         *
         * 两条关键行为：
         *  1. 一条 7/22 开仓、7/31 平仓的回合，会在 7/22 以 OPEN、在 7/31 以 CLOSE
         *     各出现一次（spec daily-review「跨日回合出现两次」）。
         *     只按开仓日归档的话，平仓当天的时间轴会莫名其妙地空着。
         *  2. 已无交易但**写有内容**的日期同样要出现（design D12b）。
         *     否则用户删光当天交易后，那段复盘文字就变成了看不见的孤儿，
         *     还会在日后补录交易时毫无预兆地重新冒出来。
         */
        fun buildTimeline(
            trades: List<Trade>,
            reviewsByDate: Map<Int, DailyReview>,
        ): List<TimelineDay> {
            val byDate = mutableMapOf<Int, MutableList<TimelineEntry>>()
            trades.forEach { t ->
                byDate.getOrPut(t.openDate) { mutableListOf() }
                    .add(TimelineEntry(t, TradeRole.OPEN))
                t.closeDate?.let { cd ->
                    byDate.getOrPut(cd) { mutableListOf() }
                        .add(TimelineEntry(t, TradeRole.CLOSE))
                }
            }
            // 有内容但当天已无交易的日期，补成一个只有文字的节点
            reviewsByDate.values
                .filterNot { it.isBlank }
                .forEach { byDate.getOrPut(it.date) { mutableListOf() } }

            return byDate.entries
                .sortedByDescending { it.key }
                .map { (date, entries) ->
                    TimelineDay(
                        date = date,
                        review = reviewsByDate[date],
                        // 同一天内先平仓后建仓，符合盘后复盘的叙述顺序
                        entries = entries.sortedBy { it.role.ordinal }.reversed(),
                    )
                }
        }
    }
}

/**
 * 横幅内容计算（spec daily-review-banner）—— 抽成纯函数便于单测。
 * 昨天 = todayEpochDay - 1；reviews 找不到、或昨日无记录、或明日计划为空/null
 * 都视为无 banner（返回 null）。
 */
internal fun computeTomorrowPlanBanner(
    reviews: List<com.example.fupan.data.DailyReview>,
    todayEpochDay: Int,
): String? {
    val yesterday = todayEpochDay - 1
    return reviews.firstOrNull { it.date == yesterday }
        ?.tomorrowPlan
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
}
