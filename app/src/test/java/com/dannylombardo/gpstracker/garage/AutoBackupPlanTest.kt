package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class AutoBackupPlanTest {

    private fun name(day: Int, hour: Int = 9) = AutoBackupPlan.fileName(LocalDateTime.of(2026, 12, day, hour, 30, 5))

    @Test
    fun namesAreDatedAndReadBack() {
        val time = LocalDateTime.of(2026, 3, 7, 14, 5, 9)
        val fileName = AutoBackupPlan.fileName(time)
        assertEquals("driven-auto-backup-2026-03-07-140509.json", fileName)
        assertEquals(time, AutoBackupPlan.madeAt(fileName))
    }

    @Test
    fun otherFilesAreNotOurs() {
        assertNull(AutoBackupPlan.madeAt("driven-backup-2026-03-07.json"))
        assertNull(AutoBackupPlan.madeAt("driven-auto-backup-2026-03-07-140509 (1).json"))
        assertNull(AutoBackupPlan.madeAt("driven-auto-backup-2026-13-40-999999.json"))
        assertNull(AutoBackupPlan.madeAt("notes.txt"))
    }

    @Test
    fun keepsTheNewestFourAndDeletesTheRest() {
        val names = listOf(name(1), name(8), name(15), name(22), name(29), name(3))
        assertEquals(listOf(name(3), name(1)), AutoBackupPlan.toDelete(names))
    }

    @Test
    fun sameDayBackupsSortByTime() {
        val names = listOf(name(1, hour = 8), name(1, hour = 20), name(2), name(3), name(4))
        assertEquals(listOf(name(1, hour = 8)), AutoBackupPlan.toDelete(names))
    }

    @Test
    fun neverDeletesFilesItDidNotMake() {
        val names = listOf("driven-backup-2026-01-01.json", "photo.jpg") + (1..6).map { name(it) }
        val deleted = AutoBackupPlan.toDelete(names)
        assertEquals(listOf(name(2), name(1)), deleted)
        assertTrue(deleted.none { it == "driven-backup-2026-01-01.json" || it == "photo.jpg" })
    }

    @Test
    fun nothingToDeleteWithFourOrFewer() {
        assertTrue(AutoBackupPlan.toDelete((1..4).map { name(it) }).isEmpty())
        assertTrue(AutoBackupPlan.toDelete(emptyList()).isEmpty())
    }
}
