package com.example.fupan.ui.daily

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.fupan.ui.common.Formatters
import com.example.fupan.ui.image.FullScreenImageViewer
import com.example.fupan.ui.image.ImageSection
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyReviewScreen(vm: DailyReviewViewModel, onBack: () -> Unit) {
    val s by vm.uiState.collectAsStateWithLifecycle()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    // 离页强制落盘：防抖窗口内的最后一次输入不能丢（spec daily-review「离开页面时落盘」）
    DisposableEffect(Unit) {
        onDispose { vm.flush() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (s.date != 0) Formatters.dateWithWeekday(s.date) else "日复盘") },
                navigationIcon = { TextButton(onClick = onBack) { Text("返回") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "边写边自动保存",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // 选日期按钮：让用户主动为任意日期（含无交易 / 未来）创建日复盘
            // design D6：选完后立即 ensureExists，避免下次访问丢
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    if (s.date != 0) "日期：${Formatters.date(s.date)}" else "未选日期",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { showDatePicker = true }) { Text("选日期") }
            }

            Field("今日大盘感受", s.marketNote, vm::onMarketNoteChange)
            Field("复盘总结", s.reviewSummary, vm::onReviewSummaryChange)
            Field("明日计划", s.tomorrowPlan, vm::onTomorrowPlanChange)

            ImageSection(
                images = s.images,
                onPick = vm::onPickImages,
                onRemove = vm::onRemoveImage,
                onOpenViewer = { viewerIndex = it },
                label = "当日截图",
            )
        }
    }

    viewerIndex?.let { idx ->
        FullScreenImageViewer(
            images = s.images,
            initialIndex = idx,
            onDismiss = { viewerIndex = null },
        )
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (s.date.takeIf { it != 0 }
                ?.toLong() ?: LocalDate.now().toEpochDay()) * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val epochDay = (millis / 86_400_000L).toInt()
                        vm.onCreateForDate(epochDay)
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        maxLines = 8,
    )
}
