package com.example.telephony

import com.example.data.database.CallDirection

enum class RawTelephonyState {
    IDLE,
    RINGING,
    OFFHOOK
}

data class CallSession(
    val id: String,
    val startTime: Long,
    val endTime: Long? = null,
    val direction: CallDirection = CallDirection.UNKNOWN,
    val state: RawTelephonyState = RawTelephonyState.OFFHOOK
) {
    val isActive: Boolean
        get() = endTime == null && state == RawTelephonyState.OFFHOOK

    val durationSeconds: Long
        get() {
            val end = endTime ?: System.currentTimeMillis()
            return ((end - startTime) / 1000L).coerceAtLeast(0L)
        }
}

sealed class CallTransitionEvent {
    data class CallStarted(val session: CallSession) : CallTransitionEvent()
    data class CallEnded(val session: CallSession) : CallTransitionEvent()
    data class MissedOrRejected(
        val sessionId: String,
        val timestamp: Long
    ) : CallTransitionEvent()
}
