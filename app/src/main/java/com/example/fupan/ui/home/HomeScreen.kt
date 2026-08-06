package com.example.fupan.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.fupan.data.BackupSnapshot
import com.example.fupan.data.Trade
import com.example.fupan.domain.holdDaysAsOf
import com.example.fupan.domain.pnl
import com.example.fupan.domain.pnlPct
import com.example.fupan.domain.toEpochDayInt
import com.example.fupan.ui.common.Formatters
import com.example.fupan.ui.image.FullScreenImageViewer
import com.example.fupan.ui.theme.pnlColor
import com.example.fupan.ui.trade.CloseTradeDialog
import java.time.LocalDate
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onAddTrade: () -> Unit,
    onOpenTrade: (Long) -> Unit,
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDailyReview: (Int) -> Unit,
) {
    val s by vm.uiState.collectAsStateWithLifecycle()
    var closingTrade by remember { mutableStateOf<Trade?>(null) }
    var viewerDay by remember { mutableStateOf<TimelineDay?>(null) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val today = LocalDate.now().toEpochDayInt()

    LaunchedEffect(vm) {
        vm.events.collect { ev ->
            when (ev) {
                is HomeViewModel.RestoreEvent.Success ->
                    snackbarHostState.showSnackbar("已恢复 ${ev.snapshot.tradeCount} 笔交易")
                is HomeViewModel.RestoreEvent.Error ->
                    snackbarHostState.showSnackbar(ev.message)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("复盘") },
                actions = {
                    IconButton(onClick = onOpenStats) {
                        Icon(Icons.Default.BarChart, contentDescription = "统计")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "设置")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTrade) {
                Icon(Icons.Default.Add, contentDescription = "新建交易")
            }
        },
    ) { padding ->
        if (s.isEmpty && s.restorePrompt == null) {
            EmptyHome(modifier = Modifier.fillMaxSize().padding(padding), onAddTrade = onAddTrade)
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            s.restorePrompt?.let { snap ->
                RestorePromptBar(
                    snapshot = snap,
                    inProgress = s.restoreInProgress,
                    onAccept = vm::acceptRestore,
                    onDismiss = vm::dismissRestorePrompt,
                )
            }
            // 昨日的「明日计划」banner —— 比概览条更显眼（design D2）
            s.tomorrowPlanBanner?.let { text ->
                TomorrowPlanBanner(text = text)
            }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, bottom = 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { OverviewBar(openCount = s.openCount, realizedPnl = s.realizedPnl) }

            if (s.openTrades.isNotEmpty()) {
                item {
                    Text("持仓中", style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
                items(s.openTrades, key = { "open-${it.id}" }) { t ->
                    OpenPositionCard(
                        trade = t,
                        today = today,
                        onClick = { onOpenTrade(t.id) },
                        onClose = { closingTrade = t },
                    )
                }
            }

            item {
                Text("时间轴", style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp))
            }
            items(s.timeline, key = { "day-${it.date}" }) { day ->
                TimelineDayCard(
                    day = day,
                    onClickTrade = onOpenTrade,
                    onClickReview = { onOpenDailyReview(day.date) },
                    onClickImage = { viewerDay = day; viewerIndex = it },
                )
            }
        }
        }
    }

    closingTrade?.let { t ->
        CloseTradeDialog(
            trade = t,
            onDismiss = { closingTrade = null },
            onConfirm = { date, price, reason ->
                vm.closeTrade(t.id, date, price, reason)
                closingTrade = null
            },
        )
    }

    val vd = viewerDay
    val vi = viewerIndex
    if (vd != null && vi != null) {
        FullScreenImageViewer(
            images = vd.images,
            initialIndex = vi,
            onDismiss = { viewerDay = null; viewerIndex = null },
        )
    }
}

/** 常驻概览条：持仓笔数 + 累计已实现盈亏（spec daily-review）。 */
@Composable
private fun OverviewBar(openCount: Int, realizedPnl: Double) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("持仓中", style = MaterialTheme.typography.labelMedium)
                Text("$openCount 笔", style = MaterialTheme.typography.titleLarge)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("累计已实现", style = MaterialTheme.typography.labelMedium)
                Text(
                    text = Formatters.signedMoney(realizedPnl),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = pnlColor(realizedPnl),
                )
            }
        }
    }
}

/**
 * 持仓卡片。
 *
 * 刻意不显示任何浮动盈亏（design D6）：本应用不接行情，算不出来。
 * 显示占位符或 0 都是误导 —— 浮盈去券商 App 看。
 */
@Composable
private fun OpenPositionCard(
    trade: Trade,
    today: Int,
    onClick: () -> Unit,
    onClose: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(trade.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        trade.code,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "${Formatters.dateShort(trade.openDate)} 建仓 " +
                        "@${Formatters.price(trade.openPrice)} × ${trade.quantity}股 · " +
                        "持有${trade.holdDaysAsOf(today)}天",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onClose) { Text("平仓") }
        }
    }
}

@Composable
private fun TimelineDayCard(
    day: TimelineDay,
    onClickTrade: (Long) -> Unit,
    onClickReview: () -> Unit,
    onClickImage: (Int) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = Formatters.dateWithWeekday(day.date),
                style = MaterialTheme.typography.titleSmall,
            )

            val note = day.review?.marketNote
            Text(
                text = if (note.isNullOrBlank()) "写点什么…" else note,
                style = MaterialTheme.typography.bodyMedium,
                color = if (note.isNullOrBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clickable(onClick = onClickReview),
            )

            if (day.images.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(day.images, key = { _, it -> it.key }) { index, img ->
                        AsyncImage(
                            model = img.model,
                            contentDescription = "当日截图",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onClickImage(index) },
                        )
                    }
                }
            }

            if (day.entries.isNotEmpty()) {
                HorizontalDivider()
                day.entries.forEach { entry ->
                    TimelineTradeRow(entry = entry, onClick = { onClickTrade(entry.trade.id) })
                }
            }
        }
    }
}

@Composable
private fun TimelineTradeRow(entry: TimelineEntry, onClick: () -> Unit) {
    val t = entry.trade
    val isClose = entry.role == TradeRole.CLOSE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = if (isClose) "平仓" else "建仓",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(t.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
            maxLines = 1, overflow = TextOverflow.Ellipsis)

        if (isClose) {
            val p = t.pnl ?: 0.0
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    Formatters.signedMoney(p),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    color = pnlColor(p),
                )
                t.pnlPct?.let {
                    Text(
                        Formatters.signedPercent(it),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        color = pnlColor(p),
                    )
                }
            }
        } else {
            Text(
                "@${Formatters.price(t.openPrice)} × ${t.quantity}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyHome(modifier: Modifier, onAddTrade: () -> Unit) {
    Column(
        modifier = modifier.padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("还没有任何记录", style = MaterialTheme.typography.titleMedium)
        Text(
            "记下第一笔交易，从建仓开始。平仓信息可以日后再补。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        TextButton(onClick = onAddTrade) { Text("新建交易") }
    }
}

/** 启动时发现内部空 + 外部有备份时的恢复提示横幅（spec data-backup「启动时恢复提示」）。 */
@Composable
private fun RestorePromptBar(
    snapshot: BackupSnapshot,
    inProgress: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("发现上次的数据", style = MaterialTheme.typography.titleSmall)
            Text(
                "备份时间：${Formatters.dateTime(snapshot.createdAt)} · ${snapshot.tradeCount} 笔交易、${snapshot.dailyReviewCount} 段复盘、${snapshot.imageCount} 张图",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            Text(
                "恢复将覆盖当前所有数据。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss, enabled = !inProgress) { Text("跳过") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onAccept, enabled = !inProgress) {
                    Text(if (inProgress) "恢复中…" else "恢复")
                }
            }
        }
    }
}
/**
 * 昨日的「明日计划」横幅（spec daily-review-banner）。
 * 必须在概览条之上出现（design D2），让用户一进 app 就看到昨天为自己今天安排的事。
 */
@Composable
private fun TomorrowPlanBanner(text: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "📌",  // 📌
                style = MaterialTheme.typography.headlineSmall,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "今日计划",   // 今日计划
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "（从昨日日复盘里读取）",  // （从昨日日复盘里读取）
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.7f),
                )
            }
        }
    }
}


