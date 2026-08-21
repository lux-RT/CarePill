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
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.carepill.family.feature.home.HomeScreen
import com.carepill.family.feature.home.HomePermissionSettings
import com.carepill.family.feature.home.HomePermissionReason
import com.carepill.family.feature.home.HomeViewModel
import com.carepill.family.reminder.PermissionSnapshot
import com.carepill.family.feature.plan.PlanEditorScreen
import com.carepill.family.feature.plan.PlanEditorViewModel
import com.carepill.family.feature.records.RecordsScreen
import com.carepill.family.feature.records.RecordsViewModel
import com.carepill.family.feature.records.RepairTarget
import com.carepill.family.feature.records.repairTarget
import com.carepill.family.feature.settings.DeviceHelpScreen
import com.carepill.family.feature.settings.PermissionOnboardingHost
import com.carepill.family.feature.settings.SettingsScreen
import com.carepill.family.feature.settings.SettingsViewModel

@Composable
fun CarePillApp(container: AppContainer, startDestination: String? = null) {
    // Keep the container in the composition boundary so feature screens can consume it later.
    remember(container) { container }
    val context = LocalContext.current
    val navController = rememberNavController()
    val initialDestination = remember(context, startDestination) {
        startDestination ?: startDestinationFor(PermissionSnapshot.from(context)).route
    }
    CarePillNavHost(navController, container, initialDestination)
}

@Composable
private fun CarePillNavHost(navController: NavHostController, container: AppContainer, startDestination: String) {
    val context = LocalContext.current
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val bottomDestinations = remember {
        listOf(Destination.Home, Destination.Records, Destination.Settings)
    }
    val hideBottomBar = currentRoute?.startsWith("plan_editor") == true ||
        currentRoute == Destination.DeviceHelp.route || currentRoute == Destination.PermissionOnboarding.route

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
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Destination.Home.route) {
                val homeViewModel: HomeViewModel = viewModel(
                    key = "home",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                            HomeViewModel(
                                repository = container.repository,
                                coordinator = container.reminderCoordinator,
                                permissionSnapshotProvider = { PermissionSnapshot.from(context) },
                            ) as T
                    },
                )
                HomeScreen(
                    viewModel = homeViewModel,
                    onAddClick = { navController.navigate(Destination.PlanEditor().route) },
                    onEditClick = { planId -> navController.navigate(Destination.PlanEditor(planId).route) },
                    onPermissionSettings = { reason -> HomePermissionSettings.open(context, reason) },
                )
            }
            composable(Destination.Records.route) {
                val recordsViewModel: RecordsViewModel = viewModel(
                    key = "records",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                            RecordsViewModel(
                                repository = container.repository,
                                coordinator = container.reminderCoordinator,
                            ) as T
                    },
                )
                RecordsScreen(
                    viewModel = recordsViewModel,
                    onRepair = { reason ->
                        when (repairTarget(reason)) {
                            RepairTarget.NOTIFICATION_SETTINGS -> HomePermissionSettings.open(context, HomePermissionReason.NOTIFICATIONS)
                            RepairTarget.EXACT_ALARM_SETTINGS -> HomePermissionSettings.open(context, HomePermissionReason.EXACT_ALARMS)
                            RepairTarget.DEVICE_HELP -> navController.navigate(Destination.DeviceHelp.route)
                        }
                    },
                )
            }
            composable(Destination.Settings.route) {
                val settingsViewModel: SettingsViewModel = viewModel(
                    key = "settings",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                            SettingsViewModel(
                                repository = container.repository,
                                coordinator = container.reminderCoordinator,
                                backupManager = container.backupManager,
                                permissionSnapshotProvider = { PermissionSnapshot.from(context) },
                            ) as T
                    },
                )
                SettingsScreen(
                    viewModel = settingsViewModel,
                    onHelpClick = { navController.navigate(Destination.DeviceHelp.route) },
                    onPermissionSettings = { reason ->
                        HomePermissionSettings.open(context, reason)
                    },
                )
            }
            composable(Destination.PermissionOnboarding.route) {
                val onboardingViewModel: SettingsViewModel = viewModel(
                    key = "permission-onboarding",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                            SettingsViewModel(
                                repository = container.repository,
                                coordinator = container.reminderCoordinator,
                                permissionSnapshotProvider = { PermissionSnapshot.from(context) },
                            ) as T
                    },
                )
                PermissionOnboardingHost(
                    viewModel = onboardingViewModel,
                    onPermissionSettings = { reason -> HomePermissionSettings.open(context, reason) },
                    onCompleted = {
                        navController.navigate(Destination.Home.route) {
                            popUpTo(Destination.PermissionOnboarding.route) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Destination.DeviceHelp.route) {
                DeviceHelpScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = Destination.PlanEditor.routePattern,
                arguments = listOf(navArgument("planId") {
                    type = NavType.StringType
                    nullable = true
                }),
            ) {
                val planId = it.arguments?.getString("planId")?.toLongOrNull()
                val editorViewModel: PlanEditorViewModel = viewModel(
                    key = "plan-editor-${planId ?: "new"}",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                            PlanEditorViewModel(
                                repository = container.repository,
                                coordinator = container.reminderCoordinator,
                                planId = planId,
                            ) as T
                    },
                )
                PlanEditorScreen(editorViewModel) { navController.popBackStack() }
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
