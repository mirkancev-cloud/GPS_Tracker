package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.UnitPrefs
import com.dannylombardo.gpstracker.data.UnitSystem
import com.dannylombardo.gpstracker.data.Units
import com.dannylombardo.gpstracker.ui.theme.apple

/** Currency signs offered as chips; anything else can be typed. */
private val commonSymbols = listOf("$", "€", "£", "₺", "CHF")

/**
 * Settings for units (kilometres, or miles with US or UK gallons) and the currency sign.
 * Only how numbers are shown changes: everything stays stored in metric, and amounts of
 * money are never converted.
 */
@Composable
internal fun UnitsSettings() {
    val context = LocalContext.current
    var system by remember { mutableStateOf(Units.system) }
    var symbol by remember { mutableStateOf(Units.currencySymbol) }
    var typing by remember { mutableStateOf(symbol != null && symbol !in commonSymbols) }
    GroupedSection(
        header = stringResource(R.string.fuel_units_title),
        footer = stringResource(R.string.fuel_units_footer, formatKm(100_000.0), formatConsumption(8.0), formatMoney(45.5)),
    ) {
        UnitSystem.entries.forEachIndexed { index, option ->
            if (index > 0) RowDivider()
            GroupedRow(
                option.label,
                icon = Icons.Rounded.Straighten,
                iconColor = MaterialTheme.apple.blue,
                subtitle = option.detail,
                onClick = {
                    UnitPrefs.setSystem(context, option)
                    system = option
                },
                trailing = { if (system == option) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) },
            )
        }
        RowDivider()
        GroupedRow(
            stringResource(R.string.fuel_units_currency),
            icon = Icons.Rounded.Payments,
            iconColor = MaterialTheme.apple.green,
            subtitle = if (symbol == null) stringResource(R.string.fuel_units_phone_own) else symbol,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val pick = { value: String? ->
                UnitPrefs.setCurrencySymbol(context, value)
                symbol = Units.currencySymbol
                typing = false
            }
            Capsule(stringResource(R.string.fuel_units_phone_own_chip), selected = symbol == null && !typing, onClick = { pick(null) })
            commonSymbols.forEach { s -> Capsule(s, selected = symbol == s && !typing, onClick = { pick(s) }) }
            Capsule(stringResource(R.string.fuel_units_other), selected = typing, onClick = { typing = true })
        }
        if (typing) {
            OutlinedTextField(
                value = symbol.orEmpty(),
                onValueChange = {
                    UnitPrefs.setCurrencySymbol(context, it)
                    symbol = Units.currencySymbol
                },
                label = { Text(stringResource(R.string.fuel_units_sign_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}
