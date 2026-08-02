package com.example.fupan.ui.common

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 展示层格式化。
 *
 * 金额一律带符号（+2,340 / −1,120）—— 复盘时一眼要能分清赚亏，
 * 让用户去数负号是不可接受的。
 */
object Formatters {

    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val DATE_SHORT = DateTimeFormatter.ofPattern("M月d日")
    private val WEEKDAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 带正负号的金额，如 +2,340.00 / −1,120.50 */
    fun signedMoney(value: Double): String {
        val sign = if (value > 0) "+" else if (value < 0) "−" else ""
        return sign + String.format(Locale.US, "%,.2f", abs(value))
    }

    /** 无符号金额，用于成本、手续费等本来就没有方向的数字 */
    fun money(value: Double): String = String.format(Locale.US, "%,.2f", value)

    /** 价格保留两位，如 117.50 */
    fun price(value: Double): String = String.format(Locale.US, "%.2f", value)

    /** 带正负号的百分比，入参 0.082 -> +8.20% */
    fun signedPercent(ratio: Double): String {
        val sign = if (ratio > 0) "+" else if (ratio < 0) "−" else ""
        return sign + String.format(Locale.US, "%.2f%%", abs(ratio) * 100)
    }

    /** 无符号百分比，入参 0.45 -> 45.0% */
    fun percent(ratio: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f%%", ratio * 100)

    /** 比率，如盈亏比 2.50 */
    fun ratio(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun date(epochDay: Int): String = LocalDate.ofEpochDay(epochDay.toLong()).format(DATE)

    /** epoch millis → yyyy-MM-dd HH:mm。备份时间用秒级精度方便辨认。 */
    fun dateTime(epochMillis: Long): String =
        java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))

    fun dateShort(epochDay: Int): String =
        LocalDate.ofEpochDay(epochDay.toLong()).format(DATE_SHORT)

    fun weekday(epochDay: Int): String =
        WEEKDAYS[LocalDate.ofEpochDay(epochDay.toLong()).dayOfWeek.value - 1]

    /** 「7月31日 周五」 */
    fun dateWithWeekday(epochDay: Int): String = "${dateShort(epochDay)} ${weekday(epochDay)}"

    fun holdDays(days: Int): String = "${days}天"
}
