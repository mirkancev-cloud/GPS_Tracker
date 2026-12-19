package com.dannylombardo.gpstracker.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.FillAdvice
import com.dannylombardo.gpstracker.data.FuelGrade
import com.dannylombardo.gpstracker.data.NearbyPriceHistory
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.QuebecGasPriceStore
import com.dannylombardo.gpstracker.data.QuebecGasPrices
import com.dannylombardo.gpstracker.data.SharedPriceStore
import com.dannylombardo.gpstracker.data.SharedPrices
import com.dannylombardo.gpstracker.data.QuebecGasPrices.Freshness
import com.dannylombardo.gpstracker.data.TripRepository
import com.dannylombardo.gpstracker.trips.Place
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Where "nearby" is measured from: where the last recorded drive ended, which is where the
 * car is. The app doesn't switch GPS on just to list prices.
 */
internal suspend fun lastParkedPlace(context: Context): Place? {
    val repository = TripRepository.get(context)
    val last = repository.observeFinishedTrips().first().firstOrNull { !it.isManual && it.deletedAt == null } ?: return null
    return repository.lastPoint(last.id)?.let { Place("Where you last parked", null, it.latitude, it.longitude) }
}

/** The grade to look prices up for. The Régie lists no mid-grade, so that falls back to regular. */
private fun priceGrade(grade: FuelGrade?): FuelGrade = grade?.takeIf { it != FuelGrade.MID_GRADE } ?: FuelGrade.REGULAR

/** "159.4¢", the way the pumps show it. */
private fun formatCents(dollarsPerLitre: Double): String = String.format(Locale.getDefault(), "%.1f¢", dollarsPerLitre * 100)

/**
 * The Fuel tab's list of nearby stations, cheapest first for the grade [carId] takes, from
 * the Régie de l'énergie's open file (Quebec only: elsewhere no station is near, so nothing
 * is drawn). Opening this is what asks for a newer file, at most once an hour.
 */
@Composable
internal fun GasPricesCard(carId: Long?, fuelUps: List<FuelUp>, modifier: Modifier = Modifier, litresPer100Km: Double? = null) {
    val context = LocalContext.current
    if (!QuebecGasPriceStore.isActive(context)) return
    LaunchedEffect(Unit) { QuebecGasPriceStore.refreshIfDue(context) }
    val feed by QuebecGasPriceStore.feed.collectAsStateWithLifecycle()
    val here by produceState<Place?>(null) { value = lastParkedPlace(context) }
    val current = feed ?: return
    val place = here ?: return
    val grade = priceGrade(FuelGrade.lastFor(carId, fuelUps))
    val now = System.currentTimeMillis()
    val freshness = QuebecGasPrices.freshness(current.generatedAt, now)
    val nearby = remember(current, place, grade) {
        QuebecGasPrices.nearby(current.stations, place.latitude, place.longitude, grade)
    }
    // Outside Quebec, or nowhere near a listed station: say nothing.
    if (nearby.isEmpty()) return
    val french = Locale.getDefault().language == "fr"
    // "Fill now or wait?": today's typical price against the days this phone has seen, and
    // whether a cheaper station is worth the drive. Only from prices fresh enough to show.
    val today = java.time.LocalDate.now().toEpochDay()
    val typical = FillAdvice.typicalPrice(nearby).takeIf { freshness == Freshness.FRESH }
    LaunchedEffect(typical, grade) { typical?.let { NearbyPriceHistory.record(context, grade, today, it) } }
    val hints = remember(nearby, typical, fuelUps, litresPer100Km) {
        if (typical == null) {
            emptyList()
        } else {
            val mine = fuelUps.filter { it.deletedAt == null && it.carId == carId || carId == null }
            val recent = mine.filter { it.time >= now - 45L * 86_400_000 }
            val fill = FillAdvice.usualFill(mine.sortedByDescending { it.time }.take(6).map { it.litres })
            listOfNotNull(
                FillAdvice.standing(typical, today, NearbyPriceHistory.forGrade(context, grade), recent.map { it.pricePerLitre })
                    ?.let { FillAdvice.standingText(it, french) },
                FillAdvice.bestDetour(nearby, fill, litresPer100Km)?.let { FillAdvice.detourText(it, fill, french) },
            )
        }
    }
    // Drivers' own reports, shown beside the Régie's prices when that's turned on.
    val sharing = SharedPriceStore.isOn(context)
    if (sharing) LaunchedEffect(Unit) { SharedPriceStore.refreshIfDue(context) }
    val shared by SharedPriceStore.reports.collectAsStateWithLifecycle()
    var reporting by remember { mutableStateOf<QuebecGasPrices.Nearby?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(
            if (french) "Prix de l'essence à proximité" else "Gas prices nearby",
            trailing = current.generatedAt?.takeIf { freshness != Freshness.HIDDEN }?.let {
                (if (french) "Mis à jour " else "Updated ") + formatTime(it)
            },
        )
        if (freshness == Freshness.HIDDEN) {
            Text(
                if (french) "Les prix datent de plus d'une journée et ne sont pas affichés. Ils reviendront à la prochaine mise à jour."
                else "The prices are more than a day old, so they aren't shown. They'll be back with the next update.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            return@Column
        }
        GroupedSection {
            nearby.forEachIndexed { index, item ->
                if (index > 0) RowDivider()
                GroupedRow(
                    item.station.title,
                    icon = Icons.Rounded.LocalGasStation,
                    iconColor = if (index == 0) MaterialTheme.apple.green else MaterialTheme.apple.orange,
                    subtitle = listOfNotNull(
                        listOfNotNull(formatKm(item.meters), item.station.address).joinToString(" · "),
                        // Never in place of the Régie's price: beside it, saying whose it is and how old.
                        if (sharing) SharedPrices.latest(shared.orEmpty(), SharedPrices.stationId(item.station), grade, now)?.let { SharedPrices.label(it, now, french) } else null,
                    ).joinToString("\n"),
                    onClick = if (sharing) ({ reporting = item }) else null,
                    trailing = {
                        Text(
                            formatCents(item.price),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            // Greyed when the file is getting old.
                            color = if (freshness == Freshness.STALE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
            }
        }
        if (sharing) {
            Text(
                if (french) "Touchez une station pour signaler le prix que vous y voyez." else "Tap a station to report the price you see there.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        reporting?.let { item -> ReportPriceDialog(item, grade, french, onDone = { reporting = null }) }
        if (hints.isNotEmpty()) {
            GlassCard {
                Text(if (french) "Faire le plein maintenant ou attendre ?" else "Fill now or wait?", style = MaterialTheme.typography.titleSmall)
                hints.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp)) }
                Text(
                    if (french) "Un indice tiré des prix passés, pas une prévision." else "A hint from past prices, not a forecast.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (french) "${gradeLabelFr(grade)}, à moins de 10 km d'où vous avez stationné." else "${grade.label}, within 10 km of where you last parked."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (freshness == Freshness.STALE) {
                Text(
                    if (french) "Ces prix datent de plus de 3 heures et ont peut-être changé." else "These prices are more than 3 hours old and may have changed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                QuebecGasPrices.attribution(french),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun gradeLabelFr(grade: FuelGrade) = when (grade) {
    FuelGrade.REGULAR, FuelGrade.MID_GRADE -> "Ordinaire"
    FuelGrade.PREMIUM -> "Super"
    FuelGrade.DIESEL -> "Diesel"
}

/**
 * For a new fill-up at a station the Régie lists: fills in that station's posted price for
 * the grade as a starting point, once, and only into an empty field. It's a guess to check
 * against the pump, so it stays editable and a message says where it came from.
 */
@Composable
internal fun GasPricePrefill(draft: FuelUp, grade: FuelGrade?, priceIsEmpty: Boolean, onPrice: (String) -> Unit) {
    val context = LocalContext.current
    var done by remember(draft) { mutableStateOf(false) }
    val latitude = draft.latitude
    val longitude = draft.longitude
    if (done || draft.id != 0L || latitude == null || longitude == null || !QuebecGasPriceStore.isActive(context)) return
    val feed by QuebecGasPriceStore.feed.collectAsStateWithLifecycle()
    LaunchedEffect(draft) { QuebecGasPriceStore.refreshIfDue(context) }
    LaunchedEffect(feed, grade, priceIsEmpty) {
        val current = feed ?: return@LaunchedEffect
        if (!priceIsEmpty) return@LaunchedEffect
        if (QuebecGasPrices.freshness(current.generatedAt, System.currentTimeMillis()) == Freshness.HIDDEN) return@LaunchedEffect
        val station = QuebecGasPrices.stationAt(current.stations, latitude, longitude) ?: return@LaunchedEffect
        val price = station.price(priceGrade(grade)) ?: return@LaunchedEffect
        done = true
        onPrice(plainFigure(price))
        val french = Locale.getDefault().language == "fr"
        Toast.makeText(
            context,
            if (french) "Prix affiché chez ${station.title} : ${formatCents(price)}. Vérifiez-le à la pompe."
            else "Posted price at ${station.title}: ${formatCents(price)}. Check it against the pump.",
            Toast.LENGTH_LONG,
        ).show()
    }
}

/** The Settings switch for Quebec gas prices. Draws nothing when the kill switch is off. */
@Composable
internal fun GasPricesSettings() {
    if (!QuebecGasPrices.ENABLED) return
    val context = LocalContext.current
    var on by remember(context) { mutableStateOf(QuebecGasPriceStore.isOn(context)) }
    val set = { value: Boolean ->
        on = value
        QuebecGasPriceStore.setOn(context, value)
    }
    GroupedSection(
        footer = "Quebec only. While the Fuel tab is open, the phone downloads the Régie de l'énergie's public price list " +
            "(at most once an hour) and lists stations near where you last parked. Your location isn't sent: the same file is downloaded by everyone.",
    ) {
        GroupedRow(
            "Gas prices nearby",
            icon = Icons.Rounded.LocalGasStation,
            iconColor = MaterialTheme.apple.green,
            onClick = { set(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = set) },
        )
    }
}
