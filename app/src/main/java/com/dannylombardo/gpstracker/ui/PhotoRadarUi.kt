package com.dannylombardo.gpstracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.PhotoRadar
import com.dannylombardo.gpstracker.data.PhotoRadarStore
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * The photo radar sites a drive went past, for its map. Empty unless the feature is on.
 * Opening a drive's page is one of the two moments the list may be refreshed (weekly).
 */
@Composable
internal fun rememberRadarSites(route: List<LatLon>?): List<PhotoRadar.Site> {
    val context = LocalContext.current
    if (!PhotoRadarStore.isOn(context)) return emptyList()
    LaunchedEffect(Unit) { PhotoRadarStore.refreshIfDue(context) }
    val sites by PhotoRadarStore.sites.collectAsStateWithLifecycle()
    return remember(sites, route) {
        if (route.isNullOrEmpty()) emptyList() else PhotoRadar.onRoute(sites.orEmpty(), route.map { it.latitude to it.longitude })
    }
}

/** Under a drive's map: which photo radar sites it passed, and where the list comes from. */
@Composable
internal fun RadarSitesNote(sites: List<PhotoRadar.Site>, modifier: Modifier = Modifier) {
    if (sites.isEmpty()) return
    val french = Locale.getDefault().language == "fr"
    val names = sites.take(3).joinToString("; ") { site -> listOfNotNull(if (french) site.kind.labelFr else site.kind.label, site.description).joinToString(": ") }
    Text(
        (if (french) "Sur ce trajet (points violets) : " else "On this route (violet dots): ") + names +
            (if (sites.size > 3) (if (french) " et ${sites.size - 3} de plus" else " and ${sites.size - 3} more") else "") + ". " + PhotoRadar.attribution(french),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Settings: the photo radar switch and, under it, the heads-up while driving. Both off by default. */
@Composable
internal fun PhotoRadarSettings() {
    if (!PhotoRadar.ENABLED) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember(context) { mutableStateOf(PhotoRadarStore.isOn(context)) }
    var alerts by remember(context) { mutableStateOf(PhotoRadarStore.alertsOn(context)) }
    val setOn = { value: Boolean ->
        on = value
        PhotoRadarStore.setOn(context, value)
        // Turning it on is the other moment the list is fetched.
        if (value) scope.launch { PhotoRadarStore.refreshIfDue(context) }
        Unit
    }
    val setAlerts = { value: Boolean ->
        alerts = value
        PhotoRadarStore.setAlertsOn(context, value)
    }
    GroupedSection(
        footer = "Quebec only. Marks the fixed photo radar and red-light camera sites a drive passed on its map, from the public list " +
            "on Données Québec, which the phone downloads itself about once a week. The heads-up is a notification when a recorded " +
            "drive comes within about 600 m of one. Mobile radar isn't on the list, so never count on silence. " + PhotoRadar.attribution(french = false),
    ) {
        GroupedRow(
            "Photo radar sites",
            icon = Icons.Rounded.Speed,
            iconColor = MaterialTheme.apple.indigo,
            onClick = { setOn(!on) },
            trailing = { AppSwitch(checked = on, onCheckedChange = setOn) },
        )
        if (on) {
            RowDivider()
            GroupedRow(
                "Heads-up while driving",
                icon = Icons.Rounded.NotificationsActive,
                iconColor = MaterialTheme.apple.orange,
                onClick = { setAlerts(!alerts) },
                trailing = { AppSwitch(checked = alerts, onCheckedChange = setAlerts) },
            )
        }
    }
}
