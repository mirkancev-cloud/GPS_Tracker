package com.dannylombardo.gpstracker.ui.garage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Co2
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.TipsAndUpdates
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.garage.Co2
import com.dannylombardo.gpstracker.garage.GasPrices
import com.dannylombardo.gpstracker.garage.SafeStreak
import com.dannylombardo.gpstracker.garage.WinterTires
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.formatLitres
import com.dannylombardo.gpstracker.ui.formatPricePerLitre
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The insight cards: score trend and tip, the safe-driving streak, gas price history,
 * CO2 and the winter tire card. Each screen hooks them in with one or two lines, so the
 * screens themselves barely change.
 */

/** What the Garage screens need from [InsightsViewModel], collected once per screen. */
internal class GarageInsights(
    val winterTires: WinterTires.Reminder?,
    val winterEnabled: Boolean,
    val co2Months: List<Co2.Month>,
    val gasPrices: GasPrices.Summary?,
    val onDismissWinterTires: (WinterTires.Reminder) -> Unit,
    val onWinterEnabled: (Boolean) -> Unit,
)

/** The insights for the Garage pages; [carId] picks whose gas prices to show. */
@Composable
internal fun rememberGarageInsights(carId: Long?): GarageInsights {
    val vm: InsightsViewModel = viewModel()
    val winter by vm.winterTires.collectAsStateWithLifecycle()
    val winterOn by vm.winterEnabled.collectAsStateWithLifecycle()
    val co2 by vm.co2Months.collectAsStateWithLifecycle()
    val gas by remember(carId) { vm.gasPrices(carId) }.collectAsStateWithLifecycle(initialValue = null)
    // Winter tires are a car thing: no reminder for a motorcycle, sled or ATV.
    val type = com.dannylombardo.gpstracker.ui.rememberVehicleType(carId)
    return GarageInsights(winter.takeIf { type.hasWinterTireReminder }, winterOn, co2, gas, vm::dismissWinterTires, vm::setWinterEnabled)
}

/** The seasonal winter tire card, while one is due. */
internal fun LazyListScope.winterTireItem(insights: GarageInsights) {
    val reminder = insights.winterTires ?: return
    item(key = "winter-tires") { WinterTireCard(reminder, onDismiss = { insights.onDismissWinterTires(reminder) }) }
}

/** The CO2 card for the Garage's fuel section. */
internal fun LazyListScope.co2Item(insights: GarageInsights) {
    // Hidden until at least one car has a real L/100km to work from.
    if (insights.co2Months.none { it.kg > 0 }) return
    item(key = "co2") { Co2Card(insights.co2Months) }
}

/** Month-by-month prices and the cheapest station, for the Fuel plan page. */
internal fun LazyListScope.gasPriceItems(insights: GarageInsights) {
    val prices = insights.gasPrices ?: return
    item(key = "gas-history-title") {
        SectionTitle("Your gas prices", trailing = "${prices.months.size} month${if (prices.months.size == 1) "" else "s"}")
    }
    item(key = "gas-history") { GasPriceCard(prices) }
}

/** The switch for the winter tire card, on the Upkeep page next to the tire jobs. */
internal fun LazyListScope.winterTireSettingItem(insights: GarageInsights) {
    item(key = "winter-tire-setting") {
        GroupedSection(
            header = "Seasonal reminder",
            footer = "Quebec requires winter tires from December 1 to March 15. A card shows in the Garage from October 15 to book the swap, and from March 16 to swap back.",
        ) {
            GroupedRow(
                title = "Winter tire reminder",
                icon = Icons.Rounded.AcUnit,
                iconColor = MaterialTheme.apple.blue,
                trailing = { AppSwitch(insights.winterEnabled, insights.onWinterEnabled) },
            )
        }
    }
}

/** The score trend, tip and streak, for the Stats tab under the driving score. */
internal fun LazyListScope.drivingInsightItems(trend: ScoreTrend?, streak: SafeStreak.Summary?) {
    if (streak != null && streak.days.isNotEmpty()) item(key = "safe-streak") { SafeStreakCard(streak) }
    if (trend != null && trend.weeks.any { it.average != null }) item(key = "score-trend") { ScoreTrendCard(trend) }
}

/** The Stats tab's driving insights, collected from [InsightsViewModel]. */
@Composable
internal fun rememberDrivingInsights(): Pair<ScoreTrend?, SafeStreak.Summary?> {
    val vm: InsightsViewModel = viewModel()
    val trend by vm.scoreTrend.collectAsStateWithLifecycle()
    val streak by vm.streak.collectAsStateWithLifecycle()
    return trend to streak
}

@Composable
private fun WinterTireCard(reminder: WinterTires.Reminder, onDismiss: () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(Icons.Rounded.AcUnit, MaterialTheme.apple.blue)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(reminder.title, style = MaterialTheme.typography.titleMedium)
                Text(reminder.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "Hide until next season with ×, or turn it off in Upkeep.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.apple.tertiaryLabel,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Hide until next season", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** The streak, with this week as a Monday-to-Sunday strip. */
@Composable
private fun SafeStreakCard(s: SafeStreak.Summary) {
    val today = LocalDate.now()
    val byDate = s.week(today).associateBy { it.date }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.LocalFireDepartment, if (s.current > 0) MaterialTheme.apple.orange else MaterialTheme.apple.secondaryLabel)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (s.current == 1) "1 smooth day" else "${s.current} smooth days",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "Every drive scoring ${SafeStreak.SMOOTH_SCORE}+ · best ${s.best}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Icon(
                    Icons.Rounded.AcUnit,
                    contentDescription = null,
                    tint = if (s.freezeLeftThisWeek) MaterialTheme.apple.blue else MaterialTheme.apple.tertiaryLabel,
                    modifier = Modifier.size(18.dp),
                )
                GaugeLabel(if (s.freezeLeftThisWeek) "Freeze ready" else "Freeze used")
            }
        }
        Spacer(Modifier.height(14.dp))
        val monday = WeeklySummary.weekStartOf(today)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (0L..6L).forEach { offset ->
                val date = monday.plusDays(offset)
                StreakDay(date, byDate[date]?.state, isFuture = date.isAfter(today))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Days you don't drive don't count either way. One rough day a week is forgiven by the freeze.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StreakDay(date: LocalDate, state: SafeStreak.DayState?, isFuture: Boolean) {
    val color = when (state) {
        SafeStreak.DayState.SMOOTH -> MaterialTheme.apple.green
        SafeStreak.DayState.FORGIVEN -> MaterialTheme.apple.blue
        SafeStreak.DayState.ROUGH -> MaterialTheme.apple.red
        null -> MaterialTheme.apple.fill
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.size(30.dp).background(if (isFuture) Color.Transparent else color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                SafeStreak.DayState.SMOOTH -> Icon(Icons.Rounded.Check, contentDescription = "Smooth", tint = Color.White, modifier = Modifier.size(18.dp))
                SafeStreak.DayState.FORGIVEN -> Icon(Icons.Rounded.AcUnit, contentDescription = "Forgiven", tint = Color.White, modifier = Modifier.size(16.dp))
                SafeStreak.DayState.ROUGH -> Icon(Icons.Rounded.Close, contentDescription = "Rough", tint = Color.White, modifier = Modifier.size(16.dp))
                null -> Unit
            }
        }
        GaugeLabel(date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()))
    }
}

/** Eight weeks of average score as bars, and the one tip that would help most. */
@Composable
private fun ScoreTrendCard(t: ScoreTrend) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Score, last ${t.weeks.size} weeks", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            t.change?.let { c ->
                Text(
                    when {
                        c > 0 -> "Up $c"
                        c < 0 -> "Down ${-c}"
                        else -> "Steady"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        c > 0 -> MaterialTheme.apple.green
                        c < 0 -> MaterialTheme.apple.red
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.weeks.forEach { w ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        w.average?.toString() ?: "",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        val share = (w.average ?: 0) / 100f
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(if (w.average == null) 0.04f else share.coerceAtLeast(0.04f))
                                .background(if (w.average == null) MaterialTheme.apple.fill else scoreColor(w.average), RoundedCornerShape(6.dp)),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        w.weekStart.dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.apple.tertiaryLabel,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        GaugeLabel("Weeks starting on these days", Modifier.padding(top = 2.dp))
        t.tip?.let { tip ->
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Top) {
                IconTile(Icons.Rounded.TipsAndUpdates, if (tip.weakness == null) MaterialTheme.apple.green else MaterialTheme.apple.yellow, size = 30)
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tip.title, style = MaterialTheme.typography.titleSmall)
                    Text(tip.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** This month's CO2, the last few months as bars, and what's missing from the total. */
@Composable
private fun Co2Card(months: List<Co2.Month>) {
    val latest = months.last()
    val previous = months.getOrNull(months.size - 2)
    val max = months.maxOf { it.kg }.coerceAtLeast(1.0)
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.Co2, MaterialTheme.apple.teal)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("CO₂ from your driving", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${monthName(latest.month)}: ${formatKg(latest.kg)} from ${formatLitres(latest.litres)}" +
                        (previous?.takeIf { it.kg > 0 }?.let { p -> " · ${comparedWith(latest.kg, p.kg, monthName(p.month))}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            months.forEach { m ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight((m.kg / max).toFloat().coerceIn(0.04f, 1f))
                                .background(if (m == latest) MaterialTheme.apple.teal else MaterialTheme.apple.teal.copy(alpha = 0.4f), RoundedCornerShape(6.dp)),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    GaugeLabel(m.month.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()))
                }
            }
        }
        val skipped = latest.skippedDrives
        Spacer(Modifier.height(10.dp))
        Text(
            "From each car's real L/100km and the fuel it burns (2.31 kg a litre of gasoline, 2.68 diesel)." +
                if (skipped > 0) " ${if (skipped == 1) "1 drive" else "$skipped drives"} this month left out until that car has two full fill-ups." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Monthly average price as a line, the latest months as rows, and the cheapest station. */
@Composable
private fun GasPriceCard(p: GasPrices.Summary) {
    GlassCard {
        if (p.months.size >= 2) {
            PriceChart(p.months.map { it.averagePrice }, MaterialTheme.apple.orange, Modifier.fillMaxWidth().height(100.dp))
            Spacer(Modifier.height(12.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            p.latest?.let { Figure(monthName(it.month), formatPricePerLitre(it.averagePrice)) }
            p.changeFromPreviousMonth?.let { c ->
                Figure(
                    "vs month before",
                    (if (c >= 0) "+" else "−") + formatPricePerLitre(abs(c)).removeSuffix("/L"),
                    color = if (c > 0.0005) MaterialTheme.apple.red else if (c < -0.0005) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurface,
                )
            }
            Figure("Average", formatPricePerLitre(p.overallAverage))
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            p.months.takeLast(4).reversed().forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${monthName(m.month)} ${m.month.year}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Text(
                        "${m.fillUps} fill-up${if (m.fillUps == 1) "" else "s"} · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(formatPricePerLitre(m.averagePrice), style = MaterialTheme.typography.bodyMedium.tabular())
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(
                Icons.Rounded.LocalGasStation,
                contentDescription = null,
                tint = MaterialTheme.apple.green,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            val station = p.cheapestStation
            Text(
                when {
                    station != null -> "Cheapest for you: ${station.name}, ${formatPricePerLitre(station.averagePrice)} on average" +
                        (p.cheapestStationSaving?.takeIf { it > 0.0005 }?.let { " (${formatPricePerLitre(it).removeSuffix("/L")} a litre under your average)" } ?: "") + "."
                    p.stationsCompared == 1 -> "Fill up at a second station to see which is cheapest for you."
                    else -> "Fill-ups with a station name show which station is cheapest for you."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * "About 2.3 kg of CO₂" for one drive, from its car's L/100km. Nothing shows when the car
 * has no consumption figure yet, or for a drive that wasn't in one of your cars.
 */
@Composable
internal fun DriveCo2Line(trip: Trip) {
    if (!trip.countsForCar) return
    val vm: InsightsViewModel = viewModel()
    val cars by vm.carFuel.collectAsStateWithLifecycle()
    val co2 = remember(trip, cars) { Co2.forDrive(trip, trip.carId?.let(cars::get)) } ?: return
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Co2, contentDescription = null, tint = MaterialTheme.apple.teal, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            "About ${formatKg(co2.kg)} of CO₂ from ${formatLitres(co2.litres)} of fuel at ${formatConsumption(co2.litresPer100Km)}" +
                when (co2.source) {
                    Co2.Source.STRETCH -> ", this tank's figure"
                    Co2.Source.CAR_AVERAGE -> ", this car's average"
                    Co2.Source.RATED -> ", its rated figure"
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatKg(kg: Double): String =
    if (kg < 10) String.format(Locale.getDefault(), "%.1f kg", kg) else String.format(Locale.getDefault(), "%,.0f kg", kg)

private fun monthName(month: java.time.YearMonth): String = month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())

/** "up 12% on November", "down 5% on November" or "same as November". */
private fun comparedWith(now: Double, before: Double, beforeName: String): String {
    val pct = ((now / before - 1) * 100).roundToInt()
    return when {
        pct > 0 -> "up $pct% on $beforeName"
        pct < 0 -> "down ${-pct}% on $beforeName"
        else -> "same as $beforeName"
    }
}
