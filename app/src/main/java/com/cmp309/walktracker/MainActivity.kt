package com.cmp309.walktracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cmp309.walktracker.theme.WalkingTrackerTheme
import com.google.firebase.auth.FirebaseAuth


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            // Theme initialization
            val themeViewModel: ThemeViewModel = viewModel()

            val themeMode by themeViewModel.themeMode.collectAsState()

            // Determine color theme based on user preference and settings
            val isDarkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            WalkingTrackerTheme(darkTheme = isDarkTheme) {
                val navController = rememberNavController()

                // Authentication Routing
                val startScreen = if (FirebaseAuth.getInstance().currentUser != null) {
                    "tracker"
                } else {
                    "auth"
                }

                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = navBackStackEntry?.destination?.route

                val historyViewModel: HistoryViewModel = viewModel()

                Scaffold(
                    bottomBar = {
                        // Hide the bottom navigation bar on fullscreen screens like Auth and the Map Preview
                        if (currentRoute != "auth" && currentRoute != "route_preview") {
                            BottomNavigationBar(navController = navController)
                        }
                    }
                ) { innerPadding ->

                    //Navigation
                    NavHost(
                        navController = navController,
                        startDestination = startScreen,
                        modifier = Modifier.padding(innerPadding) // Ensures content isn't hidden under the nav bar
                    ) {

                        composable("auth") {
                            AuthScreen(
                                onAuthSuccess = {
                                    // On successful login, navigate to the tracker screen.
                                    navController.navigate("tracker") {
                                        popUpTo("auth") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable("tracker") { TrackerScreen() }

                        composable("history") {
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onShowRouteClick = { selectedWalk ->
                                    // Pass the selected walk to a shared ViewModel state before navigating
                                    historyViewModel.selectedWalk = selectedWalk
                                    navController.navigate("route_preview")
                                }
                            )
                        }

                        composable("account") {
                            AccountScreen(
                                currentTheme = themeMode,
                                onThemeChange = { newTheme ->
                                    themeViewModel.setTheme(newTheme)
                                },
                                onLogout = {
                                    // On logout, navigate to auth
                                    navController.navigate("auth") {
                                        popUpTo("tracker") { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable("route_preview") {
                            val currentWalk = historyViewModel.selectedWalk
                            if (currentWalk != null) {
                                RoutePreviewScreen(
                                    walk = currentWalk,
                                    onBack = { navController.popBackStack() }
                                )
                            } else {
                                // Uf the walk data is null, bounce back
                                navController.popBackStack()
                            }
                        }
                    }
                }
            }
        }
    }
}

//Bottom navigation bar
@Composable
fun BottomNavigationBar(navController: NavHostController) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    NavigationBar {
        val itemColors = NavigationBarItemDefaults.colors(
            selectedTextColor = MaterialTheme.colorScheme.primary,
            selectedIconColor = MaterialTheme.colorScheme.primary
        )

        NavigationBarItem(
            icon = { Icon(Icons.Default.LocationOn, contentDescription = stringResource(R.string.nav_tracker)) },
            label = { Text(stringResource(R.string.nav_tracker)) },
            selected = currentRoute == "tracker",
            onClick = { navController.navigate("tracker") },
            colors = itemColors
        )
        NavigationBarItem(
            icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.nav_history)) },
            label = { Text(stringResource(R.string.nav_history)) },
            selected = currentRoute == "history",
            onClick = { navController.navigate("history") },
            colors = itemColors
        )
        NavigationBarItem(
            icon = { Icon(Icons.Default.Person, contentDescription = stringResource(R.string.nav_account)) },
            label = { Text(stringResource(R.string.nav_account)) },
            selected = currentRoute == "account",
            onClick = { navController.navigate("account") },
            colors = itemColors
        )
    }
}