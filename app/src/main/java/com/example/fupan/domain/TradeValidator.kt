package com.example.fupan.domain

/** 交易表单的字段标识，用于把校验错误定位到具体输入框。 */
enum class TradeField {
    CODE, NAME, OPEN_DATE, OPEN_PRICE, QUANTITY,
    CLOSE_DATE, CLOSE_PRICE, RATING, FEE,
}

data class ValidationError(val field: TradeField, val message: String)

data class ValidationResult(val errors: List<ValidationError> = emptyList()) {
    val isValid: Boolean get() = errors.isEmpty()
    fun errorFor(field: TradeField): String? = errors.firstOrNull { it.field == field }?.message
}

/**
 * 交易回合的输入校验（spec trade-record）。
 *
 * 校验的是「用户填的原始值」而不是已构造好的 Trade，
 * 因为表单里这些值在通过校验之前根本没法组装成一个合法的 Trade。
 */
object TradeValidator {

    fun validate(
        code: String,
        name: String,
        openDate: Int?,
        openPrice: Double?,
        quantity: Int?,
        closeDate: Int? = null,
        closePrice: Double? = null,
        rating: Int? = null,
        fee: Double? = null,
    ): ValidationResult {
        val errors = mutableListOf<ValidationError>()

        if (code.isBlank()) {
            errors += ValidationError(TradeField.CODE, "请填写股票代码")
        }
        if (name.isBlank()) {
            errors += ValidationError(TradeField.NAME, "请填写股票名称")
        }
        if (openDate == null) {
            errors += ValidationError(TradeField.OPEN_DATE, "请选择开仓日期")
        }

        when {
            openPrice == null -> errors += ValidationError(TradeField.OPEN_PRICE, "请填写开仓价")
            openPrice <= 0.0 -> errors += ValidationError(TradeField.OPEN_PRICE, "价格必须为正数")
        }

        when {
            quantity == null -> errors += ValidationError(TradeField.QUANTITY, "请填写数量")
            quantity <= 0 -> errors += ValidationError(TradeField.QUANTITY, "数量必须为正整数")
        }

        if (closePrice != null && closePrice <= 0.0) {
            errors += ValidationError(TradeField.CLOSE_PRICE, "价格必须为正数")
        }

        // 平仓日期与平仓价必须同时有或同时无 —— 只填一半会让 closeDate 推导出的
        // 「已平仓」状态和缺失的 closePrice 打架，正是 design D2 要避免的那类矛盾。
        if (closeDate != null && closePrice == null) {
            errors += ValidationError(TradeField.CLOSE_PRICE, "填了平仓日期就必须填平仓价")
        }
        if (closePrice != null && closeDate == null) {
            errors += ValidationError(TradeField.CLOSE_DATE, "填了平仓价就必须填平仓日期")
        }

        if (openDate != null && closeDate != null && closeDate < openDate) {
            errors += ValidationError(TradeField.CLOSE_DATE, "平仓日期不得早于开仓日期")
        }

        if (rating != null && rating !in 1..5) {
            errors += ValidationError(TradeField.RATING, "评分范围为 1~5")
        }

        if (fee != null && fee < 0.0) {
            errors += ValidationError(TradeField.FEE, "手续费不能为负数")
        }

        return ValidationResult(errors)
    }
}
