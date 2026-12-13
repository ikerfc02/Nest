package com.cuentascasa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cuentascasa.app.R
import com.cuentascasa.app.ui.screens.ClosingsScreen
import com.cuentascasa.app.ui.screens.ForecastScreen
import com.cuentascasa.app.ui.screens.HomeScreen
import com.cuentascasa.app.ui.screens.RecurringEditScreen
import com.cuentascasa.app.ui.screens.RecurringScreen
import com.cuentascasa.app.ui.screens.SavingsScreen
import com.cuentascasa.app.ui.screens.SettingsScreen
import com.cuentascasa.app.ui.screens.TransactionEditScreen
import com.cuentascasa.app.ui.screens.TransactionsScreen
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Hairline

/** Navigation routes. Edit routes take an id; `0` means "create new". */
private object Routes {
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val RECURRING = "recurring"
    const val SAVINGS = "savings"
    const val FORECAST = "forecast"
    const val CLOSINGS = "closings"
    const val SETTINGS = "settings"
    const val TRANSACTION_EDIT = "transaction/{id}"
    const val RECURRING_EDIT = "recurring/{id}"
}

/** An entry of the bottom navigation bar. */
private data class TopLevelDestination(val route: String, val labelRes: Int, val icon: ImageVector)

private val topLevelDestinations = listOf(
    TopLevelDestination(Routes.HOME, R.string.nav_home, Icons.Default.Home),
    TopLevelDestination(Routes.TRANSACTIONS, R.string.nav_transactions, Icons.Default.Menu),
    TopLevelDestination(Routes.RECURRING, R.string.nav_recurring, Icons.Default.Refresh),
    TopLevelDestination(Routes.SAVINGS, R.string.nav_savings, Icons.Default.Favorite),
    TopLevelDestination(Routes.FORECAST, R.string.nav_forecast_short, Icons.Default.DateRange),
    TopLevelDestination(Routes.CLOSINGS, R.string.nav_closings, Icons.Default.CheckCircle),
)

/**
 * Root composable: bottom navigation, navigation graph and the snackbar
 * that reports export/import and budget alerts.
 */
@Composable
fun AppRoot(viewModel: MainViewModel, initialRoute: String? = null) {
    val navController = rememberNavController()
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(initialRoute) {
        if (!initialRoute.isNullOrBlank()) {
            navController.navigate(initialRoute) { launchSingleTop = true }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            val textRes = when (message) {
                UiMessage.EXPORT_OK -> R.string.msg_export_ok
                UiMessage.EXPORT_FAILED -> R.string.msg_export_failed
                UiMessage.IMPORT_OK -> R.string.msg_import_ok
                UiMessage.IMPORT_FAILED -> R.string.msg_import_failed
                UiMessage.BUDGET_NEAR -> R.string.msg_budget_near
                UiMessage.BUDGET_OVER -> R.string.msg_budget_over
            }
            snackbarHostState.showSnackbar(context.getString(textRes))
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (topLevelDestinations.any { it.route == currentRoute }) {
                Column(Modifier.background(AppColors.Surface).navigationBarsPadding()) {
                    Hairline()
                    Row(Modifier.fillMaxWidth()) {
                        topLevelDestinations.forEach { destination ->
                            val selected = currentRoute == destination.route
                            val tint = if (selected) AppColors.Purple else AppColors.Muted
                            Column(
                                Modifier.weight(1f).clickable {
                                    navController.navigate(destination.route) {
                                        popUpTo(Routes.HOME)
                                        launchSingleTop = true
                                    }
                                }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(destination.icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                                Text(
                                    stringResource(destination.labelRes),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Routes.HOME, modifier = Modifier.padding(padding)) {
            composable(Routes.HOME) {
                HomeScreen(
                    viewModel = viewModel,
                    onAddTransaction = { navController.navigate("transaction/0") },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenForecast = {
                        navController.navigate(Routes.FORECAST) {
                            popUpTo(Routes.HOME)
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Routes.TRANSACTIONS) {
                TransactionsScreen(
                    viewModel,
                    onAdd = { navController.navigate("transaction/0") },
                    onEdit = { navController.navigate("transaction/$it") },
                )
            }
            composable(Routes.RECURRING) {
                RecurringScreen(
                    viewModel,
                    onAdd = { navController.navigate("recurring/0") },
                    onEdit = { navController.navigate("recurring/$it") },
                )
            }
            composable(Routes.SAVINGS) { SavingsScreen(viewModel) }
            composable(Routes.FORECAST) { ForecastScreen(viewModel) }
            composable(Routes.CLOSINGS) { ClosingsScreen(viewModel) }
            composable(Routes.SETTINGS) { SettingsScreen(viewModel, onBack = { navController.popBackStack() }) }
            composable(
                Routes.TRANSACTION_EDIT,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                TransactionEditScreen(viewModel, id.takeIf { it != 0L }, onDone = { navController.popBackStack() })
            }
            composable(
                Routes.RECURRING_EDIT,
                arguments = listOf(navArgument("id") { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong("id") ?: 0L
                RecurringEditScreen(viewModel, id.takeIf { it != 0L }, onDone = { navController.popBackStack() })
            }
        }
    }
}
