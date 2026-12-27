package com.openupdater.app.installer

import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface InstallCallbackEvent {
    val sessionId: Int

    data class PendingUserAction(
        override val sessionId: Int,
        val confirmIntent: Intent,
    ) : InstallCallbackEvent

    data class Success(
        override val sessionId: Int,
    ) : InstallCallbackEvent

    data class Failure(
        override val sessionId: Int,
        val status: Int,
        val message: String,
    ) : InstallCallbackEvent
}

object InstallEventBus {
    private val _events = MutableSharedFlow<InstallCallbackEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<InstallCallbackEvent> = _events.asSharedFlow()

    fun emit(event: InstallCallbackEvent) {
        _events.tryEmit(event)
    }
}
