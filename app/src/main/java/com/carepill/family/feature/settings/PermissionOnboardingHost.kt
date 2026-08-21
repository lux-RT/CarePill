package com.carepill.family.feature.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carepill.family.feature.home.HomePermissionReason

@Composable
fun PermissionOnboardingHost(
    viewModel: SettingsViewModel,
    onPermissionSettings: (HomePermissionReason) -> Unit,
    onCompleted: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshPermissions()
    }
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                SettingsEffect.RequestNotificationPermission -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onPermissionSettings(HomePermissionReason.NOTIFICATIONS)
                }
                is SettingsEffect.OpenPermissionSettings -> onPermissionSettings(
                    when (effect.step) {
                        PermissionStep.EXACT_ALARMS -> HomePermissionReason.EXACT_ALARMS
                        PermissionStep.FULL_SCREEN -> HomePermissionReason.FULL_SCREEN
                        else -> HomePermissionReason.NOTIFICATIONS
                    },
                )
                SettingsEffect.ArchiveCompleted -> Unit
            }
        }
    }
    LaunchedEffect(state.nextStep) {
        if (state.nextStep == PermissionStep.COMPLETE) onCompleted()
    }
    PermissionOnboardingScreen(state = state, onAction = viewModel::onPermissionAction, modifier = modifier)
}
