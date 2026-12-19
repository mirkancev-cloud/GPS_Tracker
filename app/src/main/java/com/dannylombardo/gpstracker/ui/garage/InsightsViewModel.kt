package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.CarStats
import com.dannylombardo.gpstracker.data.FuelUpRepository
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.Co2
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.GasPrices
import com.dannylombardo.gpstracker.garage.SafeStreak
import com.dannylombardo.gpstracker.garage.ScoreTrends
import com.dannylombardo.gpstracker.garage.WinterTirePrefs
import com.dannylombardo.gpstracker.garage.WinterTires
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId

/** The week-by-week score, its trend and the tip that goes with it. */
data class ScoreTrend(
    val weeks: List<ScoreTrends.Week>,
    /** Points up (or down) from the first to the latest week with a score. */
    val change: Int?,
    val tip: ScoreTrends.Tip?,
)

/**
 * The insight cards' numbers: score trend and tip, the safe-driving streak, gas price
 * history, CO2, and the winter tire card. Kept apart from [GarageViewModel] so these
 * features stay in their own files; it reads the same repositories and works everything
 * out off the main thread whenever the drives or fill-ups change.
 */
class InsightsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.also { GarageText.attach(it) }
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val trips = TripRepository.get(application).observeFinishedTrips()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val fuelUps = FuelUpRepository.get(application).observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val cars = CarRepository.get(application).observeAll()
    private val garage = GarageRepository.get(application)
    private val insights = garage.insights.map { list -> list.associateBy { it.tripId } }.flowOn(Dispatchers.Default)

    val scoreTrend: StateFlow<ScoreTrend?> = combine(trips, insights) { trips, insights ->
        val today = LocalDate.now(zone)
        val scored = ScoreTrends.scored(trips, insights)
        val weeks = ScoreTrends.weekly(scored, today, zone)
        ScoreTrend(weeks, ScoreTrends.change(weeks), ScoreTrends.tip(ScoreTrends.recent(scored, today, zone)))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val streak: StateFlow<SafeStreak.Summary?> = combine(trips, insights) { trips, insights ->
        SafeStreak.of(trips, insights, zone, LocalDate.now(zone))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Each car's fuel economy and fuel type, for working out CO2. */
    val carFuel: StateFlow<Map<Long, Co2.CarFuel>> = combine(cars, fuelUps, trips, garage.specs) { cars, fuelUps, trips, specs ->
        val economy = CarStats.economyByCar(cars, fuelUps, trips)
        // The app has no rated L/100km yet; Co2 is ready for one if the spec sheet ever gets it.
        cars.associate { car -> car.id to Co2.CarFuel(economy[car.id], Co2.fuelOf(specs.firstOrNull { it.carId == car.id })) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Your own driving's CO2 for the last few months, every car together. */
    val co2Months: StateFlow<List<Co2.Month>> = combine(trips, carFuel) { trips, cars ->
        Co2.byMonth(trips, cars, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** [carId]'s price history (every car's when null), since different cars can take different grades. */
    fun gasPrices(carId: Long?): Flow<GasPrices.Summary?> =
        fuelUps.map { list -> GasPrices.of(CarStats.fuelUpsFor(list, carId), zone) }.flowOn(Dispatchers.Default)

    private val _winterEnabled = MutableStateFlow(WinterTirePrefs.isEnabled(application))
    val winterEnabled: StateFlow<Boolean> = _winterEnabled.asStateFlow()
    private val _winterDismissed = MutableStateFlow(WinterTirePrefs.dismissedSeason(application))

    /** The winter tire card to show now, if any. */
    val winterTires: StateFlow<WinterTires.Reminder?> = combine(_winterEnabled, _winterDismissed) { enabled, dismissed ->
        WinterTires.visible(LocalDate.now(zone), enabled, dismissed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Hides this season's card; the next window shows again. */
    fun dismissWinterTires(reminder: WinterTires.Reminder) {
        WinterTirePrefs.setDismissedSeason(app, reminder.seasonKey)
        _winterDismissed.value = reminder.seasonKey
    }

    /** Saves the insurance-ready summary for [range] to [uri], then says how it went. */
    fun exportInsuranceReport(range: com.dannylombardo.gpstracker.garage.PdfReport.Range, uri: android.net.Uri) {
        viewModelScope.launch {
            val message = try {
                val summary = com.dannylombardo.gpstracker.garage.InsuranceReport.summarise(
                    TripRepository.get(app).observeFinishedTrips().first(), insights.first(), range.from, range.until, zone,
                )
                com.dannylombardo.gpstracker.garage.InsuranceReportPdf.write(app, uri, range.title, summary)
                gs(R.string.gar_summary_saved)
            } catch (e: Exception) {
                e.message ?: gs(R.string.gar_something_went_wrong)
            }
            android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun setWinterEnabled(on: Boolean) {
        WinterTirePrefs.setEnabled(app, on)
        _winterEnabled.value = on
    }
}
