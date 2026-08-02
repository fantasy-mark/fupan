package com.example.fupan.ui.common

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager

/**
 * 日期输入框。对外一律用 epochDay，内部才转成 Material3 需要的 UTC 毫秒。
 *
 * 只读 + 点击弹出选择器：交易日期手敲极易出错，而且 epochDay 本来就不适合手输。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    epochDay: Int?,
    onChange: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
    clearable: Boolean = false,
) {
    var showPicker by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    OutlinedTextField(
        value = epochDay?.let { Formatters.date(it) } ?: "",
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        modifier = modifier.onFocusChanged { state ->
            if (state.isFocused) {
                showPicker = true
                focusManager.clearFocus()
            }
        },
        isError = isError,
        supportingText = supportingText?.let { { Text(it) } },
        trailingIcon = {
            TextButton(onClick = { showPicker = true }) { Text("选择") }
        },
    )

    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = epochDay?.let { it * MILLIS_PER_DAY },
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.selectedDateMillis?.let { (it / MILLIS_PER_DAY).toInt() })
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                if (clearable) {
                    TextButton(onClick = { onChange(null); showPicker = false }) { Text("清空") }
                } else {
                    TextButton(onClick = { showPicker = false }) { Text("取消") }
                }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberDatePickerState(initialSelectedDateMillis: Long?) =
    androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = initialSelectedDateMillis,
    )

private const val MILLIS_PER_DAY = 86_400_000L
