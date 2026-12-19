package com.dannylombardo.gpstracker

import android.content.Context
import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.ui.garage.GarageText
import com.dannylombardo.gpstracker.ui.garage.gs
import com.dannylombardo.gpstracker.ui.racing.raceLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/**
 * The app's process can be started by a service, a receiver, a widget or the tile, with no
 * screen at all, and background work can run before the first screen is drawn. Text asked
 * for then must still come out, in the right language, instead of crashing.
 *
 * Here nothing has attached anything: no activity exists and every holder of text has been
 * emptied, as on the coldest possible start.
 */
@RunWith(RobolectricTestRunner::class)
class ColdStartTextTest {
    @Before
    fun nothingAttached() {
        AppText.detach()
        GarageText.detach()
        Words.install(null)
    }

    @After
    fun leaveNothingBehind() = nothingAttached()

    /** Runs [block] on a thread of its own, as background work would, and hands back its result or its crash. */
    private fun <T> onABackgroundThread(block: () -> T): T {
        val result = AtomicReference<Result<T>>()
        thread { result.set(runCatching(block)) }.join()
        return result.get().getOrThrow()
    }

    @Test
    fun textComesOutWithNoScreenAndNothingAttached() {
        assertFalse(AppText.isAttached)
        val words = onABackgroundThread {
            listOf(
                txt(R.string.app_tab_fuel),
                plural(R.plurals.app_days, 3),
                txtOr("Slope", R.string.race_card_slope),
                // The line that used to crash when a view model ran ahead of the first screen.
                raceLabel("0-60 mph"),
                gs(R.string.gar_close),
                Words.get("lg_heatmap_month"),
                com.dannylombardo.gpstracker.tracking.Words.app.get(R.string.drv_were_you_driving),
            )
        }
        assertEquals(listOf("Fuel", "3 days", "Slope", "0-60 mph", "Close", "30 days", "Were you driving?"), words)
        assertTrue(AppText.isAttached)
    }

    @Test
    @Config(qualifiers = "fr-rCA")
    fun andInFrenchOnAFrenchPhone() {
        val words = onABackgroundThread {
            listOf(txt(R.string.app_tab_fuel), plural(R.plurals.app_days, 3), raceLabel("0-60 mph"), gs(R.string.gar_close))
        }
        assertEquals(listOf("Essence", "3 jours", "0-60 mi/h", "Fermer"), words)
    }

    @Test
    fun theRealApplicationAttachesItsWordsBeforeAnythingElseCanRun() {
        // Android calls attachBaseContext first of all: before content providers, before onCreate,
        // before any service, receiver or widget. Nothing else of the application is run here.
        val app = GpsTrackerApp()
        ReflectionHelpers.callInstanceMethod<Unit>(
            app, "attachBaseContext", ClassParameter.from(Context::class.java, RuntimeEnvironment.getApplication().baseContext),
        )
        assertTrue(AppText.isAttached)
        assertEquals("Fuel", txt(R.string.app_tab_fuel))
        // Code that only has the application gets the same words from it.
        assertEquals("Fuel", app.getString(R.string.app_tab_fuel))
        assertEquals("Fuel", app.resources.getString(R.string.app_tab_fuel))
    }
}
