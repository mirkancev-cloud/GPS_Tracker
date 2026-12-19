package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.FuelUpRepository
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.garage.CarBudget
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.garage.Maintenance
import com.dannylombardo.gpstracker.garage.OwnershipCost
import com.dannylombardo.gpstracker.garage.Warranty
import com.dannylombardo.gpstracker.garage.WarrantyItem
import com.dannylombardo.gpstracker.garage.WarrantyPrefs
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/*
 * Wave 4's Garage pieces: the whole-car budget with set-asides, the warranty tracker
 * and the "before you buy" calculator. Their own view model reads the same data the
 * Garage does (the expenses table read-only), so the existing screens gain one line each.
 */

/** What the current car costs, for the calculator's comparison and its prefilled fields. */
data class CurrentCarCost(val current: OwnershipCost.Current?, val insurancePerMonth: Double?)

class Wave4ViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val garage = GarageRepository.get(application)
    private val trips = TripRepository.get(application).observeFinishedTrips()
    private val fuelUps = FuelUpRepository.get(application).observeAll()
    private val expenses = AppDatabase.get(application).ownershipDao().observeExpenses()

    private fun prefs() = app.getSharedPreferences("car_budget", android.content.Context.MODE_PRIVATE)

    private val budgets = MutableStateFlow(0)

    /** The whole-car monthly budget for [carId], or null when none is set. */
    fun budgetOf(carId: Long): Double? = prefs().getFloat("car_$carId", -1f).takeIf { it > 0 }?.toDouble()

    fun setBudget(carId: Long, amount: Double?) {
        prefs().edit().putFloat("car_$carId", amount?.toFloat() ?: -1f).apply()
        budgets.value++
    }

    /** This month's spend against the budget, and what to set aside for what's coming. */
    fun plan(carId: Long): Flow<CarBudget.Plan> =
        combine(combine(trips, fuelUps, expenses) { t, f, e -> Triple(t, f, e) }, garage.logs, garage.items, budgets) { (trips, fuelUps, expenses), logs, items, _ ->
            val today = LocalDate.now(zone)
            val statuses = Maintenance.statuses(items.filter { it.carId == carId }, trips, System.currentTimeMillis(), zone)
            val carTrips = trips.filter { it.carId == carId && it.countsForCar }
            val kmPerMonth = com.dannylombardo.gpstracker.garage.Mileage.of(carTrips, zone, today).kmPerMonth
            CarBudget.Plan(
                spent = CarBudget.spent(carId, YearMonth.from(today), fuelUps, logs, expenses, zone),
                budget = budgetOf(carId),
                coming = CarBudget.coming(carId, statuses, logs, expenses, kmPerMonth, today, zone),
            )
        }.flowOn(Dispatchers.Default)

    fun currentCost(carId: Long): Flow<CurrentCarCost> = combine(trips, fuelUps, expenses, garage.logs) { trips, fuelUps, expenses, logs ->
        val today = LocalDate.now(zone)
        val from = YearMonth.from(today).minusMonths(12).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val until = YearMonth.from(today).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val km = trips.filter { it.carId == carId && it.countsForCar && it.startTime in from until until }.sumOf { it.distanceMeters } / 1000
        val insurance = expenses.filter { it.carId == carId && it.monthly && it.endTime == null && it.category == ExpenseCategory.INSURANCE.name }.maxByOrNull { it.time }?.amount
        CurrentCarCost(OwnershipCost.current(carId, fuelUps, logs, expenses, km, today, zone), insurance)
    }.flowOn(Dispatchers.Default)

    private val _warranties = MutableStateFlow(WarrantyPrefs.load(application))
    val warranties: StateFlow<List<WarrantyItem>> = _warranties.asStateFlow()

    fun saveWarranty(item: WarrantyItem) {
        val list = _warranties.value
        // A new item gets the next id; an edited one keeps its place and loses its sent reminders, since its dates changed.
        val saved = if (item.id == 0L) list + item.copy(id = (list.maxOfOrNull { it.id } ?: 0) + 1) else list.map { if (it.id == item.id) item.copy(reminded = emptySet()) else it }
        WarrantyPrefs.save(app, saved)
        _warranties.value = saved
    }

    fun deleteWarranty(id: Long) {
        val saved = _warranties.value.filter { it.id != id }
        WarrantyPrefs.save(app, saved)
        _warranties.value = saved
    }
}

// ---------- Whole-car budget (Fuel plan page) ----------

internal fun LazyListScope.carBudgetItem(carId: Long?, carName: String?) {
    if (carId == null) return
    item(key = "car-budget") {
        val vm: Wave4ViewModel = viewModel()
        val plan by remember(carId) { vm.plan(carId) }.collectAsStateWithLifecycle(initialValue = null)
        var text by rememberSaveable(carId) { mutableStateOf(plainNumber(vm.budgetOf(carId))) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(gs(R.string.gar_whole_car_budget), trailing = carName)
            GroupedSection(footer = gs(R.string.gar_everything_this_car_costs_in_a_month)) {
                InputRow(
                    gs(R.string.gar_budget),
                    text,
                    {
                        text = it
                        vm.setBudget(carId, parseNumber(it)?.takeIf { v -> v > 0 })
                    },
                    "900",
                    unit = gs(R.string.gar_month),
                    number = true,
                )
            }
            val p = plan ?: return@Column
            GlassCard {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatMoney(p.spent.total), style = MaterialTheme.typography.headlineSmall.tabular())
                    Text(
                        p.budget?.let { gs(R.string.gar_of_this_month, formatMoney(it)) } ?: gs(R.string.gar_this_month_3),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                if (p.budget != null) {
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(p.progress, if (p.progress >= 1) MaterialTheme.apple.red else if (p.progress >= 0.8) MaterialTheme.apple.orange else MaterialTheme.apple.green)
                }
                Spacer(Modifier.height(12.dp))
                Row {
                    Figure(gs(R.string.gar_fuel), formatMoney(p.spent.fuel), Modifier.weight(1f))
                    Figure(gs(R.string.gar_upkeep), formatMoney(p.spent.maintenance), Modifier.weight(1f))
                    Figure(gs(R.string.gar_other), formatMoney(p.spent.other), Modifier.weight(1f))
                }
                p.left?.let { left ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (left >= 0) gs(R.string.gar_left_this_month, formatMoney(left)) else gs(R.string.gar_over_budget_2, formatMoney(-left)),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (left >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.apple.red,
                    )
                }
            }
            GroupedSection(
                header = gs(R.string.gar_set_aside_for_whats_coming),
                footer = if (p.coming.isEmpty()) {
                    gs(R.string.gar_nothing_known_yet_jobs_show_here_once)
                } else {
                    gs(R.string.gar_each_cost_spread_over_the_months_left)
                },
            ) {
                GroupedRow(gs(R.string.gar_suggested_set_aside), value = gs(R.string.gar_month_2, formatMoney(p.setAside)))
                p.coming.forEach { c ->
                    RowDivider(16.dp)
                    GroupedRow(
                        c.name,
                        subtitle = gs(R.string.gar_around, formatMoney(c.amount), c.due.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))),
                        value = "${formatMoney(c.perMonth)} × ${c.monthsAway}",
                    )
                }
            }
        }
    }
}

// ---------- Warranty tracker (Upkeep page) ----------

internal fun LazyListScope.warrantyItem(carId: Long, odometerKm: Double) {
    item(key = "warranties") {
        val vm: Wave4ViewModel = viewModel()
        val all by vm.warranties.collectAsStateWithLifecycle()
        var editing by remember { mutableStateOf<WarrantyItem?>(null) }
        val statuses = Warranty.statuses(all.filter { it.carId == carId }, odometerKm, LocalDate.now())
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(gs(R.string.gar_warranty_coverage), action = gs(R.string.gar_add), onAction = { editing = WarrantyItem(0, carId, "") })
            if (statuses.isEmpty()) {
                GlassCard(onClick = { editing = WarrantyItem(0, carId, "") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.Shield, MaterialTheme.apple.green)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(gs(R.string.gar_track_your_warranties), style = MaterialTheme.typography.titleMedium)
                            Text(
                                gs(R.string.gar_powertrain_battery_tires_rust_each_counts_do),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                GroupedSection(footer = gs(R.string.gar_reminders_go_out_30_days_or_1)) {
                    statuses.forEachIndexed { i, s ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            s.item.name,
                            subtitle = listOfNotNull(
                                s.item.endDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                                s.item.endKm?.let { String.format(Locale.getDefault(), "%,.0f km", it) },
                            ).joinToString(gs(R.string.gar_or)).ifEmpty { null },
                            value = s.text,
                            titleColor = when (s.state) {
                                Warranty.State.ENDED -> MaterialTheme.apple.secondaryLabel
                                Warranty.State.ENDING_SOON -> MaterialTheme.apple.orange
                                Warranty.State.ACTIVE -> MaterialTheme.colorScheme.onSurface
                            },
                            onClick = { editing = s.item },
                        )
                    }
                }
            }
        }
        editing?.let { item ->
            WarrantyDialog(
                item,
                onSave = {
                    vm.saveWarranty(it)
                    editing = null
                },
                onDelete = if (item.id != 0L) {
                    {
                        vm.deleteWarranty(item.id)
                        editing = null
                    }
                } else {
                    null
                },
                onClose = { editing = null },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WarrantyDialog(item: WarrantyItem, onSave: (WarrantyItem) -> Unit, onDelete: (() -> Unit)?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(item.name) }
    var endDate by remember { mutableStateOf(item.endDate) }
    var endKm by remember { mutableStateOf(plainNumber(item.endKm)) }
    var picking by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (item.id == 0L) gs(R.string.gar_add_a_warranty) else gs(R.string.gar_edit_warranty), style = MaterialTheme.typography.titleLarge)
                GroupedSection(footer = gs(R.string.gar_fill_in_the_date_the_odometer_reading)) {
                    InputRow(gs(R.string.gar_name), name, { name = it }, gs(R.string.gar_powertrain))
                    RowDivider(16.dp)
                    GroupedRow(
                        gs(R.string.gar_ends_on),
                        value = endDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) ?: gs(R.string.gar_pick_a_date),
                        showChevron = true,
                        onClick = { picking = true },
                    )
                    RowDivider(16.dp)
                    InputRow(gs(R.string.gar_ends_at), endKm, { endKm = it.filter { c -> c.isDigit() }.take(7) }, "100000", unit = "km", number = true)
                }
                PrimaryButton(
                    gs(R.string.gar_save),
                    enabled = name.isNotBlank() && (endDate != null || endKm.isNotBlank()),
                    onClick = { onSave(item.copy(name = name.trim(), endDate = endDate, endKm = endKm.toDoubleOrNull())) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (endDate != null) TintedButton(gs(R.string.gar_no_end_date), onClick = { endDate = null }, modifier = Modifier.weight(1f))
                    if (onDelete != null) TintedButton(gs(R.string.gar_delete), onClick = onDelete, color = MaterialTheme.apple.red, modifier = Modifier.weight(1f))
                }
            }
        }
    }
    if (picking) {
        // The picker works in UTC midnights, whatever the phone's zone.
        val state = rememberDatePickerState(initialSelectedDateMillis = (endDate ?: LocalDate.now().plusYears(1)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { endDate = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    picking = false
                }) { Text(gs(R.string.gar_ok)) }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(gs(R.string.gar_cancel)) } },
        ) { DatePicker(state) }
    }
}

// ---------- Before you buy (Garage tab) ----------

internal fun LazyListScope.beforeYouBuyItem(g: CarGarage) {
    item(key = "before-you-buy") {
        var open by remember { mutableStateOf(false) }
        GlassCard(onClick = { open = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.Calculate, MaterialTheme.apple.indigo)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(gs(R.string.gar_before_you_buy), style = MaterialTheme.typography.titleMedium)
                    Text(
                        gs(R.string.gar_what_another_car_would_really_cost_a, g.car.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (open) BeforeYouBuyDialog(g, onClose = { open = false })
    }
}

@Composable
private fun BeforeYouBuyDialog(g: CarGarage, onClose: () -> Unit) {
    val vm: Wave4ViewModel = viewModel()
    val now by remember(g.car.id) { vm.currentCost(g.car.id) }.collectAsStateWithLifecycle(initialValue = null)
    // Prefilled from this car where the app knows: how far it goes, what it burns and what fuel last cost.
    val lastPrice = g.economy.fuelUps.maxByOrNull { it.time }?.pricePerLitre
    var paying by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(1) }
    var fuelKind by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    var price by rememberSaveable { mutableStateOf("") }
    var down by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf("") }
    var months by rememberSaveable { mutableStateOf("60") }
    var resale by rememberSaveable { mutableStateOf("") }
    var leasePayment by rememberSaveable { mutableStateOf("") }
    var leaseDue by rememberSaveable { mutableStateOf("") }
    var insurance by rememberSaveable { mutableStateOf("") }
    var insuranceTouched by rememberSaveable { mutableStateOf(false) }
    var km by rememberSaveable { mutableStateOf(g.mileage.kmPerMonth?.let { plainNumber(Math.round(it * 12 / 500) * 500.0) } ?: "15000") }
    var consumption by rememberSaveable { mutableStateOf(g.economy.averageLitresPer100Km?.let { String.format(Locale.US, "%.1f", it) } ?: "") }
    var energyPrice by rememberSaveable { mutableStateOf(lastPrice?.let { String.format(Locale.US, "%.3f", it) } ?: "") }
    var upkeep by rememberSaveable { mutableStateOf("") }
    var registration by rememberSaveable { mutableStateOf("") }
    // The current car's monthly insurance arrives a moment after the dialog opens.
    val knownInsurance = now?.insurancePerMonth
    androidx.compose.runtime.LaunchedEffect(knownInsurance) {
        if (!insuranceTouched && insurance.isEmpty() && knownInsurance != null) insurance = plainNumber(knownInsurance)
    }

    val p = OwnershipCost::parse
    val result = OwnershipCost.estimate(
        OwnershipCost.Input(
            paying = OwnershipCost.Paying.entries[paying],
            price = p(price), downPayment = p(down), ratePercent = p(rate), months = p(months).toInt().coerceIn(1, 120), resaleValue = p(resale),
            leasePayment = p(leasePayment), leaseDueAtSigning = p(leaseDue), insurancePerMonth = p(insurance), kmPerYear = p(km),
            consumptionPer100Km = p(consumption), energyPrice = p(energyPrice), upkeepPerYear = p(upkeep), registrationPerYear = p(registration),
        ),
    )
    val electric = fuelKind == 2
    Dialog(onDismissRequest = onClose) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(gs(R.string.gar_before_you_buy), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = gs(R.string.gar_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                GlassCard {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(formatMoney(result.perMonth), style = MaterialTheme.typography.headlineMedium.tabular())
                        Text(gs(R.string.gar_a_month), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    Text(
                        listOfNotNull(
                            result.perKm?.let { gs(R.string.gar_per_km_2, formatMoney(it)) },
                            gs(R.string.gar_car, formatMoney(result.carPerMonth)),
                            gs(R.string.gar_fuel_2, formatMoney(result.fuelPerMonth)),
                            gs(R.string.gar_insurance_2, formatMoney(result.insurancePerMonth)),
                            gs(R.string.gar_upkeep_2, formatMoney(result.upkeepPerMonth + result.registrationPerMonth)),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (paying == 1 && result.payment > 0) {
                        Text(
                            gs(R.string.gar_loan_payment_a_month_of_it_interest, formatMoney(result.payment), formatMoney(result.totalInterest)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    val current = now?.current
                    Text(
                        if (current != null) {
                            OwnershipCost.compare(result.perMonth, current.perMonth, ::formatMoney) +
                                gs(R.string.gar_a_month_2, g.car.name, formatMoney(current.perMonth)) + (current.perKm?.let { gs(R.string.gar_per_km_3, formatMoney(it)) } ?: "") +
                                gq(R.plurals.gar_from_last_months_logged, current.months, current.months)
                        } else {
                            gs(R.string.gar_log_fill_ups_upkeep_and_expenses_for, g.car.name)
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                SegmentedControl(options = listOf(gs(R.string.gar_cash), gs(R.string.gar_loan), gs(R.string.gar_lease)), selected = paying, onSelect = { paying = it })
                GroupedSection(header = gs(R.string.gar_the_car)) {
                    if (paying == 2) {
                        InputRow(gs(R.string.gar_lease_payment), leasePayment, { leasePayment = it }, "520", unit = gs(R.string.gar_month), number = true)
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_due_at_signing), leaseDue, { leaseDue = it }, "0", number = true)
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_term), months, { months = it.filter(Char::isDigit).take(3) }, "48", unit = gs(R.string.gar_months), number = true)
                    } else {
                        InputRow(gs(R.string.gar_price_with_taxes), price, { price = it }, "35000", number = true)
                        if (paying == 1) {
                            RowDivider(16.dp)
                            InputRow(gs(R.string.gar_down_payment), down, { down = it }, "0", number = true)
                            RowDivider(16.dp)
                            InputRow(gs(R.string.gar_interest_rate), rate, { rate = it }, "6.5", unit = gs(R.string.gar_a_year), number = true)
                        }
                        RowDivider(16.dp)
                        InputRow(if (paying == 1) gs(R.string.gar_term) else gs(R.string.gar_keeping_it_for), months, { months = it.filter(Char::isDigit).take(3) }, "60", unit = gs(R.string.gar_months), number = true)
                        RowDivider(16.dp)
                        InputRow(gs(R.string.gar_worth_at_the_end), resale, { resale = it }, "15000", number = true)
                    }
                }
                SegmentedControl(options = listOf(gs(R.string.gar_gasoline), gs(R.string.gar_diesel), gs(R.string.gar_electric)), selected = fuelKind, onSelect = { fuelKind = it })
                GroupedSection(header = gs(R.string.gar_running_it), footer = gs(R.string.gar_distance_consumption_and_fuel_price_start_fr, g.car.name)) {
                    InputRow(gs(R.string.gar_distance), km, { km = it }, "15000", unit = gs(R.string.gar_km_a_year), number = true)
                    RowDivider(16.dp)
                    InputRow(gs(R.string.gar_consumption), consumption, { consumption = it }, if (electric) "17" else "8.0", unit = if (electric) gs(R.string.gar_kwh_100km) else gs(R.string.gar_l_100km), number = true)
                    RowDivider(16.dp)
                    InputRow(if (electric) gs(R.string.gar_electricity) else gs(R.string.gar_fuel_price), energyPrice, { energyPrice = it }, if (electric) "0.08" else "1.60", unit = if (electric) "/ kWh" else "/ L", number = true)
                    RowDivider(16.dp)
                    InputRow(
                        gs(R.string.gar_insurance),
                        insurance,
                        {
                            insurance = it
                            insuranceTouched = true
                        },
                        "110",
                        unit = gs(R.string.gar_month),
                        number = true,
                    )
                    RowDivider(16.dp)
                    InputRow(gs(R.string.gar_upkeep), upkeep, { upkeep = it }, "600", unit = gs(R.string.gar_a_year_2), number = true)
                    RowDivider(16.dp)
                    InputRow(gs(R.string.gar_registration), registration, { registration = it }, "240", unit = gs(R.string.gar_a_year_2), number = true)
                }
                Text(
                    gs(R.string.gar_an_estimate_from_what_you_typed_not),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
