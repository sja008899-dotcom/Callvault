package com.example.telephony

import com.example.data.database.CallDirection
import com.example.utils.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Deterministic call state machine using TelephonyCallback states (IDLE, RINGING, OFFHOOK).
 *
 * Rules:
 * - RINGING -> OFFHOOK => INCOMING
 * - IDLE -> OFFHOOK (without prior RINGING) => UNKNOWN (OUTGOING_OR_UNKNOWN)
 * - RINGING -> IDLE (without OFFHOOK) => Missed or rejected (no recording created)
 * - Duplicate OFFHOOK (call waiting) keeps the same active CallSession.
 */
class CallStateManager(
    private val timeProvider: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "call_${UUID.randomUUID()}" }
) {
    private var lastState: RawTelephonyState = RawTelephonyState.IDLE
    private var sawRingingBeforeOffhook: Boolean = false

    private val _currentState = MutableStateFlow(RawTelephonyState.IDLE)
    val currentState: StateFlow<RawTelephonyState> = _currentState.asStateFlow()

    private val _activeSession = MutableStateFlow<CallSession?>(null)
    val activeSession: StateFlow<CallSession?> = _activeSession.asStateFlow()

    @Synchronized
    fun onTelephonyStateChanged(newState: RawTelephonyState): CallTransitionEvent? {
        val now = timeProvider()
        _currentState.value = newState

        if (newState == lastState) {
            // Duplicate state event (e.g., repeated OFFHOOK during call waiting) -> no duplicate session.
            return null
        }

        val event: CallTransitionEvent? = when (newState) {
            RawTelephonyState.RINGING -> {
                if (_activeSession.value == null) {
                    sawRingingBeforeOffhook = true
                }
                Logger.i("CallStateManager", "State -> RINGING")
                null
            }

            RawTelephonyState.OFFHOOK -> {
                val existing = _activeSession.value
                if (existing != null) {
                    // Call waiting / second line while already OFFHOOK -> keep single session.
                    Logger.i("CallStateManager", "OFFHOOK while session active; keeping session ${existing.id}")
                    null
                } else {
                    val direction = if (sawRingingBeforeOffhook) {
                        CallDirection.INCOMING
                    } else {
                        CallDirection.UNKNOWN
                    }
                    sawRingingBeforeOffhook = false
                    val session = CallSession(
                        id = idGenerator(),
                        startTime = now,
                        endTime = null,
                        direction = direction,
                        state = RawTelephonyState.OFFHOOK
                    )
                    _activeSession.value = session
                    Logger.i("CallStateManager", "Session started: ${session.id} direction=$direction")
                    CallTransitionEvent.CallStarted(session)
                }
            }

            RawTelephonyState.IDLE -> {
                val active = _activeSession.value
                if (active != null) {
                    val ended = active.copy(
                        endTime = now,
                        state = RawTelephonyState.IDLE
                    )
                    _activeSession.value = null
                    sawRingingBeforeOffhook = false
                    Logger.i("CallStateManager", "Session ended: ${ended.id} duration=${ended.durationSeconds}s")
                    CallTransitionEvent.CallEnded(ended)
                } else if (sawRingingBeforeOffhook) {
                    sawRingingBeforeOffhook = false
                    val missedId = idGenerator()
                    Logger.i("CallStateManager", "Missed or rejected call detected: $missedId")
                    CallTransitionEvent.MissedOrRejected(missedId, now)
                } else {
                    sawRingingBeforeOffhook = false
                    null
                }
            }
        }

        lastState = newState
        return event
    }

    @Synchronized
    fun reset() {
        lastState = RawTelephonyState.IDLE
        sawRingingBeforeOffhook = false
        _currentState.value = RawTelephonyState.IDLE
        _activeSession.value = null
    }
}
