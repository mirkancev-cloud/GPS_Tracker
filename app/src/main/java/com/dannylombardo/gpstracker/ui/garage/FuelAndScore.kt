package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.DriveAnalysis
import com.dannylombardo.gpstracker.garage.FuelPlan
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.formatDuration
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.formatPricePerLitre
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.kmNumber
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Budget, range, your own price history, and the fuel reminders. */
@Composable
internal fun FuelPlannerScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val budget by vm.budget.collectAsStateWithLifecycle()
    val amount by vm.budgetAmount.collectAsStateWithLifecycle()
    val spent by vm.monthSpent.collectAsStateWithLifecycle()
    val garage by vm.garage.collectAsStateWithLifecycle()
    val prices by vm.prices.collectAsStateWithLifecycle()
    val lowFuel by vm.lowFuelReminder.collectAsStateWithLifecycle()
    val budgetAlert by vm.budgetAlert.collectAsStateWithLifecycle()
    var budgetText by rememberSaveable { mutableStateOf(plainNumber(amount)) }
    val shownCar by vm.carId.collectAsStateWithLifecycle()
    val insights = rememberGarageInsights(shownCar)

    GarageList(title = gs(R.string.gar_fuel_plan), subtitle = gs(R.string.gar_budget_range_and_prices), onBack = onBack) {
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val b = budget
                    val color = when {
                        b == null -> MaterialTheme.apple.orange
                        b.progress >= 1 -> MaterialTheme.apple.red
                        b.overPace -> MaterialTheme.apple.orange
                        else -> MaterialTheme.apple.green
                    }
                    ProgressRing(b?.progress ?: 0.0, color, size = 140.dp, thickness = 14.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(formatMoney(spent), style = MaterialTheme.typography.titleLarge.tabular())
                            GaugeLabel(if (b != null) gs(R.string.gar_of, formatMoney(b.budget)) else gs(R.string.gar_this_month))
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (b != null) {
                            Figure(if (b.left >= 0) gs(R.string.gar_left) else gs(R.string.gar_over), formatMoney(abs(b.left)), color = if (b.left >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.apple.red)
                            Figure(gs(R.string.gar_on_pace_for), formatMoney(b.projected), color = if (b.overPace) MaterialTheme.apple.orange else MaterialTheme.colorScheme.onSurface)
                            Figure(gs(R.string.gar_days_to_go), b.daysLeft.toString())
                        } else {
                            Text(gs(R.string.gar_set_a_budget_below_to_see_your), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_monthly_budget), footer = gs(R.string.gar_all_cars_together_leave_empty_for_no)) {
                InputRow(
                    gs(R.string.gar_budget),
                    budgetText,
                    {
                        budgetText = it
                        vm.setBudget(parseNumber(it)?.takeIf { v -> v > 0 })
                    },
                    "200",
                    unit = gs(R.string.gar_month),
                    number = true,
                )
            }
        }
        // Shows nothing until the car has full tanks in both winter and summer.
        garage?.let { g -> item { WinterFuelCard(g) } }
        garage?.let { g ->
            item { SectionTitle(gs(R.string.gar_range), trailing = g.car.name) }
            item {
                GlassCard {
                    val r = g.range
                    if (r == null) {
                        Text(
                            when {
                                g.spec?.fuelTankLitres == null -> gs(R.string.gar_add_the_tank_size_on_the_spec)
                                g.economy.averageLitresPer100Km == null -> gs(R.string.gar_log_two_full_fill_ups_to_learn)
                                else -> gs(R.string.gar_log_a_full_tank_to_start_the)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${r.kmLeft.roundToInt()}", style = MaterialTheme.typography.displaySmall.tabular())
                            Text(gs(R.string.gar_km_to_empty), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 6.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        FuelGaugeBar(r.tankShare)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            gs(R.string.gar_about_l_left_at_an_estimate_from, String.format(Locale.getDefault(), "%.0f", r.litresLeft), formatConsumption(g.economy.averageLitresPer100Km!!)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        prices?.takeIf { it.history.size >= 2 }?.let { p ->
            item { SectionTitle(gs(R.string.gar_what_you_pay), trailing = p.average?.let { gs(R.string.gar_avg, formatPricePerLitre(it)) }) }
            item {
                GlassCard {
                    PriceChart(p.history.map { it.pricePerLitre }, MaterialTheme.apple.orange, Modifier.fillMaxWidth().height(110.dp))
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        p.lowest?.let { Figure(gs(R.string.gar_lowest), formatPricePerLitre(it.pricePerLitre), color = MaterialTheme.apple.green) }
                        p.highest?.let { Figure(gs(R.string.gar_highest), formatPricePerLitre(it.pricePerLitre), color = MaterialTheme.apple.red) }
                        p.latestVsAverage?.let {
                            Figure(gs(R.string.gar_last_vs_avg), (if (it >= 0) "+" else "") + "${(it * 100).roundToInt()}%", color = if (it > 0) MaterialTheme.apple.red else MaterialTheme.apple.green)
                        }
                    }
                    p.cheapestDay?.let { day ->
                        Spacer(Modifier.height(12.dp))
                        Text(
                            gs(R.string.gar_you_usually_pay_least_on_s, day.getDisplayName(TextStyle.FULL, Locale.getDefault())) +
                                (p.cheapestDaySaving?.let { gs(R.string.gar_less_than_your_dearest_day, formatPricePerLitre(it)) } ?: "") + ".",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        gasPriceItems(insights)
        carBudgetItem(shownCar, garage?.car?.name)
        garage?.let { g ->
            val ranking = com.dannylombardo.gpstracker.garage.GradeCompare.rank(g.economy)
            item { SectionTitle(gs(R.string.gar_stations_and_grades), trailing = g.car.name) }
            item {
                GroupedSection(
                    footer = if (ranking.size < 2) {
                        gs(R.string.gar_fill_right_up_at_different_stations_or, com.dannylombardo.gpstracker.garage.GradeCompare.MIN_KM.roundToInt())
                    } else {
                        gs(R.string.gar_cheapest_per_100_km_first_this_cars)
                    },
                ) {
                    if (ranking.isEmpty()) {
                        GroupedRow(gs(R.string.gar_not_enough_full_tanks_yet), subtitle = gs(R.string.gar_ranks_appear_after_a_few_full_fill))
                    }
                    ranking.forEachIndexed { i, row ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            title = listOfNotNull(row.station ?: gs(R.string.gar_no_station), row.grade?.label).joinToString(" · "),
                            subtitle = gs(R.string.gar_km, formatConsumption(row.litresPer100Km), row.distanceKm.roundToInt()) +
                                if (row.tanks == 1) gs(R.string.gar_1_tank) else gs(R.string.gar_tanks, row.tanks),
                            value = gs(R.string.gar_100_km, formatMoney(row.costPer100Km)),
                        )
                    }
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_reminders)) {
                GroupedRow(
                    title = gs(R.string.gar_low_fuel),
                    subtitle = gs(R.string.gar_after_a_drive_when_the_estimated_range),
                    trailing = { AppSwitch(lowFuel, vm::setLowFuelReminder) },
                )
                RowDivider(16.dp)
                GroupedRow(
                    title = gs(R.string.gar_budget_alerts),
                    subtitle = gs(R.string.gar_at_80_of_the_months_budget_and),
                    trailing = { AppSwitch(budgetAlert, vm::setBudgetAlert) },
                )
            }
        }
    }
}

@Composable
private fun FuelGaugeBar(share: Double) {
    val red = MaterialTheme.apple.red
    val amber = MaterialTheme.apple.orange
    val green = MaterialTheme.apple.green
    Column {
        ProgressBar(share, if (share < 0.15) red else if (share < 0.35) amber else green, height = 12.dp)
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            GaugeLabel("E", Modifier.weight(1f))
            GaugeLabel("½", Modifier.weight(1f))
            GaugeLabel("F")
        }
    }
}

@Composable
internal fun PriceChart(values: List<Double>, color: Color, modifier: Modifier) {
    val grid = MaterialTheme.colorScheme.outlineVariant
    val spoken = if (values.size < 2) "" else gs(R.string.gar_price_chart_from_to_lowest_highest, formatPricePerLitre(values.first()), formatPricePerLitre(values.last()), formatPricePerLitre(values.min()), formatPricePerLitre(values.max()))
    Canvas(modifier.semantics { contentDescription = spoken }) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val max = values.max().let { if (it - min < 0.01) min + 0.01 else it }
        val step = size.width / (values.size - 1)
        fun y(v: Double) = (size.height - ((v - min) / (max - min) * size.height * 0.85 + size.height * 0.075)).toFloat()
        for (i in 0..2) {
            val gy = size.height * i / 2
            drawLine(grid, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        }
        val path = Path()
        values.forEachIndexed { i, v -> if (i == 0) path.moveTo(0f, y(v)) else path.lineTo(i * step, y(v)) }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.3f), Color.Transparent)))
        drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 4.dp.toPx(), Offset(size.width, y(values.last())))
    }
}

/** This week's driving score, what costs points, and every recent drive's score. */
@Composable
internal fun ScoreScreen(vm: GarageViewModel, onBack: () -> Unit, onOpenTrip: (Long) -> Unit) {
    val score by vm.score.collectAsStateWithLifecycle()
    val s = score
    GarageList(title = gs(R.string.gar_driving_score), subtitle = gs(R.string.gar_smooth_is_fast), onBack = onBack) {
        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing((s?.weekAverage ?: 0) / 100.0, scoreColor(s?.weekAverage), size = 140.dp, thickness = 14.dp) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s?.weekAverage?.toString() ?: "–", style = MaterialTheme.typography.displaySmall.tabular())
                            GaugeLabel(gs(R.string.gar_this_week))
                        }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Figure(gs(R.string.gar_last_week), s?.lastWeekAverage?.toString() ?: "–")
                        Figure(gs(R.string.gar_all_time), s?.allTimeAverage?.toString() ?: "–")
                    }
                }
            }
        }
        if (s != null) {
            item {
                GroupedSection(header = gs(R.string.gar_this_week_2), footer = gs(R.string.gar_hard_braking_and_launches_are_from_gps)) {
                    GroupedRow(title = gs(R.string.gar_hard_brakes), value = s.weekHardBrakes.toString())
                    RowDivider(16.dp)
                    GroupedRow(title = gs(R.string.gar_hard_launches), value = s.weekHardAccels.toString())
                    RowDivider(16.dp)
                    GroupedRow(title = gs(R.string.gar_time_over_120_km_h), value = gs(R.string.gar_min, s.weekMinutesOver120))
                    RowDivider(16.dp)
                    GroupedRow(title = gs(R.string.gar_driving_at_night), value = "${(s.weekNightShare * 100).roundToInt()}%")
                }
            }
            item {
                GlassCard {
                    GaugeLabel(gs(R.string.gar_how_it_works))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        gs(R.string.gar_every_drive_starts_at_100_points_come, DriveAnalysis.HARD_BRAKE) +
                            gs(R.string.gar_counted_per_100_km_for_the_share),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (s.recent.isNotEmpty()) item { SectionTitle(gs(R.string.gar_recent_drives)) }
            items(s.recent, key = { it.trip.id }) { d ->
                GlassCard(onClick = { onOpenTrip(d.trip.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val sc = d.insight.score
                        ProgressRing((sc ?: 0) / 100.0, scoreColor(sc), size = 48.dp, thickness = 5.dp) {
                            Text(sc?.toString() ?: "–", style = MaterialTheme.typography.titleSmall.tabular())
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${shortDate(d.trip.startTime)} · ${formatTime(d.trip.startTime)}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOfNotNull(
                                    "${kmNumber(d.trip.distanceMeters)} km",
                                    formatDuration((d.trip.endTime ?: d.trip.startTime) - d.trip.startTime),
                                    d.insight.hardBrakes.takeIf { it > 0 }?.let { gq(R.plurals.gar_hard_brakes_2, it, it) },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
