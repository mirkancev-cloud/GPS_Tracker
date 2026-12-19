package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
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
            title = { Text(stringResource(R.string.fuel_shared_terms_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SharedPrices.terms(french).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    SharedPriceStore.acceptTerms(context)
                    agreed = true
                }) { Text(stringResource(R.string.fuel_shared_agree)) }
            },
            dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.fuel_cancel)) } },
        )
        return
    }
    // Starts from the Régie's price, so a small correction is a couple of taps.
    var text by remember { mutableStateOf(String.format(Locale.US, "%.1f", item.price * 100)) }
    var sending by remember { mutableStateOf(false) }
    val price = SharedPrices.parseCents(text)
    val problem = price?.let { SharedPrices.problem(grade, it, item.price) }
    val gradeName = grade.label
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(stringResource(R.string.fuel_shared_report_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${item.station.title} · $gradeName" + (item.station.address?.let { "\n$it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(6) },
                    label = { Text(stringResource(R.string.fuel_shared_price_label)) },
                    suffix = { Text("¢") },
                    singleLine = true,
                    isError = price == null || problem != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                val note = when {
                    price == null -> stringResource(R.string.fuel_shared_type_price)
                    problem == SharedPrices.Problem.FAR_FROM_POSTED ->
                        stringResource(R.string.fuel_shared_far)
                    problem != null -> stringResource(R.string.fuel_shared_implausible)
                    else -> stringResource(R.string.fuel_shared_what)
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
                            SharedPriceStore.Sent.OK -> context.getString(R.string.fuel_shared_sent)
                            SharedPriceStore.Sent.TOO_SOON -> context.getString(R.string.fuel_shared_too_soon)
                            SharedPriceStore.Sent.REFUSED -> context.getString(R.string.fuel_shared_refused)
                            SharedPriceStore.Sent.FAILED -> context.getString(R.string.fuel_shared_failed)
                        }
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        onDone()
                    }
                },
            ) { Text(stringResource(R.string.fuel_shared_share)) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text(stringResource(R.string.fuel_cancel)) } },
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
        footer = stringResource(R.string.fuel_shared_setting_footer),
    ) {
        GroupedRow(
            stringResource(R.string.fuel_shared_setting),
            icon = Icons.Rounded.Groups,
            iconColor = MaterialTheme.apple.teal,
            onClick = { set(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = set) },
        )
    }
}
