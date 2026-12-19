package com.dannylombardo.gpstracker.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.FuelGrade
import com.dannylombardo.gpstracker.data.QuebecGasPriceStore
import com.dannylombardo.gpstracker.data.QuebecGasPrices
import com.dannylombardo.gpstracker.data.SharedPriceStore
import com.dannylombardo.gpstracker.data.SharedPrices
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * "Report this price" for one station: the short terms the first time, then the price as
 * read off the pump or the sign, checked on the phone before anything is sent.
 */
@Composable
internal fun ReportPriceDialog(item: QuebecGasPrices.Nearby, grade: FuelGrade, french: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var agreed by remember { mutableStateOf(SharedPriceStore.termsAccepted(context)) }
    if (!agreed) {
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text(if (french) "Avant de signaler un prix" else "Before you report a price") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SharedPrices.terms(french).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SharedPriceStore.acceptTerms(context)
                    agreed = true
                }) { Text(if (french) "J'accepte" else "I agree") }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(if (french) "Annuler" else "Cancel") } },
        )
        return
    }
    // Starts from the Régie's price, so a small correction is a couple of taps.
    var text by remember { mutableStateOf(String.format(Locale.US, "%.1f", item.price * 100)) }
    var sending by remember { mutableStateOf(false) }
    val price = SharedPrices.parseCents(text)
    val problem = price?.let { SharedPrices.problem(grade, it, item.price) }
    val gradeName = if (french) when (grade) {
        FuelGrade.PREMIUM -> "Super"
        FuelGrade.DIESEL -> "Diesel"
        else -> "Ordinaire"
    } else grade.label
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (french) "Signaler ce prix" else "Report this price") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${item.station.title} · $gradeName" + (item.station.address?.let { "\n$it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(6) },
                    label = { Text(if (french) "Prix à la pompe, en cents le litre" else "Price at the pump, cents per litre") },
                    suffix = { Text("¢") },
                    singleLine = true,
                    isError = price == null || problem != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                val note = when {
                    price == null -> if (french) "Entrez un prix comme 157.9." else "Type a price like 157.9."
                    problem == SharedPrices.Problem.FAR_FROM_POSTED ->
                        if (french) "C'est très loin du prix de la Régie pour cette station. Vérifiez le chiffre." else "That's a long way from the Régie's price for this station. Check the number."
                    problem != null -> if (french) "Ce prix n'est pas plausible." else "That price isn't plausible."
                    else -> if (french) "Seuls la station, le carburant, le prix et l'heure sont partagés." else "Only the station, the grade, the price and the time are shared."
                }
                Text(note, style = MaterialTheme.typography.bodySmall, color = if (price == null || problem != null) MaterialTheme.apple.red else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !sending && price != null && problem == null,
                onClick = {
                    sending = true
                    scope.launch {
                        val sent = SharedPriceStore.report(context, SharedPrices.stationId(item.station), grade, price ?: return@launch)
                        val message = when (sent) {
                            SharedPriceStore.Sent.OK -> if (french) "Merci, prix partagé." else "Thanks, price shared."
                            SharedPriceStore.Sent.TOO_SOON -> if (french) "Un signalement à la fois : réessayez dans deux minutes." else "One report at a time: try again in two minutes."
                            SharedPriceStore.Sent.REFUSED -> if (french) "Le serveur a refusé ce signalement." else "The server didn't accept that report."
                            SharedPriceStore.Sent.FAILED -> if (french) "Envoi impossible. Vérifiez la connexion." else "Couldn't send it. Check your connection."
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        onDone()
                    }
                },
            ) { Text(if (french) "Partager" else "Share") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(if (french) "Annuler" else "Cancel") } },
    )
}

/**
 * The Settings switch for shared prices. Drawn only in a build that has the project's
 * config and while the Régie prices themselves are on: reports only ever show beside those.
 */
@Composable
internal fun SharedPricesSettings() {
    val context = LocalContext.current
    if (!SharedPriceStore.isConfigured(context) || !QuebecGasPriceStore.isActive(context)) return
    var on by remember(context) { mutableStateOf(SharedPriceStore.isOn(context)) }
    val set = { value: Boolean ->
        on = value
        SharedPriceStore.setOn(context, value)
    }
    GroupedSection(
        footer = "Quebec only, off unless you turn it on. Shows prices other drivers reported beside the Régie's, marked as a driver's report " +
            "with its age, and lets you report one by tapping a station. A report is the station, the fuel grade, the price and the time, " +
            "nothing about you, and it's deleted after 7 days. Reports are kept in Google's Firestore database in Montréal; " +
            "no account or sign-in is used.",
    ) {
        GroupedRow(
            "Prices shared by drivers",
            icon = Icons.Rounded.Groups,
            iconColor = MaterialTheme.apple.teal,
            onClick = { set(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = set) },
        )
    }
}
