package com.example.fupan.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.example.fupan.domain.FeeRates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * 全局设置 —— 费率是设置而非业务数据，不值得为它建表（design D10）。
 *
 * 注意费率与单笔手续费的分工：
 *   费率存这里，会变；
 *   单笔手续费落在 trade.fee 列里，冻结在录入当时的费率上。
 * 若改为实时按当前费率推算，改一次费率就会静默改写全部历史盈亏 —— 不可接受。
 */
class SettingsRepository(private val context: Context) {

    private object Keys {
        val COMMISSION_RATE = doublePreferencesKey("commission_rate")
        val COMMISSION_MIN = doublePreferencesKey("commission_min")
        val STAMP_DUTY_RATE = doublePreferencesKey("stamp_duty_rate")
        val TRANSFER_FEE_RATE = doublePreferencesKey("transfer_fee_rate")
    }

    val feeRates: Flow<FeeRates> = context.settingsDataStore.data.map { prefs ->
        FeeRates(
            commissionRate = prefs[Keys.COMMISSION_RATE] ?: FeeRates.DEFAULT_COMMISSION_RATE,
            commissionMin = prefs[Keys.COMMISSION_MIN] ?: FeeRates.DEFAULT_COMMISSION_MIN,
            stampDutyRate = prefs[Keys.STAMP_DUTY_RATE] ?: FeeRates.DEFAULT_STAMP_DUTY_RATE,
            transferFeeRate = prefs[Keys.TRANSFER_FEE_RATE] ?: FeeRates.DEFAULT_TRANSFER_FEE_RATE,
        )
    }

    suspend fun currentFeeRates(): FeeRates = feeRates.first()

    suspend fun updateFeeRates(rates: FeeRates) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COMMISSION_RATE] = rates.commissionRate
            prefs[Keys.COMMISSION_MIN] = rates.commissionMin
            prefs[Keys.STAMP_DUTY_RATE] = rates.stampDutyRate
            prefs[Keys.TRANSFER_FEE_RATE] = rates.transferFeeRate
        }
    }

    suspend fun resetFeeRates() = updateFeeRates(FeeRates.DEFAULT)
}
