package com.example

import com.example.data.database.CallDirection
import com.example.telephony.CallStateManager
import com.example.telephony.CallTransitionEvent
import com.example.telephony.RawTelephonyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateManagerTest {

    @Test
    fun `ringing then offhook then idle creates incoming session and ends cleanly`() {
        var clock = 1_000_000L
        var seq = 0
        val manager = CallStateManager(
            timeProvider = { clock },
            idGenerator = { "session_${++seq}" }
        )

        assertNull(manager.onTelephonyStateChanged(RawTelephonyState.RINGING))

        clock = 1_005_000L
        val started = manager.onTelephonyStateChanged(RawTelephonyState.OFFHOOK)
        assertTrue(started is CallTransitionEvent.CallStarted)
        val session = (started as CallTransitionEvent.CallStarted).session
        assertEquals(CallDirection.INCOMING, session.direction)
        assertEquals("session_1", session.id)

        // Duplicate OFFHOOK (e.g., call waiting) must NOT create a second session
        clock = 1_010_000L
        assertNull(manager.onTelephonyStateChanged(RawTelephonyState.OFFHOOK))

        clock = 1_065_000L
        val ended = manager.onTelephonyStateChanged(RawTelephonyState.IDLE)
        assertTrue(ended is CallTransitionEvent.CallEnded)
        val endedSession = (ended as CallTransitionEvent.CallEnded).session
        assertEquals("session_1", endedSession.id)
        assertEquals(60L, endedSession.durationSeconds)
        assertNull(manager.activeSession.value)
    }

    @Test
    fun `offhook without prior ringing records direction as UNKNOWN`() {
        var clock = 2_000_000L
        val manager = CallStateManager(timeProvider = { clock }, idGenerator = { "out_1" })

        val started = manager.onTelephonyStateChanged(RawTelephonyState.OFFHOOK)
        assertTrue(started is CallTransitionEvent.CallStarted)
        assertEquals(CallDirection.UNKNOWN, (started as CallTransitionEvent.CallStarted).session.direction)

        clock = 2_030_000L
        val ended = manager.onTelephonyStateChanged(RawTelephonyState.IDLE)
        assertTrue(ended is CallTransitionEvent.CallEnded)
        assertEquals(30L, (ended as CallTransitionEvent.CallEnded).session.durationSeconds)
    }

    @Test
    fun `ringing then idle without offhook emits MissedOrRejected`() {
        val manager = CallStateManager(timeProvider = { 5_000L }, idGenerator = { "miss_1" })
        assertNull(manager.onTelephonyStateChanged(RawTelephonyState.RINGING))
        val missed = manager.onTelephonyStateChanged(RawTelephonyState.IDLE)
        assertTrue(missed is CallTransitionEvent.MissedOrRejected)
        assertEquals("miss_1", (missed as CallTransitionEvent.MissedOrRejected).sessionId)
        assertNull(manager.activeSession.value)
    }
}
