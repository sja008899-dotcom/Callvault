package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AudioSourceLabel
import com.example.data.database.CallDatabase
import com.example.data.database.CallDirection
import com.example.data.database.CallEntity
import com.example.data.database.RecordingStatus
import com.example.data.repository.CallRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CallVaultDatabaseRobolectricTest {

    private lateinit var db: CallDatabase
    private lateinit var repo: CallRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, CallDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = CallRepository(db.callDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `inserted call defaults twoWayVerified false and updates only explicitly`() = runTest {
        val id = repo.upsertCall(
            CallEntity(
                sessionId = "s_100",
                direction = CallDirection.INCOMING,
                startTime = 1_000_000L,
                audioSource = AudioSourceLabel.SYSTEM_IMPORTED,
                recordingStatus = RecordingStatus.IMPORTED
            )
        )
        val loaded = repo.getCallById(id)
        assertNotNull(loaded)
        assertFalse(loaded!!.isTwoWayVerified)

        repo.setTwoWayVerified(id, true)
        val verified = repo.getCallById(id)
        assertTrue(verified!!.isTwoWayVerified)
        assertTrue(verified.userConfirmedTwoWay)
    }

    @Test
    fun `findNearestUnmatchedCall matches call within window and dedupe tracks imported files`() = runTest {
        val id = repo.upsertCall(
            CallEntity(
                sessionId = "s_match",
                direction = CallDirection.INCOMING,
                startTime = 5_000_000L,
                audioSource = AudioSourceLabel.NONE,
                recordingStatus = RecordingStatus.RECORDING_ACTIVE
            )
        )
        val matched = repo.findNearestUnmatchedCall(targetTime = 5_030_000L)
        assertNotNull(matched)
        assertEquals(id, matched!!.id)

        assertFalse(repo.isFileAlreadyImported("Call.m4a", 1234L, 5_030_000L))
        repo.markFileImported("Call.m4a", 1234L, 5_030_000L, id)
        assertTrue(repo.isFileAlreadyImported("Call.m4a", 1234L, 5_030_000L))
    }
}
