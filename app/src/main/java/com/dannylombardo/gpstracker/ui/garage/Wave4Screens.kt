package com.dannylombardo.gpstracker.ui.garage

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
            "Energy and charging",
            icon = Icons.Rounded.EvStation,
            iconColor = MaterialTheme.apple.green,
            subtitle = (car?.power ?: Powertrain.GAS).label + (charge?.kwhPer100Km?.let { " · ${oneDecimal(it)} kWh/100km" } ?: ""),
            showChevron = true,
            onClick = { vm.open(GaragePage.Energy) },
        )
        RowDivider()
        GroupedRow(
            "Tire sets",
            icon = Icons.Rounded.TireRepair,
            iconColor = MaterialTheme.apple.blue,
            subtitle = sets.firstOrNull { it.mountedSince != null }?.let { "${it.name} on the car" } ?: "Winter and summer sets, km and tread",
            showChevron = true,
            onClick = { vm.open(GaragePage.Tires) },
        )
        RowDivider()
        GroupedRow(
            "Driving income",
            icon = Icons.Rounded.AttachMoney,
            iconColor = MaterialTheme.apple.orange,
            subtitle = "Profit per km and per hour",
            showChevron = true,
            onClick = { vm.open(GaragePage.Gig) },
        )
        RowDivider()
        GroupedRow(
            "Recall check",
            icon = Icons.Rounded.Warning,
            iconColor = MaterialTheme.apple.red,
            subtitle = "Transport Canada's recall list for this model",
            showChevron = true,
            onClick = { vm.open(GaragePage.Recalls) },
        )
        RowDivider()
        GroupedRow(
            "Drivers",
            icon = Icons.Rounded.People,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = if (totals.size > 1) "${totals.size} drivers" else "Name who else drives your cars",
            showChevron = true,
            onClick = { vm.open(GaragePage.Drivers) },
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

    GarageList(title = "Energy and charging", subtitle = c?.name, onBack = onBack) {
        if (c == null) return@GarageList
        item {
            GroupedSection(
                header = "What powers it",
                footer = when {
                    !c.power.burnsFuel -> "Electric: log charges here instead of fill-ups, and the app stops asking about gas station stops for this car."
                    c.power.plugsIn -> "Plug-in hybrid: log fill-ups on the Fuel tab and charges here."
                    else -> "Fill-ups go on the Fuel tab."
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
                        Figure("Real use", s.kwhPer100Km?.let { "${oneDecimal(it)} kWh/100km" } ?: "–", Modifier.weight(1f))
                        Figure("Cost per km", s.costPerKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                        Figure("At home", s.homeShare?.let { "${(it * 100).toInt()}%" } ?: "–", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    val seasons = ChargeEconomy.seasonal(s, ZoneId.systemDefault())
                    Text(
                        when {
                            seasons != null -> "Winter ${oneDecimal(seasons.first)} kWh/100km, summer ${oneDecimal(seasons.second)}: " +
                                "${((seasons.first / seasons.second - 1) * 100).toInt()}% more in the cold."
                            s.kwhPer100Km == null -> "Charge to full twice and the real kWh/100km shows here, measured between full charges."
                            else -> "Winter and summer are compared once each has a measured stretch." +
                                if (c.power.burnsFuel) " Gas kilometres are taken off using the gas-only figure below." else ""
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
                    header = "On gas alone",
                    footer = "A plug-in hybrid's L/100km when the battery is empty (the maker's hybrid-mode figure works). " +
                        "With it, the kilometres your fill-ups account for are taken off, so kWh/100km is for electric driving only. Without it, none is shown.",
                ) {
                    InputRow("Gas-only consumption", gasOnly, {
                        gasOnly = it
                        vm.setPhevGasLitresPer100(c.id, parseNumber(it)?.takeIf { v -> v > 0 })
                    }, "6.5", unit = "L/100km", number = true)
                }
            }
        }
        item {
            GroupedSection(header = "Home electricity rate", footer = "Prices home charges for you. It's on your hydro bill, in dollars per kWh.") {
                InputRow("Rate", rate, {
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
                header = if (editing != null) "Change this charge" else "Log a charge",
                footer = if (homeCost != null && cost.isBlank()) "Cost at your home rate: ${formatMoney(homeCost)}" else null,
            ) {
                InputRow("Energy", kwh, { kwh = it }, "0.0", unit = "kWh", number = true)
                GroupedRow("Charged at home", subtitle = "Off for a public charger", trailing = { AppSwitch(atHome, { atHome = it }) })
                InputRow("Cost", cost, { cost = it }, if (homeCost != null) "From your home rate" else "0.00", unit = "$", number = true)
                GroupedRow("Charged to full", subtitle = "Turn off for a part charge", trailing = { AppSwitch(full, { full = it }) })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    if (editing != null) "Save changes" else "Add charge",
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
                    TintedButton("Cancel", onClick = {
                        editing = null
                        kwh = ""
                        cost = ""
                    })
                }
            }
        }
        val charges = summary?.charges.orEmpty().sortedByDescending { it.time }
        if (charges.isNotEmpty()) {
            item { SectionTitle("Charges", trailing = "Tap one to change it") }
            item {
                GroupedSection {
                    charges.forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            "${oneDecimal(x.kwh)} kWh · ${formatMoney(x.cost)}",
                            subtitle = listOf(shortDate(x.time), if (x.atHome) "Home" else "Public", if (x.isFull) "Full" else "Part").joinToString(" · "),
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
    IconButton(onClick = onClick) { Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = MaterialTheme.apple.red) }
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

    GarageList(title = "Tire sets", subtitle = "Km, tread and where they're stored", onBack = onBack) {
        sets.forEach { set ->
            item(key = "set-${set.id}") { TireSetCard(vm, set, TireLog.km(set, trips, now), treads, trips) }
        }
        item {
            GroupedSection(header = "Add a set", footer = "Putting a set on the car starts it counting that car's kilometres, and ticks off the seasonal tire swap in Upkeep.") {
                InputRow("Name", name, { name = it.take(30) }, "Winter tires")
                InputRow("Already driven on them", startKm, { startKm = it }, "0", unit = "km", number = true)
            }
            Spacer(Modifier.height(12.dp))
            val car = carId
            PrimaryButton("Add set", enabled = name.isNotBlank() && car != null, onClick = {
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
                    if (set.mountedSince != null) "On the car since ${shortDate(set.mountedSince)}" else "In storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (set.mountedSince != null) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DeleteButton { vm.deleteTireSet(set.id) }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Figure("Driven", formatKmWhole(km), Modifier.weight(1f))
            Figure(
                "Tread",
                latest?.let { "${oneDecimal(it.depthMm)} mm" } ?: "–",
                Modifier.weight(1f),
                color = when {
                    latest == null -> MaterialTheme.colorScheme.onSurface
                    latest.depthMm <= TireLog.MIN_TREAD_MM -> MaterialTheme.apple.red
                    latest.depthMm < TireLog.LOW_TREAD_MM -> MaterialTheme.apple.orange
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Figure("Left at this wear", left?.let { formatKmWhole(it) } ?: "–", Modifier.weight(1f))
        }
        InputRow("Tread depth now", depth, { depth = it }, "7.0", unit = "mm", number = true)
        InputRow("DOT date (week and year)", dot, { dot = it.take(8) }, "3523")
        InputRow("Stored at", note, { note = it.take(60) }, "Garage shelf, the tire shop…")
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (set.mountedSince == null) PrimaryButton("Put on the car", onClick = { vm.mountTireSet(set) })
            TintedButton("Save", onClick = {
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

    GarageList(title = "Driving income", subtitle = "What the driving really made", onBack = onBack) {
        item { SegmentedControl(listOf("This month", "Last month", "This year"), period, { period = it }) }
        item {
            GlassCard {
                Row {
                    Figure("Profit", formatMoney(s.profit), Modifier.weight(1f), color = if (s.profit < 0) MaterialTheme.apple.red else MaterialTheme.apple.green)
                    Figure("Per km", s.perKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                    Figure("Per hour", s.perHour?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                listOf("Income" to s.income, "Fuel and charging" to -s.fuel, "Upkeep and other costs" to -s.otherCosts).forEach { (label, v) ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(formatMoney(v), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${formatKmWhole(s.businessKm)} and ${formatDuration(s.businessMillis, zero = "0 min")} of drives marked Business. " +
                        "Costs are the business share (business km over all km) of everything the cars cost in the period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            GroupedSection(header = "Add income") {
                InputRow("Amount", amount, { amount = it }, "0.00", unit = "$", number = true)
                InputRow("Platform", platform, { platform = it.take(30) }, "Uber, DoorDash…")
            }
            Spacer(Modifier.height(12.dp))
            val value = parseNumber(amount)?.takeIf { it > 0 }
            PrimaryButton("Add", enabled = value != null, onClick = {
                if (value != null) {
                    vm.addIncome(Income(time = System.currentTimeMillis(), amount = value, platform = platform.trim().ifEmpty { null }))
                    amount = ""
                }
            })
        }
        if (incomes.isNotEmpty()) {
            item { SectionTitle("Income entered") }
            item {
                GroupedSection {
                    incomes.take(50).forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(x.platform ?: "Income", subtitle = shortDate(x.time), value = formatMoney(x.amount), trailing = { DeleteButton { vm.deleteIncome(x.id) } })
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
    GarageList(title = "Drivers", subtitle = "Who drives your cars", onBack = onBack) {
        item {
            GroupedSection(footer = "Pick who drove on any drive marked Someone else. Your own totals and the business logbook only ever count your drives.") {
                totals.forEachIndexed { i, r ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow(
                        r.name,
                        subtitle = "${r.drives} drives · ${formatDuration(r.millis, zero = "0 min")}" + if (r.driverId != null) " · tap for a weekly summary" else "",
                        value = formatKmWhole(r.km),
                        onClick = r.driverId?.let { id -> { summaryFor = drivers.firstOrNull { d -> d.id == id } } },
                        trailing = r.driverId?.let { id -> { DeleteButton { vm.deleteDriver(id) } } },
                    )
                }
            }
        }
        item {
            GroupedSection(header = "Add a driver") { InputRow("Name", name, { name = it.take(30) }, "Partner, kid, roommate") }
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Add", enabled = name.isNotBlank(), onClick = {
                vm.addDriver(name)
                name = ""
            })
        }
    }
}
