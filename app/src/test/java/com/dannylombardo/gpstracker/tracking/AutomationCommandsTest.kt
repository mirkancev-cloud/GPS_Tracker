package com.dannylombardo.gpstracker.tracking

import com.dannylombardo.gpstracker.data.TripPurpose
import com.dannylombardo.gpstracker.tracking.AutomationCommands.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutomationCommandsTest {

    @Test
    fun understandsTheThreeCommands() {
        assertEquals(Command.Start, AutomationCommands.parse(AutomationCommands.START_DRIVE, null, null))
        assertEquals(Command.Stop, AutomationCommands.parse(AutomationCommands.STOP_DRIVE, null, null))
        assertEquals(
            Command.MarkLast(TripPurpose.BUSINESS, "Client visit"),
            AutomationCommands.parse(AutomationCommands.MARK_LAST_DRIVE, " Business ", "Client visit"),
        )
        assertEquals(Command.MarkLast(TripPurpose.PERSONAL, null), AutomationCommands.parse(AutomationCommands.MARK_LAST_DRIVE, "personal", "ignored"))
    }

    @Test
    fun anythingElseIsIgnored() {
        assertNull(AutomationCommands.parse(null, null, null))
        assertNull(AutomationCommands.parse("com.dannylombardo.gpstracker.automation.EXPORT", null, null))
        assertNull(AutomationCommands.parse(AutomationCommands.MARK_LAST_DRIVE, null, null))
        assertNull(AutomationCommands.parse(AutomationCommands.MARK_LAST_DRIVE, "delete", null))
        // The announcements Driven sends are not commands.
        assertNull(AutomationCommands.parse(AutomationCommands.DRIVE_STARTED, null, null))
    }

    @Test
    fun reasonsAreCutToOneShortPlainLine() {
        assertEquals("Line one line two", AutomationCommands.cleanReason("Line one\n\tline two\u0000"))
        assertEquals(AutomationCommands.MAX_REASON, AutomationCommands.cleanReason("x".repeat(5_000))!!.length)
        assertNull(AutomationCommands.cleanReason("   "))
        assertNull(AutomationCommands.cleanReason(null))
    }
}
