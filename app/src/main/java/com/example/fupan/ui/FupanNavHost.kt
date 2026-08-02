package com.example.fupan.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.fupan.di.ViewModelFactories
import com.example.fupan.ui.daily.DailyReviewScreen
import com.example.fupan.ui.daily.DailyReviewViewModel
import com.example.fupan.ui.home.HomeScreen
import com.example.fupan.ui.home.HomeViewModel
import com.example.fupan.ui.settings.SettingsScreen
import com.example.fupan.ui.settings.SettingsViewModel
import com.example.fupan.ui.stats.StatsScreen
import com.example.fupan.ui.stats.StatsViewModel
import com.example.fupan.ui.trade.TradeDetailScreen
import com.example.fupan.ui.trade.TradeDetailViewModel
import com.example.fupan.ui.trade.TradeEditScreen
import com.example.fupan.ui.trade.TradeEditViewModel

object Routes {
    const val HOME = "home"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val TRADE_EDIT = "trade/edit"
    const val TRADE_DETAIL = "trade/detail"
    const val ARG_TRADE_ID = "tradeId"
    const val DAILY_REVIEW = "daily"
    const val ARG_DATE = "date"

    /** id 为 0 表示新建。 */
    fun tradeEdit(id: Long = 0L) = "$TRADE_EDIT/$id"

    fun tradeDetail(id: Long) = "$TRADE_DETAIL/$id"

    /** date 为 epochDay。 */
    fun dailyReview(date: Int) = "$DAILY_REVIEW/$date"
}

@Composable
fun FupanNavHost(navController: NavHostController = rememberNavController()) {
    NavHost(navController = navController, startDestination = Routes.HOME) {

        composable(Routes.HOME) {
            val vm: HomeViewModel = viewModel(factory = ViewModelFactories.home)
            HomeScreen(
                vm = vm,
                onAddTrade = { navController.navigate(Routes.tradeEdit()) },
                onOpenTrade = { navController.navigate(Routes.tradeDetail(it)) },
                onOpenStats = { navController.navigate(Routes.STATS) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenDailyReview = { navController.navigate(Routes.dailyReview(it)) },
            )
        }

        composable(
            route = "${Routes.DAILY_REVIEW}/{${Routes.ARG_DATE}}",
            arguments = listOf(
                navArgument(Routes.ARG_DATE) { type = NavType.IntType }
            ),
        ) { entry ->
            val date = entry.arguments?.getInt(Routes.ARG_DATE) ?: 0
            val vm: DailyReviewViewModel = viewModel(
                factory = ViewModelFactories.dailyReview(date),
            )
            DailyReviewScreen(vm = vm, onBack = { navController.popBackStack() })
        }

        composable(
            route = "${Routes.TRADE_EDIT}/{${Routes.ARG_TRADE_ID}}",
            arguments = listOf(
                navArgument(Routes.ARG_TRADE_ID) {
                    type = NavType.LongType
                    defaultValue = 0L
                }
            ),
        ) { entry ->
            val tradeId = entry.arguments?.getLong(Routes.ARG_TRADE_ID) ?: 0L
            val vm: TradeEditViewModel = viewModel(
                factory = ViewModelFactories.tradeEdit(tradeId),
            )
            TradeEditScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onDeleted = { navController.popBackStack() },
            )
        }

        composable(
            route = "${Routes.TRADE_DETAIL}/{${Routes.ARG_TRADE_ID}}",
            arguments = listOf(
                navArgument(Routes.ARG_TRADE_ID) { type = NavType.LongType }
            ),
        ) { entry ->
            val tradeId = entry.arguments?.getLong(Routes.ARG_TRADE_ID) ?: 0L
            val vm: TradeDetailViewModel = viewModel(
                factory = ViewModelFactories.tradeDetail(tradeId),
            )
            TradeDetailScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.tradeEdit(tradeId)) },
                onDeleted = { navController.popBackStack() },
            )
        }

        composable(Routes.STATS) {
            val vm: StatsViewModel = viewModel(factory = ViewModelFactories.stats)
            StatsScreen(vm = vm, onBack = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            val vm: SettingsViewModel = viewModel(factory = ViewModelFactories.settings)
            SettingsScreen(vm = vm, onBack = { navController.popBackStack() })
        }
    }
}
