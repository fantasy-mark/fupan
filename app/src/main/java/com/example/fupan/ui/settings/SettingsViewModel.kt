package com.example.fupan.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fupan.data.SettingsRepository
import com.example.fupan.domain.FeeRates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 费率以「万分之几 / 千分之几」的形式展示给用户，而不是 0.00025 这种小数 ——
 * 券商报价从来都是说「万 2.5」，让用户自己换算成小数必然出错。
 */
data class SettingsUiState(
    /** 佣金费率，单位「万分之」，如 2.5 表示万分之 2.5 */
    val commissionPerTenThousand: String = "",
    val commissionMin: String = "",
    /** 印花税率，单位「千分之」，如 0.5 表示千分之 0.5 */
    val stampDutyPerThousand: String = "",
    /** 过户费率，单位「万分之」 */
    val transferPerTenThousand: String = "",
    val loaded: Boolean = false,
    val savedHint: Boolean = false,
)

class SettingsViewModel(
    private val repository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { load(repository.currentFeeRates()) }
    }

    private fun load(r: FeeRates) {
        _uiState.value = SettingsUiState(
            commissionPerTenThousand = (r.commissionRate * 10_000).trim(),
            commissionMin = r.commissionMin.trim(),
            stampDutyPerThousand = (r.stampDutyRate * 1_000).trim(),
            transferPerTenThousand = (r.transferFeeRate * 10_000).trim(),
            loaded = true,
        )
    }

    fun onCommissionChange(v: String) = edit { it.copy(commissionPerTenThousand = v) }
    fun onCommissionMinChange(v: String) = edit { it.copy(commissionMin = v) }
    fun onStampDutyChange(v: String) = edit { it.copy(stampDutyPerThousand = v) }
    fun onTransferChange(v: String) = edit { it.copy(transferPerTenThousand = v) }

    private fun edit(t: (SettingsUiState) -> SettingsUiState) {
        _uiState.value = t(_uiState.value).copy(savedHint = false)
    }

    fun save() {
        val s = _uiState.value
        val rates = FeeRates(
            commissionRate = (s.commissionPerTenThousand.toDoubleOrNull() ?: 0.0) / 10_000,
            commissionMin = s.commissionMin.toDoubleOrNull() ?: 0.0,
            stampDutyRate = (s.stampDutyPerThousand.toDoubleOrNull() ?: 0.0) / 1_000,
            transferFeeRate = (s.transferPerTenThousand.toDoubleOrNull() ?: 0.0) / 10_000,
        )
        viewModelScope.launch {
            repository.updateFeeRates(rates)
            _uiState.value = _uiState.value.copy(savedHint = true)
        }
    }

    fun resetToDefault() {
        viewModelScope.launch {
            repository.resetFeeRates()
            load(FeeRates.DEFAULT)
            _uiState.value = _uiState.value.copy(savedHint = true)
        }
    }
}

private fun Double.trim(): String =
    if (this % 1.0 == 0.0) toLong().toString() else toString()
