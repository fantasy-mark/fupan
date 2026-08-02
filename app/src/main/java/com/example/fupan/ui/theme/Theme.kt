package com.example.fupan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

private val DarkColors = darkColorScheme(
    primary = Navy80,
    secondary = NavyGrey80,
    tertiary = Amber80,
)

private val LightColors = lightColorScheme(
    primary = Navy40,
    secondary = NavyGrey40,
    tertiary = Amber40,
)

/**
 * 刻意不启用 Material You 动态取色：盈亏红绿是本应用的核心语义色，
 * 跟随壁纸变化的主色会削弱它们的辨识度。
 */
@Composable
fun FupanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}

/** 按盈亏取色：正数红、负数绿、零灰（A 股习惯）。 */
@Composable
@ReadOnlyComposable
fun pnlColor(value: Double): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return when {
        value > 0 -> if (dark) ProfitRedDark else ProfitRed
        value < 0 -> if (dark) LossGreenDark else LossGreen
        else -> FlatGrey
    }
}

private fun Color.luminance(): Float = 0.299f * red + 0.587f * green + 0.114f * blue
