package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.shape.CircleShape
import com.dannylombardo.gpstracker.ui.theme.LocalDesigns
import com.dannylombardo.gpstracker.ui.theme.FuelCardDesign
import com.dannylombardo.gpstracker.ui.theme.FuelRowDesign
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.ui.theme.HeroColors
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.time.YearMonth

@Composable
internal fun FuelScreen(viewModel: MainViewModel, listState: LazyListState, padding: PaddingValues) {
    val economyByCar by viewModel.economyByCar.collectAsStateWithLifecycle()
    com.dannylombardo.gpstracker.ui.garage.ReviewOnFirstEconomy(economyByCar.values.any { it.averageLitresPer100Km != null })
    val fuelUpStats by viewModel.fuelUpStats.collectAsStateWithLifecycle()
    val fuelUps by viewModel.fuelUps.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val chargeContext = androidx.compose.ui.platform.LocalContext.current
    val charges by androidx.compose.runtime.remember {
        com.dannylombardo.gpstracker.data.AppDatabase.get(chargeContext).wave4Dao().observeCharges()
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    // With one car, "all cars" is that car.
    val shownCarId = viewedCarId ?: cars.singleOrNull()?.id
    val carNames = cars.associate { it.id to it.name }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ScreenHeader(stringResource(R.string.fuel_title), stringResource(R.string.fuel_subtitle)) }
        item {
            if (shownCarId != null) {
                EconomyCard(
                    economyByCar[shownCarId] ?: FuelEconomy.Summary(emptyList(), null),
                    fuelUps.firstOrNull(),
                    title = if (cars.size > 1) carNames[shownCarId] ?: stringResource(R.string.fuel_economy) else stringResource(R.string.fuel_economy),
                )
            } else {
                AllCarsEconomyCard(cars, economyByCar, fuelUps)
            }
        }
        val shownEconomy = shownCarId?.let { economyByCar[it] }
        if (shownEconomy != null && shownEconomy.fuelUps.isNotEmpty()) {
            item(key = "stats") { FuelStatsSection(shownEconomy) }
        }

        val suspects = shownEconomy?.let { com.dannylombardo.gpstracker.data.FuelCheck.suspects(it) }.orEmpty()
        fuelUps.firstOrNull { it.id in suspects }?.let { odd ->
            item(key = "suspect") {
                GlassCard(onClick = { viewModel.openFuelUp(odd) }) {
                    Text(
                        pluralStringResource(R.plurals.fuel_suspect_title, suspects.size, suspects.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        stringResource(R.string.fuel_suspect_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Quebec pump prices near the car (draws nothing elsewhere or when off).
        item(key = "gas-prices") {
            GasPricesCard(shownCarId, fuelUps, Modifier.padding(bottom = 12.dp), litresPer100Km = shownEconomy?.averageLitresPer100Km)
            TripCostEntry(viewModel, shownEconomy)
        }

        val thisMonth = YearMonth.now()
        // An electric or plug-in car's charging is its fuel, so it counts in the month's total.
        val monthCharging = charges.filter { (shownCarId == null || it.carId == shownCarId) && YearMonth.from(localDateOf(it.time)) == thisMonth }
            .sumOf { it.cost }
        val monthFuelUps = fuelUps.filter { YearMonth.from(localDateOf(it.time)) == thisMonth }
        if (monthCharging > 0) {
            item(key = "month-charging") {
                Text(
                    stringResource(R.string.fuel_month_charging, formatMoney(monthCharging)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "month") {
            SectionTitle(
                stringResource(R.string.fuel_this_month),
                trailing = (monthFuelUps.sumOf { f -> f.totalCost } + monthCharging).takeIf { it > 0 }?.let { formatMoney(it) },
                action = stringResource(R.string.fuel_see_all),
                onAction = viewModel::openFuelHistory,
            )
        }
        if (monthFuelUps.isEmpty()) {
            item(key = "month-empty") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconBadge(
                        Icons.Rounded.LocalGasStation,
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.tertiary,
                        size = 64.dp,
                    )
                    Text(
                        if (fuelUps.isEmpty()) stringResource(R.string.fuel_none_yet) else stringResource(R.string.fuel_none_this_month),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (fuelUps.isEmpty()) stringResource(R.string.fuel_empty_first)
                        else stringResource(R.string.fuel_empty_earlier),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    PrimaryButton(
                        stringResource(R.string.fuel_add_fill_up),
                        onClick = { viewModel.openFuelUp() },
                        icon = Icons.Rounded.Add,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        } else {
            items(monthFuelUps, key = { "fuel-${it.id}" }) { fuelUp ->
                SwipeToBin(onBin = { viewModel.moveFuelUpToBin(fuelUp.id) }, modifier = Modifier.animateItem()) {
                    FuelUpRow(
                        fuelUp,
                        fuelUpStats[fuelUp.id],
                        carName = fuelUp.carId?.let { carNames[it] }.takeIf { shownCarId == null },
                        onClick = { viewModel.openFuelUp(fuelUp) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EconomyCard(economy: FuelEconomy.Summary, latest: FuelUp?, title: String) {
    val onHero = HeroColors.content
    HeroCard(HeroColors.fuel, watermark = Icons.Rounded.LocalGasStation) {
        run {
            Text(title, style = MaterialTheme.typography.titleMedium, color = onHero)
            val average = economy.averageLitresPer100Km
            if (average != null) {
                val stretches = economy.intervals.count { it.litresPer100Km != null }
                when (LocalDesigns.current.fuelCard) {
                    FuelCardDesign.Classic -> GaugeEconomy(average, stretches, onHero)
                    FuelCardDesign.BigNumber -> BigNumberEconomy(average, stretches, onHero)
                    FuelCardDesign.Meter -> MeterEconomy(average, stretches, onHero)
                }
            } else {
                Text(
                    if (latest == null) stringResource(R.string.fuel_hint_first)
                    else stringResource(R.string.fuel_hint_once_more),
                    style = MaterialTheme.typography.bodyLarge,
                    color = onHero,
                )
            }
            // Nothing to show yet: skip the rows of dashes.
            if (latest == null && economy.fuelUps.isEmpty()) return@run
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(
                    stringResource(R.string.fuel_since_full),
                    economy.distanceSinceLastFullMeters?.let(::formatKm) ?: "–",
                    onHero,
                    Modifier.weight(1f),
                )
                HeroStat(
                    stringResource(R.string.fuel_last_price),
                    latest?.let { formatPricePerLitre(it.pricePerLitre) } ?: "–",
                    onHero,
                    Modifier.weight(1f),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(
                    stringResource(R.string.fuel_cost_per_km),
                    economy.averageCostPerKm?.let(::formatCostPerKm) ?: "–",
                    onHero,
                    Modifier.weight(1f),
                )
                HeroStat(
                    stringResource(R.string.fuel_km_per_fill),
                    economy.averageDistanceBetweenMeters?.let(::formatKm) ?: "–",
                    onHero,
                    Modifier.weight(1f),
                )
            }
        }
    }
}

/** The original economy design: a gauge dial beside the big number. */
@Composable
private fun GaugeEconomy(average: Double, stretches: Int, onHero: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // An economy gauge: green when frugal, amber, then red when thirsty.
        val top = gaugeMax(maxOf(average * 1.4, 15.0), 5.0, 15.0)
        Gauge(
            value = average.toFloat(),
            max = top,
            valueText = consumptionNumber(average),
            unit = consumptionUnit(),
            zones = listOf(
                GaugeZone(0f, 7f, Color(0xFF7CFFB2).copy(alpha = 0.85f)),
                GaugeZone(7f, 11f, Color.White.copy(alpha = 0.55f)),
                GaugeZone(11f, top, Color(0xFF5A0000).copy(alpha = 0.6f)),
            ),
            majorStep = top / 5,
            content = onHero,
            needle = onHero,
            modifier = Modifier.weight(1.1f),
        )
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.fuel_real_economy), style = MaterialTheme.typography.labelMedium, color = onHero.copy(alpha = 0.8f))
            BigNumber(consumptionNumber(average), if (consumptionUnit() == "mpg") "mpg" else "L", color = onHero, style = MaterialTheme.typography.displaySmall)
            Text(
                pluralStringResource(R.plurals.fuel_measured_over_cap, stretches, stretches),
                style = MaterialTheme.typography.bodySmall,
                color = onHero.copy(alpha = 0.75f),
            )
        }
    }
}

/** The verdict on an economy figure, and its colour on the fuel card. */
@Composable
private fun verdict(average: Double): Pair<String, Color> = when {
    average < 7 -> stringResource(R.string.fuel_verdict_frugal) to Color(0xFF7CFFB2)
    average < 11 -> stringResource(R.string.fuel_verdict_average) to Color.White
    else -> stringResource(R.string.fuel_verdict_thirsty) to Color(0xFFFFB4A8)
}

/** Just the number, big, with a verdict pill. */
@Composable
private fun BigNumberEconomy(average: Double, stretches: Int, onHero: Color) {
    val (word, tone) = verdict(average)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BigNumber(consumptionNumber(average), consumptionUnit(), color = onHero, style = MaterialTheme.typography.displayLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .background(onHero.copy(alpha = 0.16f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).background(tone, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(word, style = MaterialTheme.typography.labelLarge, color = onHero)
            }
            Spacer(Modifier.width(10.dp))
            Text(
                pluralStringResource(R.plurals.fuel_over_tanks, stretches, stretches),
                style = MaterialTheme.typography.bodySmall,
                color = onHero.copy(alpha = 0.75f),
            )
        }
    }
}

/** A green-to-red bar with a marker where the car sits. */
@Composable
private fun MeterEconomy(average: Double, stretches: Int, onHero: Color) {
    val top = gaugeMax(maxOf(average * 1.4, 15.0), 5.0, 15.0)
    val (word, _) = verdict(average)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            BigNumber(consumptionNumber(average), consumptionUnit(), color = onHero, style = MaterialTheme.typography.displaySmall, modifier = Modifier.weight(1f))
            Text(word, style = MaterialTheme.typography.titleMedium, color = onHero, modifier = Modifier.padding(bottom = 6.dp))
        }
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val barTop = 10.dp.toPx()
            val barHeight = 12.dp.toPx()
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFF7CFFB2), Color(0xFFFFF59D), Color(0xFFFFB74D), Color(0xFF5A0000))),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = CornerRadius(barHeight / 2),
            )
            val x = (size.width * (average / top).toFloat()).coerceIn(barHeight / 2, size.width - barHeight / 2)
            drawCircle(onHero, radius = 11.dp.toPx(), center = Offset(x, barTop + barHeight / 2))
            drawCircle(Color.Black.copy(alpha = 0.55f), radius = 5.dp.toPx(), center = Offset(x, barTop + barHeight / 2))
        }
        Row(Modifier.fillMaxWidth()) {
            Text("0", style = MaterialTheme.typography.labelSmall, color = onHero.copy(alpha = 0.75f))
            Spacer(Modifier.weight(1f))
            Text(
                pluralStringResource(R.plurals.fuel_measured_over, stretches, stretches),
                style = MaterialTheme.typography.labelSmall,
                color = onHero.copy(alpha = 0.75f),
            )
            Spacer(Modifier.weight(1f))
            Text(String.format(java.util.Locale.getDefault(), "%.0f", top), style = MaterialTheme.typography.labelSmall, color = onHero.copy(alpha = 0.75f))
        }
    }
}

/** Every car's own L/100km side by side; they're never mixed, since cars burn fuel differently. */
@Composable
private fun AllCarsEconomyCard(cars: List<Car>, economyByCar: Map<Long, FuelEconomy.Summary>, fuelUps: List<FuelUp>) {
    val onHero = HeroColors.content
    HeroCard(HeroColors.fuel, watermark = Icons.Rounded.LocalGasStation) {
        run {
            Text(stringResource(R.string.fuel_economy_by_car), style = MaterialTheme.typography.titleMedium, color = onHero)
            cars.forEach { car ->
                val economy = economyByCar[car.id]
                val average = economy?.averageLitresPer100Km
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                        Text(
                            car.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = onHero,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val details = listOfNotNull(
                            economy?.averageCostPerKm?.let(::formatCostPerKm),
                            economy?.averageDistanceBetweenMeters?.let { stringResource(R.string.fuel_per_fill_up, formatKm(it)) },
                        )
                        if (details.isNotEmpty()) {
                            Text(
                                details.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = onHero.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (average != null) {
                        BigNumber(consumptionNumber(average), consumptionUnit(), color = onHero, style = MaterialTheme.typography.headlineLarge)
                    } else {
                        Text(
                            stringResource(R.string.fuel_needs_two),
                            style = MaterialTheme.typography.bodyMedium,
                            color = onHero.copy(alpha = 0.75f),
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(stringResource(R.string.fuel_spent_all), formatMoney(fuelUps.sumOf { it.totalCost }), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.fuel_litres_all), formatLitres(fuelUps.sumOf { it.litres }), onHero, Modifier.weight(1f))
            }
        }
    }
}

/** The shown car's all-time fuel numbers, as a grid of tiles under the economy card. */
@Composable
private fun FuelStatsSection(economy: FuelEconomy.Summary) {
    val fuelUps = economy.fuelUps
    val apple = MaterialTheme.apple
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(stringResource(R.string.fuel_all_time))
        StatRow {
            StatTile(Icons.Rounded.Payments, stringResource(R.string.fuel_spent_on_fuel), formatMoney(fuelUps.sumOf { it.totalCost }), Modifier.weight(1f), apple.green)
            StatTile(Icons.Rounded.WaterDrop, stringResource(R.string.fuel_litres_bought), formatLitres(fuelUps.sumOf { it.litres }), Modifier.weight(1f), apple.blue)
        }
        StatRow {
            StatTile(
                Icons.Rounded.Sell,
                stringResource(R.string.fuel_average_price),
                economy.averagePricePerLitre?.let(::formatPricePerLitre) ?: "–",
                Modifier.weight(1f),
                apple.green,
            )
            StatTile(
                Icons.Rounded.Receipt,
                stringResource(R.string.fuel_average_fill),
                formatMoney(fuelUps.sumOf { it.totalCost } / fuelUps.size),
                Modifier.weight(1f),
                apple.teal,
            )
        }
        StatRow {
            StatTile(
                Icons.Rounded.Event,
                stringResource(R.string.fuel_between),
                economy.averageMillisBetween?.let(::formatGap) ?: "–",
                Modifier.weight(1f),
                apple.orange,
            )
            StatTile(
                Icons.Rounded.LocalGasStation,
                stringResource(R.string.fuel_fill_ups),
                fuelUps.size.toString(),
                Modifier.weight(1f),
                apple.indigo,
            )
        }
        if (economy.intervals.count { it.litresPer100Km != null } >= 2) {
            StatRow {
                StatTile(
                    Icons.Rounded.Eco,
                    stringResource(R.string.fuel_best_tank),
                    economy.bestLitresPer100Km?.let(::formatConsumption) ?: "–",
                    Modifier.weight(1f),
                    apple.green,
                )
                StatTile(
                    Icons.Rounded.LocalFireDepartment,
                    stringResource(R.string.fuel_worst_tank),
                    economy.worstLitresPer100Km?.let(::formatConsumption) ?: "–",
                    Modifier.weight(1f),
                    apple.red,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FuelUpRow(fuelUp: FuelUp, stats: FuelEconomy.FuelUpStats?, carName: String? = null, onClick: (() -> Unit)?) {
    when (val design = LocalDesigns.current.fuelRow) {
        FuelRowDesign.Classic ->
            GlassCard(onClick = onClick, contentPadding = PaddingValues(0.dp)) { FuelUpRowContent(fuelUp, stats, carName) }
        else -> AltFuelUpRow(design, fuelUp, stats, carName, onClick)
    }
}

@Composable
private fun FuelUpRowContent(fuelUp: FuelUp, stats: FuelEconomy.FuelUpStats?, carName: String?) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(
            Icons.Rounded.LocalGasStation,
            container = MaterialTheme.colorScheme.tertiaryContainer,
            content = MaterialTheme.colorScheme.tertiary,
            size = 44.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(fuelUp.stationName ?: stringResource(R.string.fuel_fill_up), style = MaterialTheme.typography.titleSmall)
            Text(
                "${formatDayAndDate(fuelUp.time)}, ${formatTime(fuelUp.time)}" + (carName?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.fuel_litres_at_price, formatLitres(fuelUp.litres), formatPricePerLitre(fuelUp.pricePerLitre)) +
                    if (fuelUp.isFullTank) "" else " · " + stringResource(R.string.fuel_part_fill),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            stats?.distanceSincePreviousMeters?.let {
                Text(
                    stringResource(R.string.fuel_since_last, formatKm(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val litresPer100Km = stats?.litresPer100Km
            val costPerKm = stats?.costPerKm
            if (litresPer100Km != null || costPerKm != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    litresPer100Km?.let {
                        Pill(formatConsumption(it), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                    }
                    costPerKm?.let {
                        Pill(formatCostPerKm(it), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(formatMoney(fuelUp.totalCost), style = MaterialTheme.typography.titleMedium.tabular())
    }
}
