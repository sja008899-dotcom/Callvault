package com.example

import com.example.data.database.CallDirection
import com.example.storage.FileNameGenerator
import com.example.storage.RecordingImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class FileNameGeneratorAndParserTest {

    @Test
    fun `generated filename follows expected pattern without phone number`() {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(2026, Calendar.DECEMBER, 6, 13, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val name = FileNameGenerator.generate(
            timestampMillis = cal.timeInMillis,
            direction = CallDirection.INCOMING,
            sequence = 1,
            extension = "m4a"
        )
        assertEquals("2026-12-06_13-05-00_INCOMING_001.m4a", name)
        assertFalse(name.contains("+98"))
    }

    @Test
    fun `parseSamsungFileName extracts contact label or phone best effort`() {
        val withName = RecordingImporter.parseSamsungFileName("Call recording Ali Rezaei_261206_130500.m4a")
        assertEquals("Ali Rezaei", withName.contactOrLabel)
        assertNull(withName.phoneNumber)

        val withNumber = RecordingImporter.parseSamsungFileName("Call recording +989121234567_20261206_130500.m4a")
        assertEquals("+989121234567", withNumber.phoneNumber)
    }
}
