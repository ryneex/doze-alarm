package com.dozealarm.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MonitorPhase {
    PAUSED,
    OUTSIDE_NIGHT_WINDOW,
    WATCHING_SCREEN_ON,
    GRACE_PERIOD,
    WAITING_SCREEN_OFF_CONFIRM,
    ALARM_SCHEDULED
}

data class MonitorStatus(
    val phase: MonitorPhase = MonitorPhase.PAUSED,
    val headline: String = "Paused",
    val detail: String = "Turn on monitoring to watch your night window",
    val lastActivityEpochMillis: Long? = null,
    val triggerAtEpochMillis: Long? = null
)

object MonitorStatusHolder {
    private val _status = MutableStateFlow(MonitorStatus())
    val status: StateFlow<MonitorStatus> = _status.asStateFlow()

    fun update(newStatus: MonitorStatus) {
        _status.value = newStatus
    }
}
