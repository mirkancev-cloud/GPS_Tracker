package com.dannylombardo.gpstracker.data

import android.app.Application
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.garage.MaintenanceKind
import com.dannylombardo.gpstracker.garage.Recap
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * On a French phone the plain-Kotlin logic speaks French: its words really do come from
 * res/values-fr once the app has started, plurals included. (The other tests run with no
 * phone around and see the English copy.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "fr-rCA")
class FrenchWordsTest {
    private val context: Application get() = org.robolectric.RuntimeEnvironment.getApplication()

    @After
    fun unplug() = Words.install(null)

    @Test
    fun labelsNotificationsAndPluralsComeOutInFrench() {
        UnitPrefs.load(context)
        assertEquals("Moi", Driver.ME.label)
        assertEquals("Affaires", TripPurpose.BUSINESS.label)
        assertEquals("Ordinaire", FuelGrade.REGULAR.label)
        assertEquals("Vidange d'huile", MaintenanceKind.OIL.label)
        // French counts 0 as singular; English doesn't.
        assertEquals("0 trajet", Words.count("lg_n_drives", 0, 0))
        assertEquals("1 trajet", Words.count("lg_n_drives", 1, 1))
        assertEquals("12 trajets", Words.count("lg_n_drives", 12, 12))
        assertEquals("80 % de votre budget d'essence", Words.get("lg_budget_80_title", 80, "%"))
        // A year needs "année" to read right after "Mon ..." or "Votre ...".
        assertEquals("année 2026", Recap.Period.Year(2026).phrase)
        assertEquals("2026", Recap.Period.Year(2026).title)
        // Gas prices and photo radar: the words came from an in-code switch before; now from the same resources.
        val report = SharedPrices.Report("q_1_1", FuelGrade.REGULAR, 1579, 0L)
        assertEquals("Signalé par un conducteur il y a 2 h : 157,9 ¢", SharedPrices.label(report, 2 * 3_600_000L))
        assertEquals("Radar photo", PhotoRadar.Kind.SPEED.label)
        assertEquals(true, QuebecGasPrices.attribution().startsWith("Prix : Régie de l'énergie"))
        assertEquals(true, PhotoRadar.attribution().startsWith("Emplacements : ministère"))
        assertEquals(false, (SharedPrices.terms() + FillAdvice.detourText(detourSample(), 40.0)).any { "offici" in it.lowercase() })
    }

    private fun detourSample(): FillAdvice.Detour {
        fun near(name: String, price: Double, meters: Double) =
            QuebecGasPrices.Nearby(QuebecGasPrices.Station(name, name, null, 45.5, -73.7, price, null, null), price, meters)
        return FillAdvice.bestDetour(listOf(near("Corner", 1.70, 500.0), near("Costco", 1.62, 2_500.0)), 40.0, 9.0)!!
    }

    @Test
    fun filesForOtherProgramsStayEnglish() {
        UnitPrefs.load(context)
        assertEquals("Me", Driver.ME.labelEnglish)
        assertEquals("Regular", FuelGrade.REGULAR.labelEnglish)
        assertEquals("Oil change", MaintenanceKind.OIL.labelEnglish)
    }

    @Test
    fun screensReadTheSameFrenchResources() {
        assertEquals("Ajouter un plein", context.getString(R.string.fuel_add_fill_up))
        assertEquals("3 pleins semblent anormaux", context.resources.getQuantityString(R.plurals.fuel_suspect_title, 3, 3))
    }
}
