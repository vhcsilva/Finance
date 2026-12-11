package app.financas.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.financas.ui.LocalSnackbar
import app.financas.ui.analytics.AnalyticsScreen
import app.financas.ui.cards.CardsHomeScreen
import app.financas.ui.edit.TransactionEditScreen
import app.financas.ui.home.HomeScreen
import app.financas.ui.importer.ImportScreen
import app.financas.ui.more.MoreScreen
import app.financas.ui.pluggy.PluggySettingsScreen
import app.financas.ui.pluggy.PluggySyncScreen
import app.financas.ui.receivable.ReceivableScreen
import app.financas.ui.registry.AccountsScreen
import app.financas.ui.registry.CardsScreen
import app.financas.ui.registry.CategoriesScreen
import app.financas.ui.registry.PeopleScreen
import app.financas.ui.registry.RecurringScreen
import app.financas.ui.reports.AnnualScreen
import app.financas.ui.theme.C
import app.financas.ui.transactions.TransactionsScreen

object Routes {
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val CARDS_TAB = "cards_tab"
    const val ANALYTICS = "analytics"
    const val MORE = "more"
    const val ANNUAL = "annual"
    const val RECEIVABLE = "receivable"
    const val IMPORT = "import"
    const val ACCOUNTS = "accounts"
    const val CARDS = "cards"
    const val RECURRING = "recurring"
    const val CATEGORIES = "categories"
    const val PEOPLE = "people"
    const val PLUGGY = "pluggy"
    const val PLUGGY_SYNC = "pluggy_sync"
    const val EDIT = "edit?mode={mode}&id={id}&recurringId={recurringId}"

    const val MODE_ACCOUNT = "account"
    const val MODE_INCOME = "income"
    const val MODE_CARD = "card"
    const val MODE_TRANSFER = "transfer"

    fun edit(mode: String = MODE_ACCOUNT, id: Long = -1L, recurringId: Long = -1L) =
        "edit?mode=$mode&id=$id&recurringId=$recurringId"

    /** Abre Lançamentos já filtrado em "sem categoria". */
    const val TRANSACTIONS_UNCATEGORIZED = "transactions?filter=uncategorized"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Início", Icons.Outlined.Home),
    Tab(Routes.TRANSACTIONS, "Lançamentos", Icons.Outlined.SwapVert),
    Tab(Routes.CARDS_TAB, "Cartões", Icons.Outlined.CreditCard),
    Tab(Routes.ANALYTICS, "Análises", Icons.Outlined.DonutLarge),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinancasNavHost() {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route?.substringBefore('?')
    val showBar = tabs.any { it.route == route }

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        Scaffold(
            containerColor = C.ground,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showBar) BottomBar(route, onTab = { nav.switchTab(it) }, onAdd = { nav.navigate(Routes.edit()) })
            },
        ) { padding ->
            val go: (String) -> Unit = { nav.navigate(it) }
            val back: () -> Unit = { nav.popBackStack() }
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier
                    .fillMaxSize()
                    .background(C.ground)
                    .padding(padding)
                    .consumeWindowInsets(padding),
            ) {
                composable(Routes.HOME) { HomeScreen(navigate = go) }
                composable(
                    "${Routes.TRANSACTIONS}?filter={filter}",
                    arguments = listOf(navArgument("filter") { type = NavType.StringType; defaultValue = "" }),
                ) { TransactionsScreen(navigate = go) }
                composable(Routes.CARDS_TAB) { CardsHomeScreen(navigate = go) }
                composable(Routes.ANALYTICS) { AnalyticsScreen(navigate = go) }
                composable(Routes.MORE) { MoreScreen(onBack = back, navigate = go) }
                composable(Routes.ANNUAL) { AnnualScreen(onBack = back) }
                composable(Routes.RECEIVABLE) { ReceivableScreen(onBack = back) }
                composable(Routes.IMPORT) { ImportScreen(onBack = back, navigate = go) }
                composable(Routes.ACCOUNTS) { AccountsScreen(onBack = back) }
                composable(Routes.CARDS) { CardsScreen(onBack = back) }
                composable(Routes.RECURRING) { RecurringScreen(onBack = back, navigate = go) }
                composable(Routes.CATEGORIES) { CategoriesScreen(onBack = back) }
                composable(Routes.PEOPLE) { PeopleScreen(onBack = back) }
                composable(Routes.PLUGGY) { PluggySettingsScreen(onBack = back, navigate = go) }
                composable(Routes.PLUGGY_SYNC) {
                    // Ao terminar, volta para uma aba principal sem empilhar a sincronização.
                    PluggySyncScreen(onBack = back, navigate = { route ->
                        if (route == Routes.HOME || route == Routes.CARDS_TAB) nav.switchTab(route) else nav.navigate(route)
                    })
                }
                composable(
                    Routes.EDIT,
                    arguments = listOf(
                        navArgument("mode") { type = NavType.StringType; defaultValue = Routes.MODE_ACCOUNT },
                        navArgument("id") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("recurringId") { type = NavType.LongType; defaultValue = -1L },
                    ),
                ) { TransactionEditScreen(onDone = back) }
            }
        }
    }
}

@Composable
private fun BottomBar(route: String?, onTab: (String) -> Unit, onAdd: () -> Unit) {
    Surface(color = C.surface) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = C.line)
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.take(2).forEach { TabItem(it, route == it.route, onTab) }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = onAdd,
                        shape = RoundedCornerShape(20.dp),
                        color = C.accent,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(56.dp)
                            .offset(y = (-8).dp)
                            .semantics { contentDescription = "Novo lançamento" },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Add, null, tint = C.onAccent, modifier = Modifier.size(28.dp))
                        }
                    }
                }
                tabs.drop(2).forEach { TabItem(it, route == it.route, onTab) }
            }
        }
    }
}

@Composable
private fun RowScope.TabItem(tab: Tab, selected: Boolean, onTab: (String) -> Unit) {
    val color = if (selected) C.accentText else C.muted
    Surface(
        onClick = { onTab(tab.route) },
        color = Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .weight(1f)
            .height(58.dp)
            .semantics { this.selected = selected },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Box(
                Modifier
                    .background(if (selected) C.accentSoft else Color.Transparent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(tab.icon, null, tint = color, modifier = Modifier.size(22.dp))
            }
            Text(tab.label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = color, maxLines = 1)
        }
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
