package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.FuelUpRepository
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.AutoBackup
import com.dannylombardo.gpstracker.garage.AccountantPack
import com.dannylombardo.gpstracker.garage.Backup
import com.dannylombardo.gpstracker.garage.BusinessRoutes
import com.dannylombardo.gpstracker.garage.BusinessRoutesStore
import com.dannylombardo.gpstracker.garage.LogbookCompleteness
import com.dannylombardo.gpstracker.garage.RoadTrip
import com.dannylombardo.gpstracker.garage.RoadTripStore
import com.dannylombardo.gpstracker.garage.RoadTrips
import com.dannylombardo.gpstracker.garage.RouteLegs
import com.dannylombardo.gpstracker.garage.RouteRecords
import com.dannylombardo.gpstracker.garage.CarSpec
import com.dannylombardo.gpstracker.garage.CsvExport
import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.garage.Logbook
import com.dannylombardo.gpstracker.garage.DriveInsight
import com.dannylombardo.gpstracker.garage.FuelPlan
import com.dannylombardo.gpstracker.garage.GaragePrefs
import com.dannylombardo.gpstracker.garage.GarageReminders
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.GarageWidget
import com.dannylombardo.gpstracker.garage.Maintenance
import com.dannylombardo.gpstracker.garage.MaintenanceItem
import com.dannylombardo.gpstracker.garage.MaintenanceLog
import com.dannylombardo.gpstracker.garage.OdometerLog
import com.dannylombardo.gpstracker.data.OdometerReading
import com.dannylombardo.gpstracker.data.CarLease
import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.Glovebox
import com.dannylombardo.gpstracker.garage.LeasePlan
import com.dannylombardo.gpstracker.garage.TrueCost
import com.dannylombardo.gpstracker.garage.BackupPrefs
import com.dannylombardo.gpstracker.garage.DriverSummary
import com.dannylombardo.gpstracker.garage.Recalls
import com.dannylombardo.gpstracker.garage.ResaleReport
import com.dannylombardo.gpstracker.garage.FleetLogbook
import com.dannylombardo.gpstracker.garage.ChargeEconomy
import com.dannylombardo.gpstracker.garage.TireLog
import com.dannylombardo.gpstracker.garage.GigProfit
import com.dannylombardo.gpstracker.garage.DriverTotals
import com.dannylombardo.gpstracker.garage.MaintenanceKind
import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.Powertrain
import com.dannylombardo.gpstracker.data.TireSet
import com.dannylombardo.gpstracker.data.TireTread
import com.dannylombardo.gpstracker.data.Income
import com.dannylombardo.gpstracker.data.HouseholdDriver
import com.dannylombardo.gpstracker.garage.Parking
import com.dannylombardo.gpstracker.garage.PdfReport
import com.dannylombardo.gpstracker.garage.PlaceKind
import com.dannylombardo.gpstracker.garage.PrivacyData
import com.dannylombardo.gpstracker.garage.Places
import com.dannylombardo.gpstracker.garage.Recap
import com.dannylombardo.gpstracker.garage.Records
import com.dannylombardo.gpstracker.garage.SavedPlace
import com.dannylombardo.gpstracker.tracking.DriveState
import com.dannylombardo.gpstracker.tracking.DriveTrackingService
import com.dannylombardo.gpstracker.tracking.LiveDrive
import com.dannylombardo.gpstracker.tracking.TrackingPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The pages the Garage opens over the tabs. */
sealed interface GaragePage {
    data object Live : GaragePage
    data object Spec : GaragePage
    data object Maintenance : GaragePage
    data object FuelPlanner : GaragePage
    data object Score : GaragePage
    data object Records : GaragePage
    data object Places : GaragePage
    data object Data : GaragePage
    data object Lease : GaragePage
    data object Costs : GaragePage
    data object Glovebox : GaragePage
    data object Energy : GaragePage
    data object Tires : GaragePage
    data object Gig : GaragePage
    data object Drivers : GaragePage
    data object Recalls : GaragePage
    data object Fleet : GaragePage
    data object Privacy : GaragePage
    data object MissedDrive : GaragePage
    data object Routes : GaragePage
    data object Obd : GaragePage
    data object RoadTrips : GaragePage
    data class RoadTripDetail(val id: Long) : GaragePage
    data class Wrapped(val period: Recap.Period) : GaragePage
}

/** One car's garage card: its spec sheet, odometer and fuel range. */
data class CarGarage(
    val car: Car,
    val spec: CarSpec?,
    val odometerKm: Double,
    val trackedKm: Double,
    val driveCount: Int,
    val economy: FuelEconomy.Summary,
    val range: FuelPlan.Range?,
    val maintenance: List<Maintenance.Status>,
    val maintenanceSpent: Double,
    val mileage: com.dannylombardo.gpstracker.garage.Mileage.Summary,
)

/** A drive with its score, for the driving score page. */
data class ScoredDrive(val trip: Trip, val insight: DriveInsight)

data class ScoreSummary(
    val weekAverage: Int?,
    val lastWeekAverage: Int?,
    val allTimeAverage: Int?,
    val recent: List<ScoredDrive>,
    val weekHardBrakes: Int,
    val weekHardAccels: Int,
    val weekMinutesOver120: Long,
    val weekNightShare: Double,
)

@OptIn(kotlinx.coroutines.FlowPreview::class)
class GarageViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.also { GarageText.attach(it) }

    // Declared up here because the init block below starts loading it straight away.
    private val _fleet = MutableStateFlow<List<FleetLogbook.File>>(emptyList())
    private val repo = GarageRepository.get(application)
    private val zone: ZoneId get() = ZoneId.systemDefault()

    private val trips = TripRepository.get(application).observeFinishedTrips()
    private val fuelUps = FuelUpRepository.get(application).observeAll()
    val cars: StateFlow<List<Car>> = CarRepository.get(application).observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _carPick = MutableStateFlow(TrackingPrefs.activeCarId(application))

    /** The car the Garage is showing. */
    val carId: StateFlow<Long?> = combine(cars, _carPick) { cars, picked ->
        (cars.firstOrNull { it.id == picked } ?: cars.firstOrNull())?.id
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val insightMap = repo.insights.map { list -> list.associateBy { it.tripId } }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val specs = repo.specs.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val logs = repo.logs.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val items = repo.items.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val savedPlaces = repo.places.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allTrips: StateFlow<List<Trip>> = trips.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val allFuelUps: StateFlow<List<FuelUp>> = fuelUps.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val live: StateFlow<LiveDrive?> = DriveState.live

    val garage: StateFlow<CarGarage?> = combine(
        combine(cars, carId, specs) { c, id, s -> Triple(c, id, s) },
        allTrips,
        allFuelUps,
        items,
        logs,
    ) { (cars, id, specs), trips, fuelUps, items, logs ->
        val car = cars.firstOrNull { it.id == id } ?: return@combine null
        val spec = specs.firstOrNull { it.carId == car.id }
        val carTrips = trips.filter { it.carId == car.id && it.countsForCar }
        val economy = FuelEconomy.summarise(fuelUps.filter { it.carId == car.id }, carTrips)
        val now = System.currentTimeMillis()
        CarGarage(
            car = car,
            spec = spec,
            odometerKm = Maintenance.odometerKm(spec, trips, car.id),
            trackedKm = carTrips.sumOf { it.distanceMeters } / 1000,
            driveCount = carTrips.size,
            economy = economy,
            range = FuelPlan.range(spec?.fuelTankLitres, economy.averageLitresPer100Km, economy.distanceSinceLastFullMeters?.div(1000), FuelPlan.litresAddedSinceLastFull(economy.fuelUps)),
            maintenance = Maintenance.statuses(items.filter { it.carId == car.id }, trips, now, zone),
            maintenanceSpent = logs.filter { it.carId == car.id }.sumOf { it.cost ?: 0.0 },
            mileage = com.dannylombardo.gpstracker.garage.Mileage.of(carTrips, zone, LocalDate.now(zone)),
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Where the Garage's car was left: the end of its latest recorded drive, from the drive's
     * analysis or, until that's done, its last GPS point. Null while driving or once it's old.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val parked: StateFlow<Parking.Spot?> = combine(
        allTrips,
        carId,
        insightMap,
        live.map { it != null }.distinctUntilChanged(),
    ) { trips, id, insights, recording ->
        Parking.lastDrive(trips, id, System.currentTimeMillis(), recording)?.let { it to insights[it.id] }
    }.mapLatest { found ->
        val (trip, insight) = found ?: return@mapLatest null
        val end = trip.endTime ?: return@mapLatest null
        if (insight?.endLat != null && insight.endLon != null) {
            Parking.Spot(trip.id, insight.endLat, insight.endLon, end)
        } else {
            TripRepository.get(app).lastPoint(trip.id)?.let { Parking.Spot(trip.id, it.latitude, it.longitude, end) }
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val odometerDao = com.dannylombardo.gpstracker.data.AppDatabase.get(application).odometerDao()

    /** Every odometer reading you've typed in, newest first. */
    val odometerReadings: StateFlow<List<OdometerReading>> = odometerDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val ownership = com.dannylombardo.gpstracker.data.AppDatabase.get(application).ownershipDao()

    /** The Garage car's lease, if it has one. */
    val lease: StateFlow<CarLease?> = combine(ownership.observeLeases(), carId) { all, id -> all.firstOrNull { it.carId == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val leaseStatus: StateFlow<LeasePlan.Status?> = combine(lease, allTrips) { l, trips ->
        l?.let { LeasePlan.status(it, trips, System.currentTimeMillis()) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The Garage car's other costs, newest first. */
    val expenses: StateFlow<List<CarExpense>> = combine(ownership.observeExpenses(), carId) { all, id -> all.filter { it.carId == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val wave4 = com.dannylombardo.gpstracker.data.AppDatabase.get(application).wave4Dao()

    /** Every car's charges, newest first. */
    val allCharges: StateFlow<List<Charge>> = wave4.observeCharges().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The Garage car itself, for what powers it and its home electricity rate. */
    val car: StateFlow<Car?> = combine(cars, carId) { c, id -> c.firstOrNull { it.id == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The Garage car's charges and real kWh/100km. */
    private val _phevGas = MutableStateFlow(0)

    /** A plug-in hybrid's gas-only L/100km, used to take its gas kilometres out of the kWh/100km. */
    fun phevGasLitresPer100(carId: Long): Double? = BackupPrefs.phevGasLitresPer100(app, carId)

    fun setPhevGasLitresPer100(carId: Long, value: Double?) {
        BackupPrefs.setPhevGasLitresPer100(app, carId, value)
        _phevGas.value++
    }

    val chargeSummary: StateFlow<ChargeEconomy.Summary?> = combine(allCharges, car, allTrips, allFuelUps, _phevGas) { charges, car, trips, fuel, _ ->
        car ?: return@combine null
        val mine = charges.filter { it.carId == car.id }
        val drives = trips.filter { it.carId == car.id }
        if (car.power == Powertrain.PLUG_IN_HYBRID) {
            // Without the gas-only figure the electric kilometres can't be told apart, so nothing is measured.
            val gas = BackupPrefs.phevGasLitresPer100(app, car.id)
                ?: return@combine ChargeEconomy.Summary(emptyList(), mine.sortedBy { it.time })
            ChargeEconomy.summarise(mine, drives, ChargeEconomy.gasKmFromFuel(fuel.filter { it.carId == car.id }, gas))
        } else {
            ChargeEconomy.summarise(mine, drives)
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setPowertrain(carId: Long, powertrain: Powertrain) = viewModelScope.launch { wave4.setPowertrain(carId, powertrain.name) }

    fun setHomeRate(carId: Long, rate: Double?) = viewModelScope.launch { wave4.setHomeRate(carId, rate) }

    /** Adds a new charge, or saves the changes to one already logged. */
    fun addCharge(charge: Charge) = viewModelScope.launch { if (charge.id == 0L) wave4.addCharge(charge) else wave4.updateCharge(charge) }

    fun deleteCharge(id: Long) = viewModelScope.launch { wave4.deleteCharge(id) }

    private val everyTireSet = wave4.observeTireSets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The Garage car's tire sets. */
    val tireSets: StateFlow<List<TireSet>> = combine(everyTireSet, carId) { all, id -> all.filter { it.carId == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val treads: StateFlow<List<TireTread>> = wave4.observeTreads().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun saveTireSet(set: TireSet) = viewModelScope.launch { wave4.saveTireSet(set) }

    fun deleteTireSet(id: Long) = viewModelScope.launch {
        wave4.deleteTreads(id)
        wave4.deleteTireSet(id)
    }

    fun addTread(setId: Long, depthMm: Double) = viewModelScope.launch {
        wave4.addTread(TireTread(setId = setId, time = System.currentTimeMillis(), depthMm = depthMm))
    }

    /** Puts a set on the car: banks the outgoing set's km, and ticks off the seasonal tire swap in Upkeep. */
    fun mountTireSet(set: TireSet) = viewModelScope.launch {
        val now = System.currentTimeMillis()
        wave4.saveTireSets(TireLog.mount(everyTireSet.value, set.id, allTrips.value, now))
        items.value.firstOrNull { it.carId == set.carId && it.kind == MaintenanceKind.TIRE_SWAP.name }
            ?.let { markDone(it, now, null, gs(R.string.gar_mounted, set.name)) }
    }

    val incomes: StateFlow<List<Income>> = wave4.observeIncomes().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun addIncome(income: Income) = viewModelScope.launch { wave4.addIncome(income) }

    fun deleteIncome(id: Long) = viewModelScope.launch { wave4.deleteIncome(id) }

    private val everyExpense = ownership.observeExpenses().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Income against the business share of costs for a period, all cars together. */
    fun gigSummary(from: Long, until: Long): GigProfit.Summary =
        GigProfit.summarise(from, until, incomes.value, allTrips.value, allFuelUps.value, allCharges.value, logs.value, everyExpense.value, zone)

    /** A named driver's summary for the week starting [weekStart], made only when asked for. */
    fun driverWeek(driver: HouseholdDriver, weekStart: LocalDate): DriverSummary.Week =
        DriverSummary.week(driver.id, driver.name, allTrips.value, insightMap.value, weekStart, zone)

    /** The buyer's history report for the Garage car: totals and dates only, no places or routes. */
    fun exportResaleReport(uri: Uri) = runFileJob(gs(R.string.gar_making_the_history_report)) {
        val g = garage.value ?: error(gs(R.string.gar_pick_a_car_first))
        val now = System.currentTimeMillis()
        val report = ResaleReport.build(g.car, g.spec, odometerReadings.value, logs.value, allTrips.value, g.economy, g.odometerKm.takeIf { g.spec?.odometerKm != null }, now, zone)
        ResaleReport.write(app, uri, report)
        gs(R.string.gar_report_saved)
    }

    private val _recalls = MutableStateFlow(0)

    /** Bumps whenever a recall check finishes or its switch changes, so the screen re-reads. */
    val recallsChanged: StateFlow<Int> = _recalls.asStateFlow()

    fun setRecallsEnabled(on: Boolean) {
        Recalls.setEnabled(app, on)
        _recalls.value++
        if (on) checkRecalls(force = false)
    }

    /** Asks Transport Canada's database about the Garage car, if the check is on and due. */
    fun checkRecalls(force: Boolean) = viewModelScope.launch {
        val g = garage.value ?: return@launch
        val outcome = Recalls.check(app, g.car.id, g.spec, force)
        if (outcome is Recalls.Outcome.Found && outcome.fresh.isNotEmpty()) {
            GarageReminders.recallFound(app, g.car.id, g.spec?.title ?: g.car.name, outcome.fresh.size)
        }
        _recallOutcome.value = outcome
        _recalls.value++
    }

    private val _recallOutcome = MutableStateFlow<Recalls.Outcome?>(null)
    val recallOutcome: StateFlow<Recalls.Outcome?> = _recallOutcome.asStateFlow()

    val drivers: StateFlow<List<HouseholdDriver>> = wave4.observeDrivers().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val driverTotals: StateFlow<List<DriverTotals.Row>> = combine(allTrips, drivers) { trips, d -> DriverTotals.of(trips, d) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun addDriver(name: String) = viewModelScope.launch { wave4.addDriver(HouseholdDriver(name = name.trim())) }

    fun deleteDriver(id: Long) = viewModelScope.launch {
        wave4.clearDriver(id)
        wave4.deleteDriver(id)
    }

    val trueCost: StateFlow<TrueCost.Summary?> = combine(
        combine(carId, allCharges) { id, c -> id to c },
        ownership.observeExpenses(),
        allFuelUps,
        logs,
        allTrips,
    ) { (id, charges), exp, fuel, logs, trips ->
        id?.let { TrueCost.summarise(it, exp, fuel, logs, trips, System.currentTimeMillis(), zone, charges) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val glovebox: StateFlow<Glovebox?> = combine(ownership.observeGloveboxes(), carId) { all, id -> all.firstOrNull { it.carId == id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun saveLease(lease: CarLease) = viewModelScope.launch { ownership.saveLease(lease) }

    fun deleteLease(carId: Long) = viewModelScope.launch { ownership.deleteLease(carId) }

    fun saveExpense(expense: CarExpense) = viewModelScope.launch { ownership.saveExpense(expense) }

    fun deleteExpense(id: Long) = viewModelScope.launch { ownership.deleteExpense(id) }

    /** Saves the glovebox; a changed date gets its reminders afresh because the marks carry the date. */
    fun saveGlovebox(box: Glovebox) = viewModelScope.launch { ownership.saveGlovebox(box) }

    /** Takes a paper's photo out of the glovebox and deletes its file. */
    fun removeGloveboxPhoto(box: Glovebox, name: String) = viewModelScope.launch {
        ownership.saveGlovebox(box.copy(photos = (box.photoFiles - name).joinToString(",").ifEmpty { null }))
        withContext(Dispatchers.IO) { com.dannylombardo.gpstracker.data.Receipts.delete(app, name) }
    }

    private val _odometerDismissals = MutableStateFlow(0)

    /** The Garage car's New Year odometer question, when it's due: the car and the year starting. */
    val odometerPrompt: StateFlow<Pair<Car, Int>?> = combine(
        combine(cars, carId) { c, id -> c.firstOrNull { it.id == id } },
        odometerReadings,
        allTrips,
        _odometerDismissals,
    ) { car, readings, trips, _ ->
        car ?: return@combine null
        OdometerLog.promptFor(
            today = LocalDate.now(zone),
            carId = car.id,
            readings = readings,
            hasDrives = trips.any { it.carId == car.id && it.countsForCar },
            dismissedYear = GaragePrefs.odometerDismissedYear(app, car.id),
            zone = zone,
        )?.let { car to it }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun addOdometerReading(carId: Long, time: Long, km: Double) = viewModelScope.launch {
        odometerDao.insert(OdometerReading(carId = carId, time = time, km = km))
    }

    fun deleteOdometerReading(id: Long) = viewModelScope.launch { odometerDao.delete(id) }

    /** "Not now" on the New Year odometer question: not asked again for that New Year. */
    fun dismissOdometerPrompt(carId: Long, year: Int) {
        GaragePrefs.setOdometerDismissedYear(app, carId, year)
        _odometerDismissals.value++
    }

    private val _budgetAmount = MutableStateFlow(GaragePrefs.monthlyBudget(application))
    val budgetAmount: StateFlow<Double?> = _budgetAmount.asStateFlow()

    /** This month's fuel budget across every car. */
    val budget: StateFlow<FuelPlan.Budget?> = combine(allFuelUps, _budgetAmount, allCharges) { fuelUps, amount, charges ->
        amount?.let { FuelPlan.budget(fuelUps, it, LocalDate.now(zone), zone, charges) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** This month's spend even without a budget set. */
    val monthSpent: StateFlow<Double> = combine(allFuelUps, allCharges) { list, charges ->
        val month = YearMonth.now(zone)
        fun thisMonth(ms: Long) = YearMonth.from(java.time.Instant.ofEpochMilli(ms).atZone(zone)) == month
        list.filter { thisMonth(it.time) }.sumOf { it.totalCost } + charges.filter { thisMonth(it.time) }.sumOf { it.cost }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    val prices: StateFlow<FuelPlan.Prices?> = combine(allFuelUps, carId) { list, id ->
        FuelPlan.prices(list.filter { it.carId == id }, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val score: StateFlow<ScoreSummary?> = combine(allTrips, insightMap) { trips, insights ->
        val mine = trips.filter { it.countsAsMine }
        val scored = mine.mapNotNull { t -> insights[t.id]?.takeIf { it.score != null }?.let { ScoredDrive(t, it) } }
        val weekStart = com.dannylombardo.gpstracker.data.WeeklySummary.weekStartOf(LocalDate.now(zone))
        val from = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val lastFrom = weekStart.minusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val week = scored.filter { it.trip.startTime >= from }
        val lastWeek = scored.filter { it.trip.startTime in lastFrom until from }
        val weekTrips = mine.filter { it.startTime >= from }
        val weekMillis = weekTrips.sumOf { (it.endTime ?: it.startTime) - it.startTime }.coerceAtLeast(1)
        fun avg(list: List<ScoredDrive>): Int? {
            // Weighted by distance, so a long smooth drive counts more than a short hop.
            val km = list.sumOf { it.trip.distanceMeters }
            return if (list.isEmpty() || km <= 0) null else (list.sumOf { it.insight.score!! * it.trip.distanceMeters } / km).toInt()
        }
        ScoreSummary(
            weekAverage = avg(week),
            lastWeekAverage = avg(lastWeek),
            allTimeAverage = avg(scored),
            recent = scored.sortedByDescending { it.trip.startTime }.take(30),
            weekHardBrakes = weekTrips.sumOf { insights[it.id]?.hardBrakes ?: 0 },
            weekHardAccels = weekTrips.sumOf { insights[it.id]?.hardAccels ?: 0 },
            weekMinutesOver120 = weekTrips.sumOf { insights[it.id]?.secondsOver120 ?: 0 } / 60,
            weekNightShare = weekTrips.sumOf { insights[it.id]?.nightMillis ?: 0 }.toDouble() / weekMillis,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val bests: StateFlow<Records.Bests?> = combine(allTrips, insightMap) { trips, insights ->
        Records.bests(trips, insights, zone, LocalDate.now(zone))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val badges: StateFlow<List<Records.Badge>> = combine(allTrips, insightMap, allFuelUps, logs, bests) { trips, insights, fuelUps, logs, bests ->
        if (bests == null) emptyList() else Records.badges(trips, insights, fuelUps, logs.size, bests, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** All-time fun facts for the Stats tab. */
    val funStats: StateFlow<com.dannylombardo.gpstracker.garage.FunStats.Summary?> = combine(allTrips, allFuelUps) { trips, fuelUps ->
        com.dannylombardo.gpstracker.garage.FunStats.of(trips, fuelUps, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val places: StateFlow<Places.Summary?> = combine(allTrips, insightMap, savedPlaces) { trips, insights, saved ->
        Places.summarise(trips.filter { it.countsAsMine }, insights, saved, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** "Home → Work" names for drives that start or end at a named place, by trip id. */
    val driveLabels: StateFlow<Map<Long, String>> = combine(allTrips, insightMap, places) { trips, insights, summary ->
        if (summary == null) emptyMap() else Places.driveLabels(trips, insights, summary.places)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Months and years with drives, newest first, for the recap picker. */
    val recapPeriods: StateFlow<Pair<List<YearMonth>, List<Int>>> = allTrips.map { Recap.periodsWithDrives(it, zone) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList<YearMonth>() to emptyList())

    fun recap(period: Recap.Period): StateFlow<Recap?> =
        combine(allTrips, allFuelUps, insightMap, places) { trips, fuelUps, insights, places ->
            Recap.of(period, trips, fuelUps, insights, places, zone)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _tabRequests = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /** Fires when something (a notification, the widget) asks for the Garage tab. */
    val tabRequests = _tabRequests.receiveAsFlow()

    /** Opens the app on the Garage tab, or straight onto the live dash. */
    fun handleOpen(what: String?) {
        when (what) {
            com.dannylombardo.gpstracker.garage.GarageIntents.GARAGE -> {
                _page.value = null
                _tabRequests.trySend(Unit)
            }
            com.dannylombardo.gpstracker.garage.GarageIntents.LIVE -> {
                _tabRequests.trySend(Unit)
                _page.value = GaragePage.Live
            }
            com.dannylombardo.gpstracker.garage.GarageIntents.DATA -> {
                _tabRequests.trySend(Unit)
                _page.value = GaragePage.Data
            }
        }
    }

    private val _page = MutableStateFlow<GaragePage?>(null)
    val page: StateFlow<GaragePage?> = _page.asStateFlow()

    private val _lowFuelReminder = MutableStateFlow(GaragePrefs.lowFuelReminder(application))
    val lowFuelReminder: StateFlow<Boolean> = _lowFuelReminder.asStateFlow()
    private val _maintenanceReminder = MutableStateFlow(GaragePrefs.maintenanceReminder(application))
    val maintenanceReminder: StateFlow<Boolean> = _maintenanceReminder.asStateFlow()
    private val _budgetAlert = MutableStateFlow(GaragePrefs.budgetAlert(application))
    val budgetAlert: StateFlow<Boolean> = _budgetAlert.asStateFlow()
    private val _keepScreenOn = MutableStateFlow(GaragePrefs.keepScreenOnWhileLive(application))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _busy = MutableStateFlow<String?>(null)

    /** What's being saved or loaded right now, for a spinner. */
    val busy: StateFlow<String?> = _busy.asStateFlow()

    init {
        // Score any drives that haven't been yet, whenever the list of drives changes.
        viewModelScope.launch {
            allTrips.debounce(500).collect {
                repo.analysePending(it)
                GarageWidget.requestUpdate(app)
            }
        }
        // The daily recall lookup, only if it was turned on; waits for the car's details to load.
        viewModelScope.launch {
            if (Recalls.isEnabled(app)) {
                garage.first { it != null }
                checkRecalls(force = false)
            }
        }
        viewModelScope.launch { loadFleet() }
        // Papers about to expire, checked when the app opens as well as after drives.
        viewModelScope.launch { runCatching { GarageReminders.checkGlovebox(app) } }
        // Budget alerts for fill-ups logged in the app.
        viewModelScope.launch {
            allFuelUps.debounce(1_000).distinctUntilChanged().collect {
                GarageReminders.checkBudget(app, it, allCharges.value)
                GarageWidget.requestUpdate(app)
            }
        }
    }

    fun open(page: GaragePage) {
        if (page == GaragePage.Maintenance) {
            carId.value?.let { id -> viewModelScope.launch { repo.addStarterItems(id, System.currentTimeMillis()) } }
        }
        _page.value = page
    }

    fun close() {
        _page.value = null
    }

    fun pickCar(id: Long) {
        _carPick.value = id
    }

    fun saveSpec(spec: CarSpec) = viewModelScope.launch { repo.saveSpec(spec) }

    fun saveItem(item: MaintenanceItem) = viewModelScope.launch { repo.saveItem(item) }

    fun deleteItem(id: Long) = viewModelScope.launch { repo.deleteItem(id) }

    fun markDone(item: MaintenanceItem, at: Long, cost: Double?, note: String?) = viewModelScope.launch {
        val odometer = garage.value?.takeIf { it.car.id == item.carId }?.odometerKm
        repo.markDone(item, at, cost, odometer, note)
    }

    fun addLog(carId: Long, name: String, at: Long, cost: Double?, note: String?) = viewModelScope.launch {
        repo.addLog(MaintenanceLog(itemId = null, carId = carId, name = name, time = at, cost = cost, odometerKm = garage.value?.odometerKm, note = note))
    }

    fun deleteLog(id: Long) = viewModelScope.launch { repo.deleteLog(id) }

    fun namePlace(place: Places.Place, name: String, kind: PlaceKind) = viewModelScope.launch {
        repo.savePlace(
            SavedPlace(id = place.savedId ?: 0, name = name.ifBlank { place.name }, latitude = place.latitude, longitude = place.longitude, kind = kind.name),
        )
    }

    fun forgetPlaceName(place: Places.Place) = viewModelScope.launch { place.savedId?.let { repo.deletePlace(it) } }

    fun setBudget(amount: Double?) {
        GaragePrefs.setMonthlyBudget(app, amount)
        _budgetAmount.value = amount
    }

    fun setLowFuelReminder(on: Boolean) {
        GaragePrefs.setLowFuelReminder(app, on)
        _lowFuelReminder.value = on
    }

    fun setMaintenanceReminder(on: Boolean) {
        GaragePrefs.setMaintenanceReminder(app, on)
        _maintenanceReminder.value = on
    }

    fun setBudgetAlert(on: Boolean) {
        GaragePrefs.setBudgetAlert(app, on)
        _budgetAlert.value = on
    }

    fun setKeepScreenOn(on: Boolean) {
        GaragePrefs.setKeepScreenOnWhileLive(app, on)
        _keepScreenOn.value = on
    }

    fun endDrive() = DriveTrackingService.stopManually(app)

    fun startDrive() = DriveTrackingService.startManually(app)

    enum class CsvKind { DRIVES, FILL_UPS, MAINTENANCE }

    fun exportCsv(kind: CsvKind, uri: Uri) = runFileJob(gs(R.string.gar_exporting)) {
        val cars = cars.value
        val text = when (kind) {
            CsvKind.DRIVES -> CsvExport.drives(allTrips.value, cars, insightMap.value, zone)
            CsvKind.FILL_UPS -> {
                val stats = cars.flatMap { car ->
                    FuelEconomy.summarise(allFuelUps.value.filter { it.carId == car.id }, allTrips.value.filter { it.carId == car.id }).stats.entries
                }.associate { it.key to it.value }
                CsvExport.fillUps(allFuelUps.value, cars, stats, zone)
            }
            CsvKind.MAINTENANCE -> CsvExport.maintenance(logs.value, cars, zone)
        }
        withContext(Dispatchers.IO) {
            app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: error(gs(R.string.gar_couldnt_open_the_file))
        }
        gs(R.string.gar_saved)
    }

    /** The business logbook for [year] as a spreadsheet, for the CRA or an accountant. */
    fun exportLogbook(year: Int, uri: Uri) = runFileJob(gs(R.string.gar_making_the_logbook)) {
        val text = logbookCsv(year)
        withContext(Dispatchers.IO) {
            app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: error(gs(R.string.gar_couldnt_open_the_file))
        }
        gs(R.string.gar_saved)
    }

    /** The logbook CSV text, with drives' ends named after your places where they match one. */
    // ---- Fleet: drivers' shared logbook files, kept as files of their own, apart from the database ----

    private val fleetDir get() = java.io.File(app.filesDir, "fleet")

    /** The drivers' logbook files imported on this phone, by driver then period. */
    val fleet: StateFlow<List<FleetLogbook.File>> = _fleet.asStateFlow()

    private suspend fun loadFleet() = withContext(Dispatchers.IO) {
        _fleet.value = fleetDir.listFiles().orEmpty()
            .mapNotNull { f -> (runCatching { FleetLogbook.decode(f.readText()) }.getOrNull() as? FleetLogbook.Read.Ok)?.file }
            .sortedWith(compareBy({ it.driver.lowercase() }, { it.from }))
    }

    fun fleetDriverName(): String = app.getSharedPreferences("fleet", android.content.Context.MODE_PRIVATE).getString("driver_name", "").orEmpty()

    fun importFleetFile(uri: Uri) = runFileJob(gs(R.string.gar_fleet_importing)) {
        val text = withContext(Dispatchers.IO) {
            app.contentResolver.openInputStream(uri)?.use { input ->
                // Read one byte past the limit so an oversized file is refused, not loaded.
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (out.size() <= FleetLogbook.MAX_FILE_BYTES) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                if (out.size() > FleetLogbook.MAX_FILE_BYTES) null else String(out.toByteArray(), Charsets.UTF_8)
            }
        } ?: error(gs(R.string.gar_fleet_bad_too_big))
        when (val read = FleetLogbook.decode(text)) {
            is FleetLogbook.Read.Refused -> error(fleetProblemText(read.problem))
            is FleetLogbook.Read.Ok -> {
                val id = read.file.checksum
                if (_fleet.value.any { it.checksum == id }) error(gs(R.string.gar_fleet_already))
                // Saved in the app's own words, not the bytes received.
                withContext(Dispatchers.IO) { java.io.File(fleetDir.apply { mkdirs() }, "$id.json").writeText(FleetLogbook.encode(read.file)) }
                loadFleet()
                gs(R.string.gar_fleet_imported, read.file.driver)
            }
        }
    }

    fun deleteFleetFile(checksum: String) = viewModelScope.launch {
        if (checksum.all { it.isLetterOrDigit() }) withContext(Dispatchers.IO) { java.io.File(fleetDir, "$checksum.json").delete() }
        loadFleet()
    }

    /** Makes this driver's own signed-off logbook file for [year] and hands back a link to share. */
    fun shareOwnFleetFile(driver: String, year: Int, onReady: (Uri) -> Unit) = viewModelScope.launch {
        app.getSharedPreferences("fleet", android.content.Context.MODE_PRIVATE).edit().putString("driver_name", driver.trim()).apply()
        val place = placeNamer()
        val file = withContext(Dispatchers.Default) {
            val y = Logbook.year(year, allTrips.value, cars.value, zone, odometerReadings.value)
            FleetLogbook.build(driver, LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), y, zone, System.currentTimeMillis(), place)
        }
        if (file.drives.isEmpty()) {
            Toast.makeText(app, gs(R.string.gar_fleet_nothing_to_share, year), Toast.LENGTH_LONG).show()
            return@launch
        }
        val uri = withContext(Dispatchers.IO) {
            // The same cache folder the camera uses, the only one the FileProvider shares.
            val out = java.io.File(java.io.File(app.cacheDir, "camera").apply { mkdirs() }, "logbook-$year${FleetLogbook.FILE_SUFFIX}")
            out.writeText(FleetLogbook.encode(file))
            androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.files", out)
        }
        onReady(uri)
    }

    fun exportFleetCsv(uri: Uri) = runFileJob(gs(R.string.gar_fleet_exporting)) {
        val text = FleetLogbook.csv(_fleet.value, fleetLabels())
        withContext(Dispatchers.IO) {
            app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error(gs(R.string.gar_couldnt_open_the_file))
        }
        gs(R.string.gar_saved)
    }

    fun exportFleetPdf(uri: Uri) = runFileJob(gs(R.string.gar_fleet_exporting)) {
        ResaleReport.write(app, uri, FleetLogbook.report(_fleet.value, fleetLabels()))
        gs(R.string.gar_saved)
    }

    /** Names a drive's two ends the way the printed logbook does: a saved place's name, or coordinates. */
    private fun placeNamer(): (Trip) -> Pair<String?, String?> {
        val insights = insightMap.value
        val named = places.value?.places.orEmpty().filter { it.kind != PlaceKind.OTHER || it.savedId != null }
        fun placeAt(lat: Double?, lon: Double?): String? {
            if (lat == null || lon == null) return null
            val nearest = named.minByOrNull { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) }
            return nearest?.takeIf { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) <= Places.RADIUS_M }?.name
                ?: String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon)
        }
        return { t ->
            if (t.isManual) {
                t.fromPlace to t.toPlace
            } else {
                val i = insights[t.id]
                placeAt(i?.startLat, i?.startLon) to placeAt(i?.endLat, i?.endLon)
            }
        }
    }

    private suspend fun logbookCsv(year: Int): String {
        val cars = cars.value
        val insights = insightMap.value
        val named = places.value?.places.orEmpty().filter { it.kind != PlaceKind.OTHER || it.savedId != null }
        fun placeAt(lat: Double?, lon: Double?): String? {
            if (lat == null || lon == null) return null
            val nearest = named.minByOrNull { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) }
            return nearest?.takeIf { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) <= Places.RADIUS_M }?.name
                ?: String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon)
        }
        val readings = odometerReadings.value
        // The free plan's logbook reaches back 30 days; no limit while Pro's master switch is off.
        val from = com.dannylombardo.gpstracker.pro.Pro.entitlement(app).logbookFrom(System.currentTimeMillis())
        val trips = allTrips.value.filter { from == null || it.startTime >= from }
        return withContext(Dispatchers.Default) {
            val y = Logbook.year(year, trips, cars, zone, readings)
            Logbook.csv(y, cars, zone, miles = Logbook.inMiles(java.util.Locale.getDefault().country, com.dannylombardo.gpstracker.data.Units.system)) { t ->
                if (t.isManual) {
                    t.fromPlace to t.toPlace
                } else {
                    val i = insights[t.id]
                    placeAt(i?.startLat, i?.startLon) to placeAt(i?.endLat, i?.endLon)
                }
            }
        }
    }

    /**
     * The accountant pack for [year]: logbook, fill-ups and maintenance spreadsheets and that
     * year's receipt photos in one ZIP. Photos that aren't on this phone (say, after restoring
     * a backup) are left out and counted in the message.
     */
    fun exportAccountantPack(year: Int, uri: Uri) = runFileJob(gs(R.string.gar_making_the_accountant_pack)) {
        val cars = cars.value
        val logbook = logbookCsv(year)
        val entries = withContext(Dispatchers.Default) {
            val stats = cars.flatMap { car ->
                FuelEconomy.summarise(allFuelUps.value.filter { it.carId == car.id }, allTrips.value.filter { it.carId == car.id }).stats.entries
            }.associate { it.key to it.value }
            AccountantPack.entries(year, zone, logbook, allFuelUps.value, cars, stats, logs.value)
        }
        var photos = 0
        var missing = 0
        withContext(Dispatchers.IO) {
            val out = app.contentResolver.openOutputStream(uri, "wt") ?: error(gs(R.string.gar_couldnt_open_the_file))
            java.util.zip.ZipOutputStream(out.buffered()).use { zip ->
                for (entry in entries) {
                    when (entry) {
                        is AccountantPack.Text -> {
                            zip.putNextEntry(java.util.zip.ZipEntry(entry.path))
                            zip.write(entry.content.toByteArray(Charsets.UTF_8))
                            zip.closeEntry()
                        }
                        is AccountantPack.Photo -> {
                            val file = com.dannylombardo.gpstracker.data.Receipts.file(app, entry.receiptFile)
                            if (file == null) {
                                missing++
                                continue
                            }
                            zip.putNextEntry(java.util.zip.ZipEntry(entry.path))
                            file.inputStream().use { it.copyTo(zip) }
                            zip.closeEntry()
                            photos++
                        }
                    }
                }
            }
        }
        gs(R.string.gar_saved_with_receipt, photos) + (if (photos == 1) gs(R.string.gar_photo) else gs(R.string.gar_photos)) +
            if (missing > 0) gs(R.string.gar_not_on_this_phone, missing) else ""
    }

    fun exportPdf(range: PdfReport.Range, uri: Uri) = runFileJob(gs(R.string.gar_making_the_report)) {
        PdfReport.write(app, uri, range, allTrips.value, allFuelUps.value, logs.value, cars.value, zone)
        gs(R.string.gar_report_saved)
    }

    fun backup(uri: Uri) = runFileJob(gs(R.string.gar_backing_up)) {
        val r = Backup.write(app, uri)
        gs(R.string.gar_backed_up_drives_and_fill_ups, r.drives, r.fillUps)
    }

    /** Automatic weekly backup: the folder, the last time it ran, and any problem. */
    val autoBackup: StateFlow<AutoBackup.Status> = AutoBackup.observe(application)

    /** Starts automatic backups in the picked folder, saving the first one straight away. */
    fun chooseAutoBackupFolder(uri: Uri) = runFileJob(gs(R.string.gar_backing_up)) {
        AutoBackup.chooseFolder(app, uri)
        AutoBackup.runNow(app).message
    }

    fun autoBackupNow() = runFileJob(gs(R.string.gar_backing_up)) { AutoBackup.runNow(app).message }

    fun turnOffAutoBackup() = AutoBackup.turnOff(app)

    /** Routes driven three times or more, most driven first (see [RouteRecords]). */
    val routes: StateFlow<List<RouteRecords.Route>> = combine(allTrips, insightMap) { trips, insights ->
        RouteRecords.routes(RouteLegs.from(trips, insights))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _roadTrips = MutableStateFlow(RoadTripStore.all(application))

    /** Named road trips, newest first. */
    val roadTrips: StateFlow<List<RoadTrip>> = _roadTrips.asStateFlow()

    fun addRoadTrip(name: String, from: LocalDate, to: LocalDate) {
        val roadTrip = RoadTrips.create(System.currentTimeMillis(), name, from, to) ?: return
        RoadTripStore.add(app, roadTrip)
        _roadTrips.value = RoadTripStore.all(app)
        _page.value = GaragePage.RoadTripDetail(roadTrip.id)
    }

    fun deleteRoadTrip(id: Long) {
        RoadTripStore.delete(app, id)
        _roadTrips.value = RoadTripStore.all(app)
    }

    /** How complete this year's logbook is, for the check on the Data page. */
    val logbookCompleteness: StateFlow<LogbookCompleteness.Report?> = combine(allTrips, cars, odometerReadings) { trips, cars, readings ->
        LogbookCompleteness.check(LocalDate.now(zone).year, trips, cars, readings, zone)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val businessRouteAnswers = MutableStateFlow(0)

    /** A regular business route to offer marking automatically (see [BusinessRoutes]), or null. */
    val businessRouteSuggestion: StateFlow<BusinessRoutes.Suggestion?> = combine(allTrips, insightMap, businessRouteAnswers) { trips, insights, _ ->
        val legs = trips.filter { it.deletedAt == null && it.endTime != null && it.countsAsMine }.mapNotNull { t ->
            val i = insights[t.id] ?: return@mapNotNull null
            BusinessRoutes.Leg(t.id, i.startLat ?: return@mapNotNull null, i.startLon ?: return@mapNotNull null, i.endLat ?: return@mapNotNull null, i.endLon ?: return@mapNotNull null, t.tripPurpose, t.purposeNote)
        }
        BusinessRoutes.suggestion(legs, BusinessRoutesStore.learned(app), BusinessRoutesStore.declined(app))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A saved place's name for a spot, or [fallback] when it isn't near one. */
    fun placeNameAt(lat: Double, lon: Double, fallback: String): String =
        places.value?.places.orEmpty()
            .filter { it.kind != PlaceKind.OTHER || it.savedId != null }
            .minByOrNull { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) }
            ?.takeIf { DriveAnalysis.metersBetween(it.latitude, it.longitude, lat, lon) <= Places.RADIUS_M }?.name ?: fallback

    /** Learns the route and marks its earlier unmarked drives Business. */
    fun acceptBusinessRoute(suggestion: BusinessRoutes.Suggestion) = viewModelScope.launch {
        BusinessRoutesStore.learn(app, suggestion.route)
        val repository = TripRepository.get(app)
        suggestion.unmarkedTripIds.forEach { repository.setPurpose(it, com.dannylombardo.gpstracker.data.TripPurpose.BUSINESS, suggestion.route.note) }
        businessRouteAnswers.value++
    }

    fun declineBusinessRoute(suggestion: BusinessRoutes.Suggestion) {
        BusinessRoutesStore.decline(app, suggestion.route)
        businessRouteAnswers.value++
    }

    /** Wipes the app (see [PrivacyData.deleteEverything]); Android then closes it. */
    fun deleteEverything() = runFileJob(gs(R.string.gar_deleting_everything)) {
        PrivacyData.deleteEverything(app)
        GarageWidget.updateAll(app)
        _page.value = null
        gs(R.string.gar_everything_was_deleted)
    }

    fun restore(uri: Uri) = runFileJob(gs(R.string.gar_restoring)) {
        if (DriveState.isServiceRunning) error(gs(R.string.gar_finish_the_drive_in_progress_first))
        val r = Backup.restore(app, uri)
        repo.analysePending(TripRepository.get(app).observeFinishedTrips().first())
        GarageWidget.updateAll(app)
        gs(R.string.gar_restored_drives_fill_ups_and_cars, r.drives, r.fillUps, r.cars)
    }

    private fun runFileJob(label: String, job: suspend () -> String) {
        viewModelScope.launch {
            _busy.value = label
            val message = try {
                job()
            } catch (e: Exception) {
                e.message ?: gs(R.string.gar_something_went_wrong)
            } finally {
                _busy.value = null
            }
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
    }
}
