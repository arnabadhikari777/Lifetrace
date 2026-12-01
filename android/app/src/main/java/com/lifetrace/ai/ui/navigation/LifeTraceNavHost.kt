package com.lifetrace.ai.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lifetrace.ai.ui.screens.ai.AiAssistantScreen
import com.lifetrace.ai.ui.screens.analytics.AnalyticsScreen
import com.lifetrace.ai.ui.screens.history.HistoryScreen
import com.lifetrace.ai.ui.screens.home.HomeScreen
import com.lifetrace.ai.ui.screens.live.LiveLocationScreen
import com.lifetrace.ai.ui.screens.places.PlacesScreen
import com.lifetrace.ai.ui.screens.settings.SettingsScreen

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home : Screen("home", "Home", Icons.Default.Home)
    data object Live : Screen("live", "Live", Icons.Default.LocationOn)
    data object History : Screen("history", "History", Icons.Default.History)
    data object Places : Screen("places", "Places", Icons.Default.Place)
    data object Analytics : Screen("analytics", "Stats", Icons.Default.Analytics)
    data object Ai : Screen("ai", "AI", Icons.Default.SmartToy)
    data object Settings : Screen("settings", "Settings", Icons.Default.Settings)
}

val bottomScreens = listOf(
    Screen.Home, Screen.Live, Screen.History, Screen.Places, Screen.Ai, Screen.Settings
)

@Composable
fun LifeTraceNavHost() {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomScreens.forEach { screen ->
                    NavigationBarItem(
                        selected = currentRoute == screen.route,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Home.route) { HomeScreen() }
            composable(Screen.Live.route) { LiveLocationScreen() }
            composable(Screen.History.route) { HistoryScreen() }
            composable(Screen.Places.route) { PlacesScreen() }
            composable(Screen.Analytics.route) { AnalyticsScreen() }
            composable(Screen.Ai.route) { AiAssistantScreen() }
            composable(Screen.Settings.route) { SettingsScreen() }
        }
    }
}
