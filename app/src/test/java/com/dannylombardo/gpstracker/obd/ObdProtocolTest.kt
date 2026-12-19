package com.dannylombardo.gpstracker.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Transcripts in the style of what ELM327 adapters (and their clones) send back. */
class ObdProtocolTest {

    /** A pretend adapter: answers from a script, and remembers what it was asked. */
    private class Script(private val answers: Map<String, String>, private val fallback: String = "?\r\r>") : ObdLink {
        val sent = ArrayList<String>()
        override fun send(command: String): String {
            sent += command
            return answers[command] ?: fallback
        }
    }

    private val setUpOk = mapOf(
        "ATZ" to "\r\rELM327 v1.5\r\r>",
        "ATE0" to "ATE0\rOK\r\r>",
        "ATL0" to "OK\r\r>",
        "ATS0" to "OK\r\r>",
        "ATH0" to "OK\r\r>",
        "ATSP0" to "OK\r\r>",
    )

    @Test
    fun aCanCarWithTwoStoredCodesAndOnePending() {
        val link = Script(
            setUpOk + mapOf(
                "0101" to "SEARCHING...\r410182076504\r\r>",
                "ATDPN" to "A6\r\r>",
                "03" to "43020301010400000000\r\r>",
                "07" to "470104200000000000\r\r>",
            ),
        )
        val report = ObdReader(link).read()
        assertEquals(true, report.milOn)
        assertEquals(2, report.codeCount)
        assertEquals(listOf("P0301", "P0104"), report.stored)
        assertEquals(listOf("P0420"), report.pending)
    }

    @Test
    fun onlyReadCommandsAreEverSent() {
        val link = Script(setUpOk + mapOf("0101" to "410100000000\r>", "ATDPN" to "6\r>", "03" to "NO DATA\r>", "07" to "NO DATA\r>"))
        ObdReader(link).read()
        // Mode 04 clears codes; nothing but set-up, status and the two "show codes" requests may go out.
        assertEquals(listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0", "0101", "ATDPN", "03", "07"), link.sent)
        assertFalse(link.sent.any { it.startsWith("04") })
    }

    @Test
    fun aHealthyCarHasNoCodes() {
        val link = Script(setUpOk + mapOf("0101" to "41 01 00 07 E5 00 \r\r>", "ATDPN" to "A6\r>", "03" to "43 00 \r\r>", "07" to "NO DATA\r\r>"))
        val report = ObdReader(link).read()
        assertEquals(false, report.milOn)
        assertEquals(0, report.codeCount)
        assertTrue(report.stored.isEmpty())
        assertTrue(report.pending.isEmpty())
    }

    @Test
    fun aLongCanReplyComesInSeveralFrames() {
        // Four codes don't fit one CAN frame: a length line, then numbered frames.
        val reply = "00A\r0:430401010300\r1:04200442AAAAAA\r\r>"
        val codes = ObdParser.codes(ObdParser.reply("03", reply).messages, 0x43, can = true)
        assertEquals(listOf("P0101", "P0300", "P0420", "P0442"), codes)
    }

    @Test
    fun multiFrameWithSpacesAndColonsSpacedOut() {
        val reply = "00A \r0: 43 04 01 01 03 00 \r1: 04 20 04 42 AA AA AA \r\r>"
        assertEquals(listOf("P0101", "P0300", "P0420", "P0442"), ObdParser.codes(ObdParser.reply("03", reply).messages, 0x43, can = true))
    }

    @Test
    fun anOlderCarSendsThreeCodesPerLineWithoutACount() {
        // ISO 9141: no count byte, zero padding, one line per three codes.
        val reply = "43 01 33 00 00 00 00\r43 C1 23 91 02 00 00\r\r>"
        val codes = ObdParser.codes(ObdParser.reply("03", reply).messages, 0x43, can = false)
        assertEquals(listOf("P0133", "U0123", "B1102"), codes)
    }

    @Test
    fun twoComputersAnswerOnCan() {
        // Engine and transmission each answer on their own line.
        val status = ObdParser.monitorStatus(ObdParser.reply("0101", "41 01 81 07 65 04\r41 01 01 00 00 00\r>").messages)
        assertEquals(true to 2, status)
        val codes = ObdParser.codes(ObdParser.reply("03", "43 01 01 71\r43 01 07 00\r>").messages, 0x43, can = true)
        assertEquals(listOf("P0171", "P0700"), codes)
    }

    @Test
    fun cloneQuirksAreReadThrough() {
        // Echo still on, lower case, stray nulls, "BUS INIT" chatter and a line feed after each return.
        val reply = "0101\r\nBUS INIT: OK\r\n41 01 83 07 e5 00\u0000\r\n\r\n>"
        assertEquals(true to 3, ObdParser.monitorStatus(ObdParser.reply("0101", reply).messages))
        // A clone that answers "?" to set-up commands still works.
        val link = Script(mapOf("ATZ" to "ELM327 v2.1\r>", "0101" to "0101\r410100000000\r>", "03" to "03\rNO DATA\r>", "07" to "07\rNO DATA\r>"))
        val report = ObdReader(link).read()
        assertEquals(false, report.milOn)
        assertTrue(report.stored.isEmpty())
    }

    @Test
    fun ignitionOffIsReportedAsNoCar() {
        for (answer in listOf("SEARCHING...\rUNABLE TO CONNECT\r\r>", "BUS INIT: ...ERROR\r\r>", "CAN ERROR\r>")) {
            try {
                ObdReader(Script(setUpOk + mapOf("0101" to answer))).read()
                fail("expected a failure for $answer")
            } catch (e: ObdException) {
                assertEquals(ObdFailure.NO_CAR, e.failure)
            }
        }
    }

    @Test
    fun aSilentAdapterIsReportedAsNoAdapter() {
        try {
            ObdReader(Script(emptyMap(), fallback = "")).read()
            fail("expected a failure")
        } catch (e: ObdException) {
            assertEquals(ObdFailure.NO_ADAPTER, e.failure)
        }
        // Something that isn't an ELM327 answering gibberish to the status request.
        try {
            ObdReader(Script(setUpOk + mapOf("0101" to "hello\r>"))).read()
            fail("expected a failure")
        } catch (e: ObdException) {
            assertEquals(ObdFailure.NO_ADAPTER, e.failure)
        }
    }

    @Test
    fun noDataForTheStatusStillReadsCodes() {
        // Some cars don't answer 0101 but do answer 03.
        val link = Script(setUpOk + mapOf("0101" to "NO DATA\r>", "ATDPN" to "3\r>", "03" to "43 04 20 00 00 00 00\r>", "07" to "NO DATA\r>"))
        val report = ObdReader(link).read()
        assertNull(report.milOn)
        assertNull(report.codeCount)
        assertEquals(listOf("P0420"), report.stored)
    }

    @Test
    fun codesAreNamedFromTheirTwoBytes() {
        assertEquals("P0301", ObdParser.code(0x03, 0x01))
        assertEquals("P1234", ObdParser.code(0x12, 0x34))
        assertEquals("C0035", ObdParser.code(0x40, 0x35))
        assertEquals("B10A2", ObdParser.code(0x90, 0xA2))
        assertEquals("U0100", ObdParser.code(0xC1, 0x00))
        assertEquals("P3F0A", ObdParser.code(0x3F, 0x0A))
    }

    @Test
    fun theSameCodeFromTwoComputersIsListedOnce() {
        val codes = ObdParser.codes(ObdParser.reply("03", "43 01 03 00\r43 01 03 00\r>").messages, 0x43, can = true)
        assertEquals(listOf("P0300"), codes)
    }
}
