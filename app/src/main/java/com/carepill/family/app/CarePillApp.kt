package com.carepill.family.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

@Composable
fun CarePillApp(container: AppContainer) {
    // Keep the container in the composition boundary so feature screens can consume it later.
    remember(container) { container }
    val navController = rememberNavController()
    CarePillNavHost(navController)
}

@Composable
private fun CarePillNavHost(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val bottomDestinations = remember {
        listOf(Destination.Home, Destination.Records, Destination.Settings)
    }
    val hideBottomBar = currentRoute?.startsWith("plan_editor") == true

    Scaffold(
        bottomBar = {
            if (!hideBottomBar) {
                NavigationBar {
                    bottomDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = currentRoute == destination.route,
                            onClick = {
                                navController.navigate(destination.route) {
                                    launchSingleTop = true
                                    restoreState = true
                                    popUpTo(Destination.Home.route) { saveState = true }
                                }
                            },
                            icon = {
                                Text(
                                    text = destination.label.take(1),
                                    modifier = Modifier.semantics {
                                        contentDescription = destination.label
                                    },
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Destination.Home.route) {
                PlaceholderScreen("首页")
            }
            composable(Destination.Records.route) {
                PlaceholderScreen("服药记录")
            }
            composable(Destination.Settings.route) {
                PlaceholderScreen("提醒权限")
            }
            composable(
                route = Destination.PlanEditor.routePattern,
                arguments = listOf(navArgument("planId") {
                    type = NavType.StringType
                    nullable = true
                }),
            ) {
                PlaceholderScreen("编辑用药计划")
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(heading: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Top,
    ) {
        Text(heading)
    }
}
