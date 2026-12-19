package com.dannylombardo.gpstracker.ui.garage

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.AppDatabase
import com.dannylombardo.gpstracker.garage.Heatmap
import com.dannylombardo.gpstracker.share.DriveSharing
import com.dannylombardo.gpstracker.share.HeatmapCard
import com.dannylombardo.gpstracker.ui.ColoredStretch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.LatLon
import com.dannylombardo.gpstracker.ui.MAP_ATTRIBUTION
import com.dannylombardo.gpstracker.ui.RouteMap
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.theme.LocalDarkTheme
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/*
 * The personal driving heatmap: a card on the Garage tab that opens a map of every road
 * you've driven, hotter where you drive more. Built on the phone from your recorded
 * routes. The only thing that can leave the phone is the picture, and only via Share.
 */

/** Heat colours, coolest first: once, a few times, often, all the time. */
private val HeatColors = listOf(Color(0xFF4F8DF7), Color(0xFFF7C948), Color(0xFFF58B1F), Color(0xFFE5251B))

class HeatmapViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val cache = HashMap<Heatmap.Period, Heatmap.Result>()

    private val _result = MutableStateFlow<Heatmap.Result?>(null)

    /** The heatmap for the period last asked for; null while it's being worked out. */
    val result: StateFlow<Heatmap.Result?> = _result.asStateFlow()

    fun load(period: Heatmap.Period) {
        cache[period]?.let {
            _result.value = it
            return
        }
        _result.value = null
        viewModelScope.launch {
            val built = withContext(Dispatchers.IO) {
                val dao = AppDatabase.get(app).tripDao()
                val since = period.since(System.currentTimeMillis())
                // Your own recorded drives: hand-typed trips have no GPS route to draw.
                val trips = dao.observeFinishedTrips().first().filter { it.countsAsMine && !it.isManual && (since == null || it.startTime >= since) }
                var grid: Heatmap.Grid? = null
                // One drive at a time, keeping only its grid cells, so years of routes never sit in memory at once.
                val routes = trips.mapNotNull { trip ->
                    val points = dao.routePoints(trip.id).filter { (it.accuracyMeters ?: 0f) <= 40f }.map { Heatmap.Point(it.latitude, it.longitude) }
                    if (points.size < 2) return@mapNotNull null
                    val g = grid ?: Heatmap.Grid(points.first().lat).also { grid = it }
                    Heatmap.cells(points, g)
                }
                Heatmap.build(routes, grid ?: Heatmap.Grid(45.0))
            }
            cache[period] = built
            _result.value = built
        }
    }
}

internal fun LazyListScope.heatmapItem() {
    item(key = "heatmap") {
        var open by rememberSaveable { mutableStateOf(false) }
        GlassCard(onClick = { open = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.Map, MaterialTheme.apple.red)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(gs(R.string.gar_where_youve_driven), style = MaterialTheme.typography.titleMedium)
                    Text(
                        gs(R.string.gar_a_heatmap_of_your_own_roads_made),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (open) HeatmapDialog(onClose = { open = false })
    }
}

@Composable
private fun HeatmapDialog(onClose: () -> Unit) {
    val vm: HeatmapViewModel = viewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val result by vm.result.collectAsStateWithLifecycle()
    var periodIndex by rememberSaveable { mutableIntStateOf(Heatmap.Period.YEAR.ordinal) }
    val period = Heatmap.Period.entries[periodIndex]
    LaunchedEffect(period) { vm.load(period) }
    val r = result
    // Turned into map lines only when the heatmap itself changes, not on every redraw.
    val stretches = remember(r) {
        r?.lines?.map { line -> ColoredStretch(HeatColors[line.level.coerceIn(0, HeatColors.size - 1)], line.points.map { LatLon(it.lat, it.lon) }) }.orEmpty()
    }
    val corners = remember(r) { if (r == null || r.isEmpty) emptyList() else listOf(LatLon(r.south, r.west), LatLon(r.north, r.east)) }
    val summary = when {
        r == null -> gs(R.string.gar_drawing_your_roads)
        r.isEmpty -> gs(R.string.gar_no_recorded_drives_in_this_time)
        else -> String.format(Locale.getDefault(), gs(R.string.gar_drives_km_of_road_busiest_stretch_times), r.drives, r.roadKm, r.busiest)
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(gs(R.string.gar_where_youve_driven), style = MaterialTheme.typography.titleLarge)
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = gs(R.string.gar_close)) }
            }
            SegmentedControl(options = Heatmap.Period.entries.map { it.label }, selected = periodIndex, onSelect = { periodIndex = it })
            Box(
                Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.apple.fill)
                    .semantics { contentDescription = gs(R.string.gar_map_of_the_roads_youve_driven, summary) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    r == null -> CircularProgressIndicator()
                    r.isEmpty -> Text(gs(R.string.gar_nothing_to_draw_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> RouteMap(
                        points = corners,
                        routeColor = HeatColors.first(),
                        dark = LocalDarkTheme.current,
                        modifier = Modifier.fillMaxSize(),
                        stretches = stretches,
                        outline = false,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(gs(R.string.gar_once), "2+", "5+", "15+").forEachIndexed { i, label ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(HeatColors[i], CircleShape))
                        Spacer(Modifier.width(4.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(gs(R.string.gar_drives), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TintedButton(
                gs(R.string.gar_share_as_a_picture),
                icon = Icons.Rounded.IosShare,
                enabled = r != null && !r.isEmpty,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val ready = r ?: return@TintedButton
                    scope.launch {
                        val intent = withContext(Dispatchers.IO) {
                            val bitmap = HeatmapCard.render(
                                ready,
                                HeatColors.map { it.toArgb() },
                                context.getString(R.string.app_name),
                                gs(R.string.gar_my_roads, period.label.lowercase()),
                                String.format(Locale.getDefault(), gs(R.string.gar_km_of_road_driven), ready.roadKm),
                            )
                            DriveSharing.prepare(context, bitmap, "driven-heatmap.png", title = gs(R.string.gar_share_heatmap)).also { bitmap.recycle() }
                        }
                        context.startActivity(intent)
                    }
                },
            )
            Text(
                gs(R.string.gar_made_on_this_phone_from_your_recorded) +
                    gs(R.string.gar_but_the_busiest_spots_are_usually_home, MAP_ATTRIBUTION),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
