package com.carepill.family.reminder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carepill.family.core.model.DoseEvent
import com.carepill.family.core.model.DoseStatus
import com.carepill.family.core.schedule.DoseAction
import com.carepill.family.data.CarePillRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

data class ReminderUiState(
    val event: DoseEvent? = null,
    val isLoading: Boolean = true,
    val isMissing: Boolean = false,
    val isTerminal: Boolean = false,
    val actionInProgress: Boolean = false,
    val stopPresentation: Boolean = false,
    val isFinished: Boolean = false,
    val errorMessage: String? = null,
)

sealed interface ReminderUiEffect {
    data object Finish : ReminderUiEffect
}

fun interface ReminderPresentationStopper {
    fun stop(eventId: Long)
}

class ReminderViewModel(
    private val repository: CarePillRepository,
    private val coordinator: ReminderCoordinator,
    private val eventId: Long,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneId: ZoneId = clock.zone,
    private val timeoutMillis: Long = FULL_SCREEN_TIMEOUT_MILLIS,
    private val stopPresentation: ReminderPresentationStopper = ReminderPresentationStopper { },
) : ViewModel() {
    private val _state = MutableStateFlow(ReminderUiState())
    val state: StateFlow<ReminderUiState> = _state.asStateFlow()
    private val effectChannel = Channel<ReminderUiEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()
    private var finished = false

    init {
        viewModelScope.launch { loadEvent() }
        viewModelScope.launch {
            delay(timeoutMillis)
            finish()
        }
    }

    fun take() = submit(DoseAction.Take)

    fun snooze(minutes: Int) = submit(DoseAction.Snooze(minutes))

    private suspend fun loadEvent() {
        try {
            val event = repository.event(eventId)
            if (event == null) {
                _state.update { it.copy(isLoading = false, isMissing = true) }
                finish()
            } else {
                val terminal = event.status in TERMINAL_STATUSES
                _state.update { it.copy(event = event, isLoading = false, isTerminal = terminal) }
                if (terminal) finish()
            }
        } catch (error: Throwable) {
            _state.update {
                it.copy(isLoading = false, isMissing = true, errorMessage = error.message ?: "加载提醒失败")
            }
            finish()
        }
    }

    private fun submit(action: DoseAction) {
        val current = _state.value
        val event = current.event ?: return
        if (current.isLoading || current.isMissing || current.isTerminal || current.actionInProgress || current.isFinished) return

        _state.update { it.copy(actionInProgress = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                when (val result = coordinator.apply(event.id, action, Instant.now(clock), zoneId)) {
                    is ApplyResult.Applied -> if (ReminderPresentationPolicy.shouldStopFor(action, result)) {
                        stopPresentation.stop(event.id)
                        _state.update { it.copy(actionInProgress = false, stopPresentation = true) }
                        finish()
                    } else {
                        _state.update { it.copy(actionInProgress = false) }
                    }
                    is ApplyResult.Ignored -> {
                        _state.update { it.copy(actionInProgress = false) }
                        if (result.event.status in TERMINAL_STATUSES) finish()
                    }
                    ApplyResult.Missing -> {
                        _state.update { it.copy(actionInProgress = false, isMissing = true) }
                        finish()
                    }
                }
            } catch (error: Throwable) {
                _state.update {
                    it.copy(actionInProgress = false, errorMessage = error.message ?: "操作失败")
                }
            }
        }
    }

    private fun finish() {
        if (finished) return
        finished = true
        _state.update { it.copy(isFinished = true) }
        effectChannel.trySend(ReminderUiEffect.Finish)
    }

    private companion object {
        const val FULL_SCREEN_TIMEOUT_MILLIS = 2 * 60 * 1_000L
        val TERMINAL_STATUSES = setOf(
            DoseStatus.TAKEN,
            DoseStatus.MISSED,
            DoseStatus.MANUALLY_RECORDED,
            DoseStatus.PAUSED_TODAY,
            DoseStatus.UNABLE_TO_NOTIFY,
        )
    }
}
