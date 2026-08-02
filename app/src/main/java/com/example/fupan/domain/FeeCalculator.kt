package com.example.fupan.domain

import kotlin.math.max

/**
 * 手续费费率。默认值按 A 股现行规则预置（spec trade-statistics）。
 *
 * 各项口径：
 *   佣金     双向收取，按成交额比例，但有最低收费（多数券商 5 元）
 *   印花税   仅卖出单向，2023-08-28 起为 0.05%
 *   过户费   双向收取，沪深两市均为成交额的 0.001%
 *
 * 这些是**用户可改**的：不同券商佣金差异很大，短线交易者对此极其敏感。
 */
data class FeeRates(
    /** 佣金费率，默认万分之 2.5 */
    val commissionRate: Double = DEFAULT_COMMISSION_RATE,
    /** 佣金最低收费，默认 5 元 */
    val commissionMin: Double = DEFAULT_COMMISSION_MIN,
    /** 印花税率（仅卖出），默认千分之 0.5 */
    val stampDutyRate: Double = DEFAULT_STAMP_DUTY_RATE,
    /** 过户费率（双向），默认万分之 0.1 */
    val transferFeeRate: Double = DEFAULT_TRANSFER_FEE_RATE,
) {
    companion object {
        const val DEFAULT_COMMISSION_RATE = 0.00025
        const val DEFAULT_COMMISSION_MIN = 5.0
        const val DEFAULT_STAMP_DUTY_RATE = 0.0005
        const val DEFAULT_TRANSFER_FEE_RATE = 0.00001

        val DEFAULT = FeeRates()
    }
}

object FeeCalculator {

    /** 买入一侧的费用：佣金（有最低收费）+ 过户费。 */
    fun buyFee(amount: Double, rates: FeeRates): Double {
        if (amount <= 0.0) return 0.0
        val commission = max(amount * rates.commissionRate, rates.commissionMin)
        val transfer = amount * rates.transferFeeRate
        return commission + transfer
    }

    /** 卖出一侧的费用：佣金 + 过户费 + 印花税。 */
    fun sellFee(amount: Double, rates: FeeRates): Double {
        if (amount <= 0.0) return 0.0
        val commission = max(amount * rates.commissionRate, rates.commissionMin)
        val transfer = amount * rates.transferFeeRate
        val stamp = amount * rates.stampDutyRate
        return commission + transfer + stamp
    }

    /**
     * 一个交易回合的总费用。
     *
     * 持仓中（[closePrice] 为 null）只算买入一侧 —— 卖出费用要等真卖了才存在，
     * 提前计入会让持仓成本虚高。
     */
    fun roundTripFee(
        openPrice: Double,
        quantity: Int,
        closePrice: Double?,
        rates: FeeRates,
    ): Double {
        val buyAmount = openPrice * quantity
        val buy = buyFee(buyAmount, rates)
        val sell = closePrice?.let { sellFee(it * quantity, rates) } ?: 0.0
        return buy + sell
    }
}
