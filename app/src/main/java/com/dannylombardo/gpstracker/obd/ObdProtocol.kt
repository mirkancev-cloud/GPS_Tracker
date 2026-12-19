package com.dannylombardo.gpstracker.obd

/**
 * The line to an ELM327 adapter: send one command, get back everything the adapter wrote
 * until its ">" prompt. The app's version is Bluetooth; tests use a recorded transcript.
 */
fun interface ObdLink {
    /** Sends [command] (without the trailing return) and returns the raw reply, prompt excluded. Throws if the line is dead. */
    fun send(command: String): String
}

/** What the car reported. Codes look like "P0301". */
data class ObdReport(
    /** Whether the check-engine light is commanded on, or null if the car didn't say. */
    val milOn: Boolean?,
    /** How many codes the car says it has stored, or null if it didn't say. */
    val codeCount: Int?,
    /** Confirmed codes (the ones that turn the light on). */
    val stored: List<String>,
    /** Pending codes: seen once, not confirmed yet. */
    val pending: List<String>,
)

/** Why reading failed, for a plain message. */
enum class ObdFailure {
    /** The adapter answers, but the car doesn't (ignition off, or not plugged in properly). */
    NO_CAR,

    /** Nothing sensible came back from the adapter at all. */
    NO_ADAPTER,
}

class ObdException(val failure: ObdFailure, detail: String) : Exception(detail)

/**
 * Reads check-engine information through an ELM327 adapter. Read-only by design: it sends the
 * adapter's set-up commands and the three OBD2 "show me" requests (monitor status, stored
 * codes, pending codes) and nothing else. It never clears codes or writes to the car.
 *
 * Pure Kotlin, so it is tested against transcripts of what adapters send. Cheap clone
 * adapters are sloppy, so replies are read forgivingly: with or without spaces, upper or
 * lower case, with the command echoed back, with "SEARCHING..." or "BUS INIT" in front,
 * and with set-up commands some clones don't know answered by "?".
 */
class ObdReader(private val link: ObdLink) {

    fun read(): ObdReport {
        setUp()
        val status = request("0101")
        if (status.noCar) throw ObdException(ObdFailure.NO_CAR, "The car didn't answer")
        if (status.messages.isEmpty() && !status.noData) throw ObdException(ObdFailure.NO_ADAPTER, "No usable reply to 0101")
        // CAN cars put a count byte in front of the codes; older protocols don't.
        val can = isCan(clean(link.send("ATDPN")))
        val monitor = ObdParser.monitorStatus(status.messages)
        return ObdReport(
            milOn = monitor?.first,
            codeCount = monitor?.second,
            stored = ObdParser.codes(request("03").messages, 0x43, can),
            pending = ObdParser.codes(request("07").messages, 0x47, can),
        )
    }

    private fun setUp() {
        // A reset, then: no echo, no line feeds, no spaces, no headers, pick the protocol automatically.
        // Clones answer some of these with "?"; none of them is essential, because replies are
        // read the same way whether or not they took effect.
        val reset = link.send("ATZ")
        for (command in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) link.send(command)
        if (clean(reset).isEmpty() && clean(link.send("ATI")).isEmpty()) {
            throw ObdException(ObdFailure.NO_ADAPTER, "The adapter didn't answer")
        }
    }

    private fun request(command: String): ObdParser.Reply = ObdParser.reply(command, link.send(command))

    private fun clean(raw: String): String = raw.replace("\u0000", "").replace(">", "").trim()

    /** "A6", "6": ISO 15765 CAN is protocols 6 to 9 (A to C are other CAN kinds, also with a count byte). */
    private fun isCan(protocol: String): Boolean {
        val digit = protocol.trim().uppercase().removePrefix("A").lastOrNull() ?: return true
        return digit in "6789ABC"
    }
}

/** Turns an adapter's raw text into bytes and codes. */
object ObdParser {
    /** One request's reply: the data messages (one per answering computer), and the adapter's status words. */
    data class Reply(val messages: List<List<Int>>, val noData: Boolean, val noCar: Boolean)

    private val hexLine = Regex("^[0-9A-F]+$")

    fun reply(command: String, raw: String): Reply {
        val lines = raw.replace("\u0000", "").replace(">", "")
            .split('\r', '\n')
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
        var noData = false
        var noCar = false
        val messages = ArrayList<List<Int>>()
        var multiFrame: MutableList<Int>? = null
        for (original in lines) {
            // Clones often put "SEARCHING..." on the same line as the data.
            var line = original.replace("SEARCHING...", "").replace("SEARCHING", "").trim()
            if (line.isEmpty()) continue
            when {
                line.contains("NO DATA") -> { noData = true; continue }
                line.contains("UNABLE TO CONNECT") || line.contains("BUS INIT") && line.contains("ERROR") ||
                    line.contains("CAN ERROR") || line.contains("BUS ERROR") || line.contains("NO RESPONSE") -> { noCar = true; continue }
                line.startsWith("BUS INIT") || line == "OK" || line == "?" || line.startsWith("ELM") || line == "STOPPED" -> continue
            }
            // A multi-frame reply with headers off: a length line ("00E"), then "0: ..", "1: ..".
            val frame = Regex("^([0-9A-F]):\\s*(.*)$").matchEntire(line)
            if (frame != null) {
                val bytes = bytes(frame.groupValues[2]) ?: continue
                if (frame.groupValues[1] == "0") {
                    multiFrame = bytes.toMutableList().also { messages += it }
                } else {
                    (multiFrame ?: ArrayList<Int>().also { multiFrame = it; messages += it }) += bytes
                }
                continue
            }
            line = line.replace(" ", "")
            if (line == command.uppercase().replace(" ", "")) continue // the command echoed back
            if (line.length == 3 && hexLine.matches(line)) continue // the multi-frame length line
            val bytes = bytes(line) ?: continue
            messages += bytes
        }
        return Reply(messages, noData, noCar)
    }

    private fun bytes(text: String): List<Int>? {
        val hex = text.replace(" ", "")
        if (hex.isEmpty() || hex.length % 2 != 0 || !hexLine.matches(hex)) return null
        return hex.chunked(2).map { it.toInt(16) }
    }

    /**
     * From the replies to "0101": is the check-engine light on, and how many codes are stored.
     * Several computers can answer; the light is on if any says so, and the counts add up.
     */
    fun monitorStatus(messages: List<List<Int>>): Pair<Boolean, Int>? {
        val answers = messages.filter { it.size >= 3 && it[0] == 0x41 && it[1] == 0x01 }
        if (answers.isEmpty()) return null
        return answers.any { it[2] and 0x80 != 0 } to answers.sumOf { it[2] and 0x7F }
    }

    /**
     * The trouble codes in the replies to mode 03 ([marker] 0x43) or 07 (0x47). On CAN the byte
     * after the marker is a count; on older protocols each line is simply three codes, padded with zeros.
     */
    fun codes(messages: List<List<Int>>, marker: Int, can: Boolean): List<String> {
        val found = LinkedHashSet<String>()
        for (message in messages) {
            if (message.isEmpty() || message[0] != marker) continue
            var data = message.drop(1)
            if (can && data.isNotEmpty()) {
                val count = data[0]
                data = data.drop(1).take(count * 2)
            }
            data.chunked(2).filter { it.size == 2 && (it[0] != 0 || it[1] != 0) }.forEach { found += code(it[0], it[1]) }
        }
        return found.toList()
    }

    /** Two bytes as a code: the top two bits pick the letter (Powertrain, Chassis, Body, network U). */
    fun code(high: Int, low: Int): String {
        val letter = "PCBU"[high shr 6 and 0x3]
        return "%c%d%X%02X".format(letter, high shr 4 and 0x3, high and 0xF, low)
    }
}
