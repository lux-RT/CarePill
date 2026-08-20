package com.carepill.family.reminder

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import com.carepill.family.app.CarePillApplication
import com.carepill.family.ui.theme.CarePillTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ReminderActivity : ComponentActivity() {
    private var finishRequested = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val eventId = intent.getLongExtra(ReminderPendingIntents.EXTRA_EVENT_ID, NO_EVENT_ID)
        val application = application as? CarePillApplication
        if (eventId == NO_EVENT_ID || eventId <= 0L || application == null) {
            finish()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            addLegacyLockScreenFlags()
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val viewModel = ViewModelProvider(
            this,
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    ReminderViewModel(
                        repository = application.container.repository,
                        coordinator = application.container.reminderCoordinator,
                        eventId = eventId,
                        stopPresentation = ReminderPresentationStopper { id ->
                            ReminderService.stop(this@ReminderActivity, id)
                        },
                    ) as T
            },
        )[ReminderViewModel::class.java]
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.state
                        .map { it.isFinished }
                        .distinctUntilChanged()
                        .collect { if (it) finishOnce() }
                }
                launch {
                    ReminderPresentationSignals.observeClose(eventId).collect {
                        ReminderPresentationSignals.acknowledge(eventId)
                        finishOnce()
                    }
                }
            }
        }

        setContent {
            CarePillTheme {
                val state = viewModel.state.collectAsStateWithLifecycle()
                ReminderScreen(
                    state = state.value,
                    onTake = viewModel::take,
                    onSnooze = viewModel::snooze,
                )
            }
        }
    }

    private fun finishOnce() {
        if (finishRequested) return
        finishRequested = true
        finish()
    }

    @Suppress("DEPRECATION")
    private fun addLegacyLockScreenFlags() {
        window.addFlags(
            android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
        )
    }

    private companion object {
        const val NO_EVENT_ID = -1L
    }
}
