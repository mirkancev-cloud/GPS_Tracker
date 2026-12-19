package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.data.HouseholdDriver
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.launch

/**
 * On a "Someone else" drive: who, by name. Pick one of the household's drivers or add a
 * new one; their kilometres then show under Garage > Drivers. Leaving it unpicked keeps
 * the drive as plain "Someone else".
 */
@Composable
internal fun NamedDriverCard(trip: Trip) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).wave4Dao() }
    val scope = rememberCoroutineScope()
    val drivers by remember { dao.observeDrivers() }.collectAsState(initial = emptyList())
    var newName by remember(trip.id) { mutableStateOf("") }
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.fuel_who_drove), style = MaterialTheme.typography.titleMedium)
            if (drivers.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    drivers.forEach { d ->
                        val on = d.id == trip.driverId
                        Text(
                            d.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.apple.fill)
                                .clickable { scope.launch { dao.setTripDriver(trip.id, if (on) null else d.id) } }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(30) },
                    label = { Text(stringResource(R.string.fuel_add_driver)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TintedButton(
                    stringResource(R.string.fuel_add),
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val name = newName.trim()
                        newName = ""
                        scope.launch { dao.setTripDriver(trip.id, dao.addDriver(HouseholdDriver(name = name))) }
                    },
                )
            }
        }
    }
}
