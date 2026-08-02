package com.example.fupan.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fupan.FupanApp
import com.example.fupan.ui.daily.DailyReviewViewModel
import com.example.fupan.ui.home.HomeViewModel
import com.example.fupan.ui.settings.SettingsViewModel
import com.example.fupan.ui.stats.StatsViewModel
import com.example.fupan.ui.stock.StockSearchViewModel
import com.example.fupan.ui.trade.TradeDetailViewModel
import com.example.fupan.ui.trade.TradeEditViewModel

/**
 * ViewModel 工厂集中在这里，配合手写 DI 的 [AppContainer]。
 * 每个 ViewModel 一个 initializer，依赖从 Application 上挂着的容器里取。
 *
 * 带参数的做成函数：参数由 NavHost 从路由里读出后传入 ——
 * 导航参数本身就由 Navigation 在进程重建时恢复，不需要再过一遍 SavedStateHandle。
 */
object ViewModelFactories {

    private val CreationExtras.container: AppContainer
        get() = (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as FupanApp).container

    val stockSearch = viewModelFactory {
        initializer { StockSearchViewModel(container.stockRepository) }
    }

    val home = viewModelFactory {
        initializer {
            HomeViewModel(
                container.tradeRepository,
                container.dailyReviewRepository,
                container.imageRepository,
                container.backupManager,
            )
        }
    }

    val stats = viewModelFactory {
        initializer { StatsViewModel(container.tradeRepository) }
    }

    val settings = viewModelFactory {
        initializer { SettingsViewModel(container.settingsRepository) }
    }

    fun tradeEdit(tradeId: Long) = viewModelFactory {
        initializer {
            TradeEditViewModel(
                tradeRepository = container.tradeRepository,
                stockRepository = container.stockRepository,
                imageRepository = container.imageRepository,
                tradeId = tradeId,
            )
        }
    }

    fun tradeDetail(tradeId: Long) = viewModelFactory {
        initializer {
            TradeDetailViewModel(
                tradeRepository = container.tradeRepository,
                imageRepository = container.imageRepository,
                tradeId = tradeId,
            )
        }
    }

    fun dailyReview(date: Int) = viewModelFactory {
        initializer {
            DailyReviewViewModel(
                repository = container.dailyReviewRepository,
                imageRepository = container.imageRepository,
                date = date,
            )
        }
    }
}
