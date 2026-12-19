package com.dannylombardo.gpstracker.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

/** The French (Quebec) wording of the drives area: complete, with matching placeholders, and sensible when put together. */
class FrenchWordsTest {
    private val en = TestWords.english
    private val fr = TestWords.french

    private fun placeholders(text: String) = Regex("""%(\d+\$)?[sd]""").findAll(text).map { it.value }.sorted().toList()

    @Test
    fun everyEnglishStringHasAFrenchOne() {
        assertEquals(en.names, fr.names)
        assertTrue(en.names.all { it.startsWith("drv_") })
    }

    @Test
    fun placeholdersMatchBetweenTheLanguages() {
        for (name in en.names) {
            en.raw(name)?.let { assertEquals(name, placeholders(it), placeholders(fr.raw(name)!!)) }
            en.rawPlural(name)?.let { items ->
                val french = fr.rawPlural(name)!!
                // French also has "many" (for millions), worded like "other".
                assertEquals(name, items.keys + "many", french.keys)
                assertEquals(name, french.getValue("other"), french.getValue("many"))
                // "one" may leave the number out ("1 drive" as "un trajet"), "other" may not.
                assertEquals(name, placeholders(items.getValue("other")), placeholders(french.getValue("other")))
            }
        }
    }

    @Test
    fun noFrenchStringIsLeftBlank() {
        for (name in fr.names) {
            val text = fr.raw(name) ?: continue
            assertTrue(name, text.isNotBlank())
        }
    }

    @Test
    fun builtSentencesReadProperlyInFrench() {
        val shown = LiveNotification.shown(12_345.0, 0, 18 * 60_000L, 50 / 3.6, 18 * 60_000L - 2_000, 40 / 3.6, 90 / 3.6)
        assertEquals("Trajet en cours · 50 km/h", shown.title(fr))
        assertTrue(shown.text(fr).contains("18 min"))
        assertTrue(shown.text(fr).contains("moy. 40 km/h"))
        assertEquals("1 h 5 min", LiveNotification.formatMinutes(65, fr))
        assertEquals("Téléphone pris en main 3 fois en roulant", PhoneUseScore.describe(3, fr))
        assertEquals("lun. au ven.", WorkHoursRule.describeDays(WorkHours().days, fr))
        assertEquals("Tous les jours", WorkHoursRule.describeDays(DayOfWeek.entries.toSet(), fr))
        assertEquals("Environ 2 min au-dessus des limites cartographiées", SpeedLimits.describe(SpeedLimits.Result(120_000, 300_000, 300_000), fr))
        assertTrue(CrashMessage.text(45.5, -73.5, fr).startsWith("J'ai peut-être eu un accident"))
        assertTrue(CrashMessage.text(45.5, -73.5, fr).contains("https://maps.google.com/?q=45.50000,-73.50000"))
    }

    @Test
    fun theMissedDrivePageSpeaksFrench() {
        val fine = DetectionLog.PhoneState(true, true, true, true, true, true, true)
        val off = DetectionLog.diagnose(emptyList(), fine.copy(autoTrack = false), 0, fr)
        assertEquals("Le suivi automatique est désactivé", off.title)
        assertEquals("Ouvrir les réglages", off.fix.label(fr))
        val walked = DetectionEntry(1, DetectionEntry.Event.NOT_CONFIRMED, DriveConfirmation.NotConfirmed.WALKING_PACE.name)
        assertEquals("Pas un trajet : cela ressemblait à de la marche", DetectionLog.describe(walked, fr))
        assertFalse(DetectionLog.diagnose(listOf(walked), fine, 10, fr).text.contains("drive"))
    }
}
