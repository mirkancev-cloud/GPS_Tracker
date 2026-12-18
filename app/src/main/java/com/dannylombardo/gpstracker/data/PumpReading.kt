package com.dannylombardo.gpstracker.data

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Reads a gas pump's display from the text the phone's OCR found in a photo of it: the
 * litres, the sale total and the price per litre.
 *
 * Canadian pumps label things in English, French or both ("VENTE / SALE $ 75.03",
 * "LITRES 47.123", "PRIX/L ¢ 159.2" or "$/L 1.592"), the price is often in cents, and the
 * seven-segment digits fool OCR into dropping decimal points. So each number gets every
 * plausible reading (as written, or with the point put back), and the three are picked
 * together: labels count for a lot, but the real proof is that litres × price comes to the
 * total within [TOLERANCE]. When only two can be trusted, the third is worked out from them.
 *
 * Pure Kotlin so it can be tested against real-looking pump text; the OCR itself is in
 * [PumpPhoto]. The result is only ever a suggestion for the user to check.
 */
object PumpReading {

    enum class Field { LITRES, TOTAL, PRICE }

    /** One line of recognised text, with its box on the photo when the OCR gives one. */
    data class TextLine(
        val text: String,
        val left: Float? = null,
        val top: Float? = null,
        val right: Float? = null,
        val bottom: Float? = null,
    ) {
        internal val hasBox: Boolean get() = left != null && top != null && right != null && bottom != null
    }

    data class Reading(
        val litres: Double?,
        val total: Double?,
        val pricePerLitre: Double?,
        /** All three were read and litres × price matched the total. */
        val confident: Boolean,
        /** The value worked out from the other two instead of read, if any. */
        val derived: Field? = null,
    ) {
        val isEmpty: Boolean get() = litres == null && total == null && pricePerLitre == null
    }

    val NOTHING = Reading(null, null, null, confident = false)

    /** How far litres × price may be from the total: pumps round each figure on their own. */
    const val TOLERANCE = 0.02

    private val LITRES_RANGE = 1.0..200.0
    private val TOTAL_RANGE = 1.0..500.0
    private val DOLLARS_PER_LITRE = 0.80..3.50
    private val CENTS_PER_LITRE = 80.0..350.0

    fun read(lines: List<String>): Reading = readLines(lines.map { TextLine(it) })

    fun readLines(lines: List<TextLine>): Reading {
        val tokens = tokens(rows(lines))
        if (tokens.isEmpty()) return NOTHING
        val byField = Field.entries.associateWith { field -> tokens.flatMap { candidates(it, field) } }
        return checkedTriple(byField) ?: fromPairs(byField) ?: NOTHING
    }

    // ---- Turning lines into labelled numbers ----

    /**
     * Lines side by side on the photo (a label on the left, its digits on the right) are
     * joined into one row, top to bottom. Without boxes the lines are taken in order.
     */
    private fun rows(lines: List<TextLine>): List<String> {
        if (lines.isEmpty() || !lines.all { it.hasBox }) return lines.map { it.text }
        val rows = mutableListOf<MutableList<TextLine>>()
        for (line in lines.sortedBy { (it.top!! + it.bottom!!) / 2 }) {
            val anchor = rows.lastOrNull()?.first()
            val center = (line.top!! + line.bottom!!) / 2
            val anchorCenter = anchor?.let { (it.top!! + it.bottom!!) / 2 }
            val sameRow = anchor != null && anchorCenter != null &&
                ((center >= anchor.top!! && center <= anchor.bottom!!) || (anchorCenter >= line.top && anchorCenter <= line.bottom))
            if (sameRow) rows.last() += line else rows += mutableListOf(line)
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString("   ") { it.text } }
    }

    private class Label(val field: Field, val start: Int, val end: Int)

    private class Number(val text: String, val start: Int, val end: Int)

    private class Row(val labels: List<Label>, val numbers: List<Number>)

    /** A number from the display and the field its label says it is, if any. */
    private class Token(val id: Int, val text: String, val label: Field?)

    private val PRICE_LABEL = Regex(
        """prix|price|¢|cents?|c\s*/\s*l|\$\s*/\s*l(?:itre|iter)?s?|/\s*l(?:itre|iter)?s?\b|par\s+litre|per\s+lit(?:re|er)|unit""",
    )
    private val LITRES_LABEL = Regex("""litres?|liters?|ltrs?|quantit\S*|volume|\bl\b""")
    private val TOTAL_LABEL = Regex("""vente|sale|total|montant|amount|achat|dollars?|co[uû]t|cost|\$""")
    private val NOISE = Regex(
        """pompe|pump|pistolet|nozzle|octane|ordinaire|regular|r[eé]guli[eè]re?|super|premium|supr[eê]me|plus|diesel|grade|#|\bno\b|n°""",
    )
    private val GRADE = Regex("""octane|ordinaire|regular|r[eé]guli|super|premium|supr[eê]me|plus|diesel|grade""")
    private val NUMBER = Regex("""\d+(?:\.\d+)?""")

    private fun analyse(raw: String): Row {
        var s = raw.lowercase()
        // OCR reads a seven-segment 0 as "o" and 1 as "l" or "i"; only between digits, so words are safe.
        s = s.replace(Regex("""(?<=[\d.,])o(?=[\d.,])"""), "0")
        s = s.replace(Regex("""(?<=[\d.,])[li|](?=[\d.,])"""), "1")
        // "75 . 03" from digits spaced apart, and French decimal commas.
        s = s.replace(Regex("""(\d) *([.,]) *(\d)"""), "$1$2$3")
        s = s.replace(Regex("""(\d),(\d)"""), "$1.$2")
        // Clocks, dates and ethanol blends (E10, E85) are never what we're after.
        s = blank(s, Regex("""\d{1,2}:\d{2}(?::\d{2})?"""))
        s = blank(s, Regex("""\d{1,4}[-/]\d{1,2}[-/]\d{1,4}"""))
        s = blank(s, Regex("""\be\d{1,2}\b"""))

        val labels = mutableListOf<Label>()
        // Price first, so the "$" and "L" of "$/L" don't read as a total and litres.
        for ((field, regex) in listOf(Field.PRICE to PRICE_LABEL, Field.LITRES to LITRES_LABEL, Field.TOTAL to TOTAL_LABEL)) {
            regex.findAll(s).forEach { labels += Label(field, it.range.first, it.range.last + 1) }
            s = blank(s, regex)
        }
        val noise = NOISE.findAll(s).map { it.range }.toList()
        s = blank(s, NOISE)
        val hasGrade = GRADE.containsMatchIn(raw.lowercase())

        val numbers = NUMBER.findAll(s).mapNotNull { m ->
            val start = m.range.first
            val end = m.range.last + 1
            val text = m.value
            val isInteger = '.' !in text
            when {
                text.count { it.isDigit() } > 7 -> null
                s.getOrNull(end) == '%' -> null
                // "Pump 3", "# 4", "Pompe 05".
                noise.any { start - (it.last + 1) in 0..3 } -> null
                // "87 octane".
                isInteger && noise.any { it.first - end in 0..3 } -> null
                // A grade's octane number on a line naming the grade.
                isInteger && hasGrade && text.toIntOrNull() in 85..94 -> null
                else -> Number(text, start, end)
            }
        }.toList()
        return Row(labels.sortedBy { it.start }, numbers)
    }

    private fun blank(s: String, regex: Regex): String =
        regex.replace(s) { " ".repeat(it.value.length) }

    /** The display's numbers with the field each one's label points to. */
    private fun tokens(lines: List<String>): List<Token> {
        val rows = lines.map(::analyse)
        val labelOnly = rows.indices.filter { rows[it].numbers.isEmpty() && rows[it].labels.isNotEmpty() }
        val needsLabel = rows.indices.filter { rows[it].numbers.isNotEmpty() && rows[it].labels.isEmpty() }
        // Labels printed above the digits, or below them: whichever fits more of the bare numbers,
        // so a stray pump number at the top doesn't flip it.
        val above = needsLabel.count { it - 1 in labelOnly }
        val below = needsLabel.count { it + 1 in labelOnly }
        val labelsAbove = above >= below

        val tokens = mutableListOf<Token>()
        rows.forEachIndexed { i, row ->
            if (row.numbers.isEmpty()) return@forEachIndexed
            val fields: List<Field?> = if (row.labels.isNotEmpty()) {
                row.numbers.map { nearestLabel(row.labels, it) }
            } else {
                val first = if (labelsAbove) i - 1 else i + 1
                val second = if (labelsAbove) i + 1 else i - 1
                val from = listOf(first, second).firstOrNull { it in labelOnly }
                val names = from?.let { rows[it].labels.map { l -> l.field }.distinct() }.orEmpty()
                when {
                    names.size == 1 -> row.numbers.map { names.first() }
                    names.size == row.numbers.size -> names
                    else -> row.numbers.map { null }
                }
            }
            row.numbers.forEachIndexed { n, number -> tokens += Token(tokens.size, number.text, fields[n]) }
        }
        return tokens
    }

    /** The label closest to [number] on its row, the one before it winning a tie ("SALE $ 75.03 LITRES 47.123"). */
    private fun nearestLabel(labels: List<Label>, number: Number): Field? =
        labels.minByOrNull { label ->
            if (label.end <= number.start) (number.start - label.end) * 2 else (label.start - number.end) * 2 + 1
        }?.field

    // ---- Readings of each number ----

    /** One way to read a number as one field: its value, how many decimals the display showed, and how likely it is. */
    private class Candidate(val token: Int, val value: Double, val decimals: Int, val labelled: Boolean, val score: Double)

    /** A number's possible values: as written, or, when it has no point, with one put back in. */
    private class Interpretation(val digits: BigDecimal, val decimals: Int, val written: Boolean, val inserted: Boolean)

    private fun interpretations(text: String): List<Interpretation> {
        if ('.' in text) {
            val decimals = text.substringAfter('.').length
            return listOf(Interpretation(BigDecimal(text), decimals, written = true, inserted = false))
        }
        val whole = BigDecimal(text)
        return listOf(Interpretation(whole, 0, written = false, inserted = false)) +
            (1..3).filter { it < text.length }.map { k -> Interpretation(whole.movePointLeft(k), k, written = false, inserted = true) }
    }

    private fun candidates(token: Token, field: Field): List<Candidate> {
        val labelScore = when (token.label) {
            field -> 3.0
            null -> 0.0
            else -> -4.0
        }
        return interpretations(token.text).mapNotNull { i ->
            val v = i.digits.toDouble()
            val (value, decimals, typical) = when (field) {
                Field.LITRES -> if (v in LITRES_RANGE) Triple(v, i.decimals, i.decimals in 2..3) else return@mapNotNull null
                Field.TOTAL -> if (v in TOTAL_RANGE) Triple(v, i.decimals, i.decimals == 2) else return@mapNotNull null
                Field.PRICE -> when {
                    v in DOLLARS_PER_LITRE -> Triple(v, i.decimals, i.decimals == 3)
                    v in CENTS_PER_LITRE -> Triple(i.digits.movePointLeft(2).toDouble(), i.decimals + 2, i.decimals == 1)
                    else -> return@mapNotNull null
                }
            }
            val penalty = when {
                i.written -> 0.0
                i.inserted && typical -> 0.5
                i.inserted -> 1.0
                else -> 1.5
            }
            Candidate(token.id, value, decimals, labelled = labelScore > 0, score = labelScore - penalty)
        }
    }

    // ---- Picking the three ----

    /** The best litres, price and total that agree with each other, if any do. */
    private fun checkedTriple(byField: Map<Field, List<Candidate>>): Reading? {
        val totals = byField.getValue(Field.TOTAL).sortedBy { it.value }
        var best: Triple<Candidate, Candidate, Candidate>? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (l in byField.getValue(Field.LITRES)) {
            for (p in byField.getValue(Field.PRICE)) {
                if (p.token == l.token) continue
                val product = l.value * p.value
                val low = product / (1 + TOLERANCE)
                val high = product / (1 - TOLERANCE)
                for (t in totals) {
                    if (t.value < low) continue
                    if (t.value > high) break
                    if (t.token == l.token || t.token == p.token) continue
                    val off = abs(product - t.value) / t.value
                    if (off > TOLERANCE) continue
                    val score = l.score + p.score + t.score + 10 - off * 100
                    if (score > bestScore) {
                        bestScore = score
                        best = Triple(l, p, t)
                    }
                }
            }
        }
        val (l, p, t) = best ?: return null
        // Three unlabelled numbers with guessed decimal points could agree by chance.
        val trusted = l.labelled || p.labelled || t.labelled || (l.score == 0.0 && p.score == 0.0 && t.score == 0.0)
        return Reading(
            litres = round(l.value, l.decimals.coerceIn(0, 3)),
            total = round(t.value, t.decimals.coerceIn(0, 2)),
            pricePerLitre = round(p.value, p.decimals.coerceIn(0, 3)),
            confident = trusted,
        )
    }

    /**
     * When the three don't agree (one missing or misread), the two most trustworthy (labelled
     * and read as written, or with only the usual decimals put back) and the third worked
     * out from them. Litres and total are the pump's big digits, so they're tried first.
     */
    private fun fromPairs(byField: Map<Field, List<Candidate>>): Reading? {
        fun reliable(field: Field) = byField.getValue(field).filter { it.labelled && it.score >= 2.5 }.maxByOrNull { it.score }
        val l = reliable(Field.LITRES)
        val t = reliable(Field.TOTAL)
        val p = reliable(Field.PRICE)
        if (l != null && t != null && l.token != t.token) {
            val price = t.value / l.value
            if (price in DOLLARS_PER_LITRE) {
                return Reading(round(l.value, l.decimals.coerceIn(0, 3)), round(t.value, 2), round(price, 3), false, Field.PRICE)
            }
        }
        if (t != null && p != null && t.token != p.token) {
            val litres = t.value / p.value
            if (litres in LITRES_RANGE) {
                return Reading(round(litres, 3), round(t.value, 2), round(p.value, p.decimals.coerceIn(0, 3)), false, Field.LITRES)
            }
        }
        if (l != null && p != null && l.token != p.token) {
            val total = l.value * p.value
            if (total in TOTAL_RANGE) {
                return Reading(round(l.value, l.decimals.coerceIn(0, 3)), round(total, 2), round(p.value, p.decimals.coerceIn(0, 3)), false, Field.TOTAL)
            }
        }
        if (l == null && t == null && p == null) return null
        // Only one (or two that can't be squared with each other): pass on what was read.
        return Reading(
            litres = l?.let { round(it.value, it.decimals.coerceIn(0, 3)) },
            total = t?.let { round(it.value, 2) },
            pricePerLitre = p?.let { round(it.value, it.decimals.coerceIn(0, 3)) },
            confident = false,
        )
    }

    private fun round(value: Double, decimals: Int): Double =
        BigDecimal(value.toString()).setScale(decimals, RoundingMode.HALF_UP).toDouble()
}
