package com.dannylombardo.gpstracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class CrashLogTest {

    @Test
    fun namesCarryTheCrashTime() {
        assertEquals("crash-1796755620000.txt", CrashLog.fileName(1_796_755_620_000))
        assertEquals(1_796_755_620_000, CrashLog.timeOf("crash-1796755620000.txt"))
        assertNull(CrashLog.timeOf("notes.txt"))
        assertNull(CrashLog.timeOf("crash-soon.txt"))
    }

    @Test
    fun keepsTheNewestFive() {
        val names = (1L..7L).map { CrashLog.fileName(it * 1000) }.shuffled()
        val gone = CrashLog.toDelete(names)
        assertEquals(setOf(CrashLog.fileName(1000), CrashLog.fileName(2000)), gone.toSet())
    }

    @Test
    fun nothingToTrimAtOrUnderTheLimit() {
        assertEquals(emptyList<String>(), CrashLog.toDelete((1L..5L).map { CrashLog.fileName(it) }))
        assertEquals(emptyList<String>(), CrashLog.toDelete(emptyList()))
    }

    @Test
    fun trimmingLeavesOtherFilesAlone() {
        val names = listOf("readme.txt") + (1L..6L).map { CrashLog.fileName(it) }
        assertEquals(listOf(CrashLog.fileName(1)), CrashLog.toDelete(names))
    }

    @Test
    fun ordersByTimeNotByName() {
        // "crash-900" sorts after "crash-1000" as text but is the older crash.
        val names = listOf(CrashLog.fileName(900), CrashLog.fileName(1000))
        assertEquals(listOf(CrashLog.fileName(900)), CrashLog.toDelete(names, keep = 1))
    }

    @Test
    fun reportHasTheEssentials() {
        val text = CrashLog.report(
            time = 0,
            threadName = "main",
            error = IllegalStateException("boom"),
            appVersion = "0.9.0 (9)",
            androidVersion = "15 (API 35)",
            device = "Google Pixel 8",
            zone = ZoneOffset.UTC,
        )
        assertTrue(text, text.contains("Time: 1970-01-01 00:00:00 +0000"))
        assertTrue(text.contains("App version: 0.9.0 (9)"))
        assertTrue(text.contains("Android: 15 (API 35)"))
        assertTrue(text.contains("Device: Google Pixel 8"))
        assertTrue(text.contains("java.lang.IllegalStateException: boom"))
        assertTrue(text.contains("at com.dannylombardo.gpstracker.CrashLogTest"))
    }
}
