package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.TireRepair
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.Charge
import com.dannylombardo.gpstracker.data.Income
import com.dannylombardo.gpstracker.data.Powertrain
import com.dannylombardo.gpstracker.data.TireSet
import com.dannylombardo.gpstracker.garage.ChargeEconomy
import com.dannylombardo.gpstracker.garage.TireLog
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

private fun oneDecimal(v: Double) = String.format(Locale.getDefault(), "%.1f", v)

/** The Garage tab's way into energy and charging, tires, driving income and household drivers. */
@Composable
internal fun MoreRows(vm: GarageViewModel) {
    val car by vm.car.collectAsStateWithLifecycle()
    val charge by vm.chargeSummary.collectAsStateWithLifecycle()
    val sets by vm.tireSets.collectAsStateWithLifecycle()
    val totals by vm.driverTotals.collectAsStateWithLifecycle()
    GroupedSection {
        GroupedRow(
            gs(R.string.gar_energy_and_charging),
            icon = Icons.Rounded.EvStation,
            iconColor = MaterialTheme.apple.green,
            subtitle = (car?.power ?: Powertrain.GAS).label + (charge?.kwhPer100Km?.let { gs(R.string.gar_kwh_100km_2, oneDecimal(it)) } ?: ""),
            showChevron = true,
            onClick = { vm.open(GaragePage.Energy) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_tire_sets),
            icon = Icons.Rounded.TireRepair,
            iconColor = MaterialTheme.apple.blue,
            subtitle = sets.firstOrNull { it.mountedSince != null }?.let { gs(R.string.gar_on_the_car, it.name) } ?: gs(R.string.gar_winter_and_summer_sets_km_and_tread),
            showChevron = true,
            onClick = { vm.open(GaragePage.Tires) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_driving_income),
            icon = Icons.Rounded.AttachMoney,
            iconColor = MaterialTheme.apple.orange,
            subtitle = gs(R.string.gar_profit_per_km_and_per_hour),
            showChevron = true,
            onClick = { vm.open(GaragePage.Gig) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_recall_check),
            icon = Icons.Rounded.Warning,
            iconColor = MaterialTheme.apple.red,
            subtitle = gs(R.string.gar_transport_canadas_recall_list_for_this_model),
            showChevron = true,
            onClick = { vm.open(GaragePage.Recalls) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_drivers),
            icon = Icons.Rounded.People,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (totals.size > 1) gq(R.plurals.gar_drivers_2, totals.size, totals.size) else gs(R.string.gar_name_who_else_drives_your_cars),
            showChevron = true,
            onClick = { vm.open(GaragePage.Drivers) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_fleet),
            icon = Icons.Rounded.People,
            iconColor = MaterialTheme.apple.teal,
            subtitle = gs(R.string.gar_fleet_row_subtitle),
            showChevron = true,
            onClick = { vm.open(GaragePage.Fleet) },
        )
    }
}

@Composable
internal fun EnergyScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val car by vm.car.collectAsStateWithLifecycle()
    val summary by vm.chargeSummary.collectAsStateWithLifecycle()
    val c = car
    var rate by remember(c?.id) { mutableStateOf(plainNumber(c?.homeRate)) }
    var kwh by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var atHome by remember { mutableStateOf(true) }
    var full by remember { mutableStateOf(true) }
    // The charge being corrected, when one was tapped in the list.
    var editing by remember { mutableStateOf<Charge?>(null) }
    var gasOnly by remember(c?.id) { mutableStateOf(plainNumber(c?.let { vm.phevGasLitresPer100(it.id) })) }

    GarageList(title = gs(R.string.gar_energy_and_charging), subtitle = c?.name, onBack = onBack) {
        if (c == null) return@GarageList
        item {
            GroupedSection(
                header = gs(R.string.gar_what_powers_it),
                footer = when {
                    !c.power.burnsFuel -> gs(R.string.gar_electric_log_charges_here_instead_of_fill)
                    c.power.plugsIn -> gs(R.string.gar_plug_in_hybrid_log_fill_ups_on)
                    else -> gs(R.string.gar_fill_ups_go_on_the_fuel_tab)
                },
            ) {
                Powertrain.entries.forEachIndexed { i, p ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(p.label, value = if (p == c.power) "✓" else null, onClick = { vm.setPowertrain(c.id, p) })
                }
            }
        }
        if (!c.power.plugsIn) return@GarageList
        summary?.let { s ->
            item {
                GlassCard {
                    Row {
                        Figure(gs(R.string.gar_real_use), s.kwhPer100Km?.let { gs(R.string.gar_kwh_100km_3, oneDecimal(it)) } ?: "–", Modifier.weight(1f))
                        Figure(gs(R.string.gar_cost_per_km), s.costPerKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                        Figure(gs(R.string.gar_at_home), s.homeShare?.let { "${(it * 100).toInt()}%" } ?: "–", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    val seasons = ChargeEconomy.seasonal(s, ZoneId.systemDefault())
                    Text(
                        when {
                            seasons != null -> gs(R.string.gar_winter_kwh_100km_summer, oneDecimal(seasons.first), oneDecimal(seasons.second)) +
                                gs(R.string.gar_more_in_the_cold, ((seasons.first / seasons.second - 1) * 100).toInt())
                            s.kwhPer100Km == null -> gs(R.string.gar_charge_to_full_twice_and_the_real)
                            else -> gs(R.string.gar_winter_and_summer_are_compared_once_each) +
                                if (c.power.burnsFuel) gs(R.string.gar_gas_kilometres_are_taken_off_using_the) else ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (c.power.burnsFuel) {
            item {
                GroupedSection(
                    header = gs(R.string.gar_on_gas_alone),
                    footer = gs(R.string.gar_a_plug_in_hybrids_l_100km_when) +
                        gs(R.string.gar_with_it_the_kilometres_your_fill_ups),
                ) {
                    InputRow(gs(R.string.gar_gas_only_consumption), gasOnly, {
                        gasOnly = it
                        vm.setPhevGasLitresPer100(c.id, parseNumber(it)?.takeIf { v -> v > 0 })
                    }, "6.5", unit = gs(R.string.gar_l_100km), number = true)
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_home_electricity_rate), footer = gs(R.string.gar_prices_home_charges_for_you_its_on)) {
                InputRow(gs(R.string.gar_rate), rate, {
                    rate = it
                    vm.setHomeRate(c.id, parseNumber(it)?.takeIf { v -> v > 0 })
                }, "0.10", unit = "$ / kWh", number = true)
            }
        }
        item {
            val energy = parseNumber(kwh)?.takeIf { it > 0 }
            val homeCost = energy?.takeIf { atHome }?.let { ChargeEconomy.homeCost(it, c.homeRate) }
            val paid = parseNumber(cost)?.takeIf { it >= 0 } ?: homeCost
            GroupedSection(
                header = if (editing != null) gs(R.string.gar_change_this_charge) else gs(R.string.gar_log_a_charge),
                footer = if (homeCost != null && cost.isBlank()) gs(R.string.gar_cost_at_your_home_rate, formatMoney(homeCost)) else null,
            ) {
                InputRow(gs(R.string.gar_energy), kwh, { kwh = it }, "0.0", unit = "kWh", number = true)
                GroupedRow(gs(R.string.gar_charged_at_home), subtitle = gs(R.string.gar_off_for_a_public_charger), trailing = { AppSwitch(atHome, { atHome = it }) })
                InputRow(gs(R.string.gar_cost), cost, { cost = it }, if (homeCost != null) gs(R.string.gar_from_your_home_rate) else "0.00", unit = "$", number = true)
                GroupedRow(gs(R.string.gar_charged_to_full), subtitle = gs(R.string.gar_turn_off_for_a_part_charge), trailing = { AppSwitch(full, { full = it }) })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    if (editing != null) gs(R.string.gar_save_changes) else gs(R.string.gar_add_charge),
                    enabled = energy != null && paid != null,
                    onClick = {
                        if (energy != null && paid != null) {
                            val base = editing ?: Charge(carId = c.id, time = System.currentTimeMillis(), kwh = 0.0, cost = 0.0, atHome = true, isFull = true)
                            vm.addCharge(base.copy(kwh = energy, cost = paid, atHome = atHome, isFull = full))
                            editing = null
                            kwh = ""
                            cost = ""
                        }
                    },
                )
                if (editing != null) {
                    TintedButton(gs(R.string.gar_cancel), onClick = {
                        editing = null
                        kwh = ""
                        cost = ""
                    })
                }
            }
        }
        val charges = summary?.charges.orEmpty().sortedByDescending { it.time }
        if (charges.isNotEmpty()) {
            item { SectionTitle(gs(R.string.gar_charges), trailing = gs(R.string.gar_tap_one_to_change_it)) }
            item {
                GroupedSection {
                    charges.forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            gs(R.string.gar_kwh, oneDecimal(x.kwh), formatMoney(x.cost)),
                            subtitle = listOf(shortDate(x.time), if (x.atHome) gs(R.string.gar_home) else gs(R.string.gar_public), if (x.isFull) gs(R.string.gar_full) else gs(R.string.gar_part)).joinToString(" · "),
                            onClick = {
                                editing = x
                                kwh = plainNumber(x.kwh)
                                cost = plainNumber(x.cost)
                                atHome = x.atHome
                                full = x.isFull
                            },
                            trailing = { DeleteButton { vm.deleteCharge(x.id) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeleteButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.Outlined.Delete, contentDescription = gs(R.string.gar_delete), tint = MaterialTheme.apple.red) }
}

@Composable
internal fun TiresScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val carId by vm.carId.collectAsStateWithLifecycle()
    val sets by vm.tireSets.collectAsStateWithLifecycle()
    val treads by vm.treads.collectAsStateWithLifecycle()
    val trips by vm.allTrips.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var startKm by remember { mutableStateOf("") }
    val now = System.currentTimeMillis()

    GarageList(title = gs(R.string.gar_tire_sets), subtitle = gs(R.string.gar_km_tread_and_where_theyre_stored), onBack = onBack) {
        sets.forEach { set ->
            item(key = "set-${set.id}") { TireSetCard(vm, set, TireLog.km(set, trips, now), treads, trips) }
        }
        item {
            GroupedSection(header = gs(R.string.gar_add_a_set), footer = gs(R.string.gar_putting_a_set_on_the_car_starts)) {
                InputRow(gs(R.string.gar_name), name, { name = it.take(30) }, gs(R.string.gar_winter_tires))
                InputRow(gs(R.string.gar_already_driven_on_them), startKm, { startKm = it }, "0", unit = "km", number = true)
            }
            Spacer(Modifier.height(12.dp))
            val car = carId
            PrimaryButton(gs(R.string.gar_add_set), enabled = name.isNotBlank() && car != null, onClick = {
                if (car != null) {
                    vm.saveTireSet(TireSet(carId = car, name = name.trim(), kmBefore = parseNumber(startKm) ?: 0.0))
                    name = ""
                    startKm = ""
                }
            })
        }
    }
}

@Composable
private fun TireSetCard(vm: GarageViewModel, set: TireSet, km: Double, treads: List<com.dannylombardo.gpstracker.data.TireTread>, trips: List<com.dannylombardo.gpstracker.data.Trip>) {
    var depth by remember(set.id) { mutableStateOf("") }
    var dot by remember(set.id) { mutableStateOf(set.dotDate.orEmpty()) }
    var note by remember(set.id) { mutableStateOf(set.storageNote.orEmpty()) }
    val latest = TireLog.latestTread(set.id, treads)
    val left = TireLog.kmLeft(set.id, treads) { TireLog.kmAt(set, trips, it) }
    GlassCard {
        Row {
            Column(Modifier.weight(1f)) {
                Text(set.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (set.mountedSince != null) gs(R.string.gar_on_the_car_since, shortDate(set.mountedSince)) else gs(R.string.gar_in_storage),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (set.mountedSince != null) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DeleteButton { vm.deleteTireSet(set.id) }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Figure(gs(R.string.gar_driven), formatKmWhole(km), Modifier.weight(1f))
            Figure(
                gs(R.string.gar_tread),
                latest?.let { "${oneDecimal(it.depthMm)} mm" } ?: "–",
                Modifier.weight(1f),
                color = when {
                    latest == null -> MaterialTheme.colorScheme.onSurface
                    latest.depthMm <= TireLog.MIN_TREAD_MM -> MaterialTheme.apple.red
                    latest.depthMm < TireLog.LOW_TREAD_MM -> MaterialTheme.apple.orange
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Figure(gs(R.string.gar_left_at_this_wear), left?.let { formatKmWhole(it) } ?: "–", Modifier.weight(1f))
        }
        InputRow(gs(R.string.gar_tread_depth_now), depth, { depth = it }, "7.0", unit = "mm", number = true)
        InputRow(gs(R.string.gar_dot_date_week_and_year), dot, { dot = it.take(8) }, "3523")
        InputRow(gs(R.string.gar_stored_at), note, { note = it.take(60) }, gs(R.string.gar_garage_shelf_the_tire_shop))
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (set.mountedSince == null) PrimaryButton(gs(R.string.gar_put_on_the_car), onClick = { vm.mountTireSet(set) })
            TintedButton(gs(R.string.gar_save), onClick = {
                parseNumber(depth)?.takeIf { it > 0 }?.let { vm.addTread(set.id, it) }
                depth = ""
                vm.saveTireSet(set.copy(dotDate = dot.trim().ifEmpty { null }, storageNote = note.trim().ifEmpty { null }))
            })
        }
    }
}

@Composable
internal fun GigScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val incomes by vm.incomes.collectAsStateWithLifecycle()
    val trips by vm.allTrips.collectAsStateWithLifecycle()
    var period by remember { mutableIntStateOf(0) }
    var amount by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("") }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val (fromDate, untilDate) = when (period) {
        0 -> YearMonth.from(today).atDay(1) to today.plusDays(1)
        1 -> YearMonth.from(today).minusMonths(1).atDay(1) to YearMonth.from(today).atDay(1)
        else -> LocalDate.of(today.year, 1, 1) to today.plusDays(1)
    }
    fun millis(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    // Recomputed whenever income or drives change.
    val s = remember(incomes, trips, period) { vm.gigSummary(millis(fromDate), millis(untilDate)) }

    GarageList(title = gs(R.string.gar_driving_income), subtitle = gs(R.string.gar_what_the_driving_really_made), onBack = onBack) {
        item { SegmentedControl(listOf(gs(R.string.gar_this_month_2), gs(R.string.gar_last_month), gs(R.string.gar_this_year)), period, { period = it }) }
        item {
            GlassCard {
                Row {
                    Figure(gs(R.string.gar_profit), formatMoney(s.profit), Modifier.weight(1f), color = if (s.profit < 0) MaterialTheme.apple.red else MaterialTheme.apple.green)
                    Figure(gs(R.string.gar_per_km), s.perKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                    Figure(gs(R.string.gar_per_hour), s.perHour?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                listOf(gs(R.string.gar_income) to s.income, gs(R.string.gar_fuel_and_charging) to -s.fuel, gs(R.string.gar_upkeep_and_other_costs) to -s.otherCosts).forEach { (label, v) ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(formatMoney(v), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    gs(R.string.gar_and_of_drives_marked_business, formatKmWhole(s.businessKm), formatDuration(s.businessMillis, zero = "0 min")) +
                        gs(R.string.gar_costs_are_the_business_share_business_km),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_add_income)) {
                InputRow(gs(R.string.gar_amount), amount, { amount = it }, "0.00", unit = "$", number = true)
                InputRow(gs(R.string.gar_platform), platform, { platform = it.take(30) }, "Uber, DoorDash…")
            }
            Spacer(Modifier.height(12.dp))
            val value = parseNumber(amount)?.takeIf { it > 0 }
            PrimaryButton(gs(R.string.gar_add), enabled = value != null, onClick = {
                if (value != null) {
                    vm.addIncome(Income(time = System.currentTimeMillis(), amount = value, platform = platform.trim().ifEmpty { null }))
                    amount = ""
                }
            })
        }
        if (incomes.isNotEmpty()) {
            item { SectionTitle(gs(R.string.gar_income_entered)) }
            item {
                GroupedSection {
                    incomes.take(50).forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(x.platform ?: gs(R.string.gar_income), subtitle = shortDate(x.time), value = formatMoney(x.amount), trailing = { DeleteButton { vm.deleteIncome(x.id) } })
                    }
                }
            }
        }
    }
}

@Composable
internal fun DriversScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val totals by vm.driverTotals.collectAsStateWithLifecycle()
    val drivers by vm.drivers.collectAsStateWithLifecycle()
    var summaryFor by remember { mutableStateOf<com.dannylombardo.gpstracker.data.HouseholdDriver?>(null) }
    summaryFor?.let { DriverSummaryDialog(vm, it, onDismiss = { summaryFor = null }) }
    var name by remember { mutableStateOf("") }
    GarageList(title = gs(R.string.gar_drivers), subtitle = gs(R.string.gar_who_drives_your_cars), onBack = onBack) {
        item {
            GroupedSection(footer = gs(R.string.gar_pick_who_drove_on_any_drive_marked)) {
                totals.forEachIndexed { i, r ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(
                        r.name,
                        subtitle = gs(R.string.gar_drives_3, r.drives, formatDuration(r.millis, zero = "0 min")) + if (r.driverId != null) gs(R.string.gar_tap_for_a_weekly_summary) else "",
                        value = formatKmWhole(r.km),
                        onClick = r.driverId?.let { id -> { summaryFor = drivers.firstOrNull { d -> d.id == id } } },
                        trailing = r.driverId?.let { id -> { DeleteButton { vm.deleteDriver(id) } } },
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_add_a_driver)) { InputRow(gs(R.string.gar_name), name, { name = it.take(30) }, gs(R.string.gar_partner_kid_roommate)) }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(gs(R.string.gar_add), enabled = name.isNotBlank(), onClick = {
                vm.addDriver(name)
                name = ""
            })
        }
    }
}
