package com.dannylombardo.gpstracker.ui.screens

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.RoomDatabase
import com.dannylombardo.gpstracker.AppText
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.Words
import com.dannylombardo.gpstracker.data.WordsAndroid
import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.CarLease
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Glovebox
import com.dannylombardo.gpstracker.data.RoutePoint
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.CarSpec
import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.garage.DriveInsight
import com.dannylombardo.gpstracker.garage.GarageDatabase
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.MaintenanceItem
import com.dannylombardo.gpstracker.garage.MaintenanceLog
import com.dannylombardo.gpstracker.garage.Recap
import com.dannylombardo.gpstracker.garage.SavedPlace
import com.dannylombardo.gpstracker.garage.SpecExtras
import com.dannylombardo.gpstracker.garage.SpecExtrasPrefs
import com.dannylombardo.gpstracker.garage.WarrantyItem
import com.dannylombardo.gpstracker.garage.WarrantyPrefs
import com.dannylombardo.gpstracker.racing.CustomRun
import com.dannylombardo.gpstracker.racing.CustomRunPrefs
import com.dannylombardo.gpstracker.racing.LapRecord
import com.dannylombardo.gpstracker.racing.LapSession
import com.dannylombardo.gpstracker.racing.Metric
import com.dannylombardo.gpstracker.racing.MetricKind
import com.dannylombardo.gpstracker.racing.RaceRun
import com.dannylombardo.gpstracker.racing.RaceTrack
import com.dannylombardo.gpstracker.racing.RacingCodec
import com.dannylombardo.gpstracker.racing.RacingDatabase
import com.dannylombardo.gpstracker.racing.TracePoint
import com.dannylombardo.gpstracker.ui.AppRoot
import com.dannylombardo.gpstracker.ui.LocalMapsEnabled
import com.dannylombardo.gpstracker.ui.MainViewModel
import com.dannylombardo.gpstracker.ui.garage.GaragePage
import com.dannylombardo.gpstracker.ui.garage.GarageViewModel
import com.dannylombardo.gpstracker.ui.garage.beforeYouBuyItem
import com.dannylombardo.gpstracker.ui.garage.carBudgetItem
import com.dannylombardo.gpstracker.ui.garage.heatmapItem
import com.dannylombardo.gpstracker.ui.garage.onThisDayItem
import com.dannylombardo.gpstracker.ui.garage.specCardItem
import com.dannylombardo.gpstracker.ui.garage.warrantyItem
import com.dannylombardo.gpstracker.ui.racing.RacingPage
import com.dannylombardo.gpstracker.ui.racing.RacingViewModel
import com.dannylombardo.gpstracker.ui.theme.AppTheme
import com.dannylombardo.gpstracker.ui.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Opens every main screen and every wave 3 to 5 screen, the way a person tapping around
 * would, and fails if any of them crashes. Each run is one combination of empty or sample
 * data, light or dark, and normal or the largest font size.
 *
 * It checks that screens can be drawn, not what they look like. The native map can't
 * load here, so [LocalMapsEnabled] swaps it for an empty box: everything around a map
 * is covered, the map itself is not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun emptyData_light_normalFont() = walk(sample = false, dark = false, fontScale = 1f)

    @Test fun emptyData_dark_largestFont() = walk(sample = false, dark = true, fontScale = LARGEST_FONT)

    @Test fun sampleData_light_largestFont() = walk(sample = true, dark = false, fontScale = LARGEST_FONT)

    @Test fun sampleData_dark_normalFont() = walk(sample = true, dark = true, fontScale = 1f)

    /** The same walk in Quebec French, at the largest font, since French runs longer than English. */
    @Test
    @Config(qualifiers = "fr-rCA-w411dp-h891dp-xxhdpi")
    fun sampleData_french_largestFont() = walk(sample = true, dark = false, fontScale = LARGEST_FONT, french = true)

    /** The databases are kept in static fields; close and forget them so each test starts from nothing. */
    @After
    fun forgetDatabases() {
        // The app's words are held in a static too; plain-Kotlin tests that run later in the same
        // JVM expect none attached (and certainly not French ones).
        AppText.detach()
        Words.install(null)
        // The French run makes French the default for the whole test JVM; later tests expect the usual one.
        if (java.util.Locale.getDefault().language == "fr") java.util.Locale.setDefault(java.util.Locale.US)
        for (holder in listOf(GarageRepository::class.java, AppDatabase::class.java, GarageDatabase::class.java, RacingDatabase::class.java)) {
            val field = holder.getDeclaredField("instance").apply { isAccessible = true }
            (field.get(null) as? RoomDatabase)?.close()
            field.set(null, null)
        }
    }

    /** Nothing left over from the test before: no databases, no settings, no saved files. */
    private fun startFresh(app: Application) {
        app.databaseList().forEach { app.deleteDatabase(it) }
        File(app.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { file ->
            app.getSharedPreferences(file.nameWithoutExtension, 0).edit().clear().commit()
        }
        app.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        // Settings saved with apply() may never have reached a file, and Android keeps them in a
        // static cache that outlives the test's Application: drop that cache too.
        runCatching { ReflectionHelpers.setStaticField(Class.forName("android.app.ContextImpl"), "sSharedPrefsCache", null) }
        // View models are built by a factory that remembers the first Application it ever saw.
        // Each test has its own Application, so make it forget, or later tests would read the
        // first test's data. (The onboarding check in walk() fails if this ever stops working.)
        ReflectionHelpers.setStaticField(ViewModelProvider.AndroidViewModelFactory::class.java, "_instance", null)
    }

    private fun walk(sample: Boolean, dark: Boolean, fontScale: Float, french: Boolean = false) {
        val app = compose.activity.application
        startFresh(app)
        // As the real app does when its process starts, before anything else: the view models
        // below start working on background threads straight away and may need the app's words.
        AppText.attach(app)
        val seeded = if (sample) seed(app) else null
        // As the real app does when it starts: the plain-Kotlin logic reads its words from the string resources too.
        WordsAndroid.install(app)
        val provider = ViewModelProvider(compose.activity)
        val main = provider[MainViewModel::class.java]
        val garage = provider[GarageViewModel::class.java]
        val racing = provider[RacingViewModel::class.java]
        var stage by mutableIntStateOf(0)
        compose.mainClock.autoAdvance = false

        compose.setContent {
            AppTheme(mode = if (dark) ThemeMode.Dark else ThemeMode.Light) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalMapsEnabled provides false,
                ) {
                    if (stage == 0) {
                        AppRoot(main, garage, racing)
                    } else {
                        // The cards that open dialogs, on their own so they can be found and tapped.
                        val g by garage.garage.collectAsStateWithLifecycle()
                        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            heatmapItem()
                            onThisDayItem(garage) {}
                            g?.let { car ->
                                specCardItem(car)
                                beforeYouBuyItem(car)
                                carBudgetItem(car.car.id, car.car.name)
                                warrantyItem(car.car.id, car.odometerKm)
                            }
                        }
                    }
                }
            }
        }
        settle()

        // The screen is up, so the app's words are attached: check they're in the language this run is about.
        assertEquals(if (french) "Essence" else "Fuel", txt(R.string.app_tab_fuel))
        assertEquals(if (french) "1,5" else "1.5", String.format(java.util.Locale.getDefault(), "%.1f", 1.5))
        // The other two ways the app reads its words: the Garage's own, and the plain-Kotlin logic's.
        assertEquals(if (french) "Fermer" else "Close", compose.activity.getString(R.string.gar_close))
        assertEquals(if (french) "30 jours" else "30 days", Words.get("lg_heatmap_month"))

        // Onboarding first, as on a new install: every step, by its own button.
        val onboardingButtons = listOf(R.string.app_onb_see_how, R.string.app_onb_set_up, R.string.app_not_now, R.string.app_continue, R.string.app_onb_start_driving).map { txt(it) }
        assertTrue(
            "A new install starts on onboarding (done=${app.getSharedPreferences("onboarding", 0).all}, location=${com.dannylombardo.gpstracker.tracking.Permissions.hasLocation(app)})",
            main.onboardingOpen.value,
        )
        var steps = 0
        while (main.onboardingOpen.value && steps++ < 12) {
            val label = onboardingButtons.firstOrNull { tapIfThere(it) }
            if (label == null) break
        }
        assertFalse("Onboarding should finish from its own buttons", main.onboardingOpen.value)

        // The four tabs and the sections inside them.
        for (tab in listOf(R.string.app_tab_fuel, R.string.app_tab_garage, R.string.app_tab_racing, R.string.app_tab_drives)) {
            mustTap(txt(tab))
            scrollThrough()
            when (tab) {
                R.string.app_tab_garage -> {
                    mustTap(txt(R.string.app_garage_stats))
                    scrollThrough()
                }
                R.string.app_tab_racing -> for (section in listOf(R.string.race_tab_data, R.string.race_tab_track, R.string.race_tab_live)) {
                    mustTap(txt(section))
                    scrollThrough()
                }
            }
        }

        // Pages that open over the tabs.
        open("openSettings", { main.openSettings() }, { main.closeSettings() })
        open("openAppearance", { main.openAppearance(0) }, { main.closeAppearance() })
        open("openCars", { main.openCars() }, { main.closeCars() })
        open("openHistory", { main.openHistory() }, { main.closeHistory() })
        open("openFuelHistory", { main.openFuelHistory() }, { main.closeFuelHistory() })
        open("openBin", { main.openBin() }, { main.closeBin() })
        open("openDay", { main.openDay(LocalDate.now()) }, { main.closeDay() })
        open("openFuelUp", { main.openFuelUp() }, { main.closeFuelUp() })
        open("openManualTrip", { main.openManualTrip() }, { main.closeManualTrip() })
        seeded?.tripIds?.forEach { id -> open("drive $id", { main.openTrip(id) }, { main.closeTrip() }) }
        // A drive that doesn't exist (deleted for good) has its own message.
        open("openTrip", { main.openTrip(9_999) }, { main.closeTrip() })

        // Every Garage page.
        val garagePages = listOf(
            GaragePage.Live, GaragePage.Spec, GaragePage.Maintenance, GaragePage.FuelPlanner, GaragePage.Score, GaragePage.Records,
            GaragePage.Places, GaragePage.Data, GaragePage.Lease, GaragePage.Costs, GaragePage.Glovebox, GaragePage.Energy,
            GaragePage.Tires, GaragePage.Gig, GaragePage.Drivers, GaragePage.Recalls, GaragePage.Privacy, GaragePage.MissedDrive,
            GaragePage.Routes, GaragePage.RoadTrips, GaragePage.RoadTripDetail(1),
            GaragePage.Wrapped(Recap.Period.Month(YearMonth.now())), GaragePage.Wrapped(Recap.Period.Year(LocalDate.now().year)),
        )
        for (page in garagePages) {
            open("Garage page $page", { garage.open(page) }, {
                assertEquals("The Garage should be showing $page", page, garage.page.value)
                garage.close()
            })
        }

        // Racing pages: the live timer with no session, a saved run and a lap session.
        open("open", { racing.open(RacingPage.Live) }, { racing.close() })
        open("open", { racing.open(RacingPage.Run(seeded?.runId ?: 1)) }, { racing.close() })
        open("open", { racing.open(RacingPage.Session(seeded?.sessionId ?: 1)) }, { racing.close() })

        // The dialogs behind the Garage's cards, found by the words the app itself would show.
        fun word(id: Int) = compose.activity.getString(id)
        stage = 1
        settle()
        reveal(word(R.string.gar_where_youve_driven))
        mustTap(word(R.string.gar_where_youve_driven))
        mustSee(word(R.string.gar_share_as_a_picture))
        mustTap(word(R.string.lg_heatmap_all))
        mustTap(word(R.string.lg_heatmap_month))
        close()

        reveal(word(R.string.gar_car_card))
        mustTap(word(R.string.gar_car_card))
        tapIfThere(word(R.string.gar_edit))
        mustSee(word(R.string.gar_vin))
        scrollThrough()
        close()

        reveal(word(R.string.gar_before_you_buy))
        mustTap(word(R.string.gar_before_you_buy))
        mustTap(word(R.string.gar_lease))
        mustTap(word(R.string.gar_cash))
        scrollThrough()
        close()

        reveal(word(R.string.gar_whole_car_budget))
        reveal(word(R.string.gar_warranty_coverage))
        // With nothing saved the section is one card that opens the form; with warranties, each row opens its own.
        // ("Powertrain" is the name the sample warranty was saved under, not one of the app's words.)
        if (tapIfThere("Powertrain")) mustSee(word(R.string.gar_edit_warranty)) else {
            reveal(word(R.string.gar_track_your_warranties))
            mustTap(word(R.string.gar_track_your_warranties))
            mustSee(word(R.string.gar_add_a_warranty))
        }
    }

    /** Shows a page, lets it draw, and hides it again; a crash says which page it was. */
    private fun open(name: String, show: () -> Unit, hide: () -> Unit) {
        try {
            show()
            settle()
            scrollThrough()
            hide()
            settle()
        } catch (e: Throwable) {
            throw AssertionError("Crashed on: $name", e)
        }
    }

    /** Taps the first tappable thing with exactly this [label]; false when there's none on screen. */
    private fun tapIfThere(label: String): Boolean {
        val node = compose.onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().firstOrNull() ?: return false
        // Its own tap action, not a touch at its middle: a row at the very edge of a list is
        // there for TalkBack and a finger alike, but a touch aimed at its centre can land outside the list.
        val tap = node.config.getOrNull(SemanticsActions.OnClick)?.action ?: return false
        compose.runOnUiThread { tap() }
        settle()
        return true
    }

    /**
     * Shows every row of the lists on screen, one row at a time, then goes back to the top.
     * Lists only build the rows that are in view, so without this the lower part of a long
     * page would never be drawn. (Pages that aren't lists draw everything at once anyway.)
     */
    private fun scrollThrough() {
        // The lists are asked directly rather than through the test rule: a refused request
        // there builds an error message out of the whole screen, which takes far too long.
        val lists = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).fetchSemanticsNodes().take(2)
        for (list in lists) {
            val scrollTo = list.config.getOrNull(SemanticsActions.ScrollToIndex)?.action ?: continue
            for (row in 1..MAX_ROWS) {
                // Asking for a row past the end is refused, which is how we know we've seen them all.
                val moved = runCatching { compose.runOnUiThread { scrollTo(row) } }.getOrDefault(false)
                if (!moved) break
                compose.mainClock.advanceTimeByFrame()
            }
            runCatching { compose.runOnUiThread { scrollTo(0) } }
        }
        settle()
    }

    /** Brings [text] into view in the list on screen, a row at a time, so it can be tapped. */
    private fun reveal(text: String) {
        fun there() = compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        if (there()) return
        val list = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex)).fetchSemanticsNodes().firstOrNull()
        val scrollTo = list?.config?.getOrNull(SemanticsActions.ScrollToIndex)?.action
        if (scrollTo != null) {
            for (row in 0..MAX_ROWS) {
                if (!runCatching { compose.runOnUiThread { scrollTo(row) } }.getOrDefault(false)) break
                compose.mainClock.advanceTimeByFrame()
                if (there()) break
            }
        }
        settle()
        assertTrue("\"$text\" should be somewhere on this page", there())
    }

    private fun mustTap(label: String) {
        if (tapIfThere(label)) return
        val onScreen = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().mapNotNull { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
        }
        throw AssertionError("Nothing to tap called \"$label\". Tappable now: $onScreen")
    }

    private fun mustSee(text: String) {
        assertTrue("\"$text\" should be on screen", compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty())
    }

    private fun close() {
        val button = compose.onAllNodes(hasContentDescription(compose.activity.getString(R.string.gar_close)) and hasClickAction()).fetchSemanticsNodes().firstOrNull()
        button?.config?.getOrNull(SemanticsActions.OnClick)?.action?.let { tap -> compose.runOnUiThread { tap() } }
        settle()
    }

    /** Lets the screen finish drawing and the databases (on their own threads) deliver what they have. */
    private fun settle() {
        // The clock is moved by hand: some screens (the live dash, the lap timer) redraw on
        // every frame for as long as they're open, so waiting for "nothing left to draw"
        // would never end. Half a second a step also carries the page slide-in animations.
        repeat(3) {
            compose.mainClock.advanceTimeBy(500)
            Thread.sleep(40)
            shadowOf(Looper.getMainLooper()).idle()
        }
        compose.mainClock.advanceTimeBy(500)
    }

    private class Seeded(val tripIds: List<Long>, val runId: Long, val sessionId: Long)

    /** A believable year of use: two cars, drives with routes, fill-ups, upkeep, costs, papers, runs and laps. */
    private fun seed(app: Application): Seeded = runBlocking {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        fun at(date: LocalDate, hour: Int = 9) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val db = AppDatabase.get(app)
        val carId = db.carDao().all().firstOrNull()?.id ?: db.carDao().insert(Car(name = "My car"))
        val second = db.carDao().insert(Car(name = "Track car"))

        // Drives: today, this week, a month ago, a year ago today, and older; one by someone else, one typed by hand.
        val days = listOf(0L, 1, 2, 5, 9, 20, 45, 100, 200, 300).map { today.minusDays(it) } + today.minusMonths(1) + today.minusYears(1)
        val tripIds = days.mapIndexed { i, date ->
            val start = at(date, 8 + i % 10)
            val id = db.tripDao().insertTrip(
                Trip(
                    startTime = start, endTime = start + (20 + i * 3) * 60_000L, distanceMeters = 8_000.0 + i * 4_500, topSpeedMetersPerSecond = 22.0 + i,
                    isMine = if (i == 3) false else true, carId = if (i == 4) second else carId,
                    purpose = if (i == 2) "BUSINESS" else null, purposeNote = if (i == 2) "Client visit" else null,
                ),
            )
            // A route heading north-east, a fix every 5 seconds.
            db.tripDao().insertPoints(
                (0 until 40).map { n ->
                    RoutePoint(tripId = id, time = start + n * 5_000L, latitude = 45.60 + n * 0.0004 + i * 0.001, longitude = -73.71 + n * 0.0005, accuracyMeters = 6f, speedMetersPerSecond = (4 + n % 20).toFloat())
                },
            )
            id
        }
        db.tripDao().insertTrip(
            Trip(startTime = at(today.minusDays(3), 18), endTime = at(today.minusDays(3), 19), distanceMeters = 42_000.0, isMine = true, carId = carId, isManual = true, fromPlace = "Laval", toPlace = "Mirabel"),
        )
        // In Recently deleted.
        db.tripDao().insertTrip(Trip(startTime = at(today.minusDays(4)), endTime = at(today.minusDays(4)) + 600_000, distanceMeters = 3_000.0, carId = carId, deletedAt = System.currentTimeMillis()))

        listOf(280L, 200, 120, 60, 25, 4).forEachIndexed { i, back ->
            db.fuelUpDao().insert(
                FuelUp(time = at(today.minusDays(back), 17), litres = 38.0 + i, pricePerLitre = 1.55 + i * 0.03, isFullTank = i != 2, stationName = if (i % 2 == 0) "Costco Laval" else "Shell Vimont", carId = carId),
            )
        }

        val garageDao = GarageDatabase.get(app).dao()
        garageDao.saveSpec(CarSpec(carId = carId, make = "BMW", model = "M2", year = 2020, engine = "3.0L I6 turbo", horsepower = 405, fuelTankLitres = 52.0, odometerKm = 61_000.0, odometerSetAt = at(today.minusDays(250)), plate = "X1Y 2Z3"))
        val oil = garageDao.insertItem(MaintenanceItem(carId = carId, name = "Oil change", kind = "OIL", intervalKm = 8_000, intervalMonths = 12, lastDoneAt = at(today.minusMonths(11))))
        garageDao.insertItem(MaintenanceItem(carId = carId, name = "Brake inspection", kind = "BRAKES", intervalKm = 20_000, lastDoneAt = at(today.minusMonths(3))))
        garageDao.insertLog(MaintenanceLog(itemId = oil, carId = carId, name = "Oil change", time = at(today.minusMonths(11)), cost = 129.0, odometerKm = 60_500.0, note = "0W-30"))
        garageDao.savePlace(SavedPlace(name = "Home", latitude = 45.60, longitude = -73.71, kind = "HOME"))
        garageDao.saveInsights(
            tripIds.mapIndexed { i, id ->
                DriveInsight(
                    tripId = id, version = DriveAnalysis.VERSION, startLat = 45.60 + i * 0.001, startLon = -73.71, endLat = 45.6156 + i * 0.001, endLon = -73.6905,
                    score = 96 - i * 4, hardBrakes = i % 3, hardAccels = i % 2, secondsOver120 = i * 20L, nightMillis = if (i == 5) 600_000 else 0,
                    best0to100Millis = if (i == 1) 6_200 else null,
                )
            },
        )

        val ownership = db.ownershipDao()
        ownership.saveExpense(CarExpense(carId = carId, category = ExpenseCategory.INSURANCE.name, amount = 118.0, time = at(today.minusMonths(8)), monthly = true))
        ownership.saveExpense(CarExpense(carId = carId, category = ExpenseCategory.REGISTRATION.name, amount = 240.0, time = at(today.minusMonths(7))))
        ownership.saveExpense(CarExpense(carId = carId, category = ExpenseCategory.PARKING.name, amount = 14.0, time = at(today.minusDays(2)), note = "Downtown"))
        ownership.saveLease(CarLease(carId = carId, startTime = at(today.minusMonths(10)), endTime = at(today.plusMonths(26)), yearlyKm = 20_000.0, feePerKm = 0.15))
        ownership.saveGlovebox(Glovebox(carId = carId, insurer = "Desjardins", policyNumber = "A-123", insuranceRenewal = at(today.plusDays(20)), registrationExpiry = at(today.plusMonths(5))))

        WarrantyPrefs.save(
            app,
            listOf(
                WarrantyItem(1, carId, "Powertrain", today.plusYears(2), 100_000.0),
                WarrantyItem(2, carId, "Tires", today.plusDays(12), null),
                WarrantyItem(3, carId, "Paint", today.minusDays(40), null),
            ),
        )
        SpecExtrasPrefs.save(app, carId, SpecExtras(vin = "WBA1J7C50KV123456", tireSize = "245/35 R19", oilGrade = "0W-30", oilCapacityLitres = "6.5", wiperDriver = "22\"", wiperPassenger = "18\""))
        CustomRunPrefs.save(app, listOf(CustomRun(MetricKind.Speed, 0.0, 80.0, CustomRun.KMH_UNIT), CustomRun(MetricKind.Range, 50.0, 80.0, CustomRun.MPH_UNIT)))

        val racing = RacingDatabase.get(app).dao()
        // Two standing-start runs at a steady pull, ten trace points a second.
        fun trace(accel: Double) = (0..120).map { n -> TracePoint(n / 10.0, accel * n / 10, accel * (n / 10.0) * (n / 10.0) / 2) }
        var runId = 0L
        listOf(4.4, 4.9).forEachIndexed { i, accel ->
            runId = racing.insertRun(
                RaceRun(
                    startedAt = at(today.minusDays(6L - i), 20), carId = carId, mode = "drag", rollout = i == 1,
                    metrics = RacingCodec.metrics(listOf(Metric("0-100kmh", 27.78 / accel, 27.78, 88.0), Metric("0-60mph", 26.82 / accel, 26.82, 80.0), Metric("60ft", 2.4 - i * 0.1, 15.0, 18.3))),
                    trace = RacingCodec.trace(trace(accel)), peakSpeed = accel * 12, peakG = accel / 9.81, gradePercent = 0.4, gpsHz = 9.8,
                    speedAccuracy = 0.2, accuracy = 3.1, satellites = 21, accelUsed = true, distance = accel * 72, duration = 12.0,
                ),
            )
        }
        val trackId = racing.insertTrack(RaceTrack(name = "ICAR Mirabel", lat = 45.6812, lon = -74.029, bearing = null, halfWidth = 40.0, bestLapTime = 81.2, createdAt = at(today.minusDays(30))))
        val sessionId = racing.insertSession(LapSession(trackId = trackId, startedAt = at(today.minusDays(30), 13), endedAt = at(today.minusDays(30), 14), carId = carId))
        listOf(84.31, 81.2, 82.05).forEachIndexed { i, time ->
            racing.insertLap(LapRecord(sessionId = sessionId, trackId = trackId, number = i + 1, time = time, sectors = "40.1;${time - 40.1}", topSpeed = 44.0, minSpeed = 12.0, finishedAt = at(today.minusDays(30), 13) + (i + 1) * 90_000L))
        }
        Seeded(tripIds.take(3) + tripIds.last(), runId, sessionId)
    }

    private companion object {
        /** Android's biggest font size setting (200%). */
        const val LARGEST_FONT = 2f

        /** More rows than any list in the sample data has. */
        const val MAX_ROWS = 80
    }
}
