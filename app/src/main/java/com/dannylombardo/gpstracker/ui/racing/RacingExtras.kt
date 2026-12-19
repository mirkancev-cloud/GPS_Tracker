package com.dannylombardo.gpstracker.ui.racing

import com.dannylombardo.gpstracker.plural
import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.R
import android.app.Application
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarRepository
import com.dannylombardo.gpstracker.racing.BestsBoard
import com.dannylombardo.gpstracker.racing.CustomRun
import com.dannylombardo.gpstracker.racing.CustomRunPrefs
import com.dannylombardo.gpstracker.racing.CustomRuns
import com.dannylombardo.gpstracker.racing.LapRecord
import com.dannylombardo.gpstracker.racing.Metric
import com.dannylombardo.gpstracker.racing.MetricDef
import com.dannylombardo.gpstracker.racing.MetricKind
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RaceRun
import com.dannylombardo.gpstracker.racing.RaceTrack
import com.dannylombardo.gpstracker.racing.RacingCodec
import com.dannylombardo.gpstracker.racing.RacingDatabase
import com.dannylombardo.gpstracker.racing.RacingHaptics
import com.dannylombardo.gpstracker.racing.RacingMode
import com.dannylombardo.gpstracker.racing.RacingState
import com.dannylombardo.gpstracker.racing.RunCompare
import com.dannylombardo.gpstracker.racing.RunExport
import com.dannylombardo.gpstracker.racing.RunPaths
import com.dannylombardo.gpstracker.racing.TracePoint
import com.dannylombardo.gpstracker.tracking.TrackingPrefs
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.garage.InputRow
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/*
 * The Racing tab's extras: your own figures, the per-car bests board, run compare,
 * GPX/CSV export, and the live timer's haptics and new-best banner. Kept in this one
 * file with its own view model, so the existing racing screens only gain a line or two.
 */

/** A saved run with every figure it covers: the ones timed live plus your custom ones, from its trace. */
data class RunFigures(val run: RaceRun, val metrics: List<Metric>) {
    fun metric(id: String) = metrics.firstOrNull { it.id == id }
    val entry get() = BestsBoard.Entry(run.id, run.carId, run.startedAt, metrics)
}

/** A run that just beat earlier times, for the banner on the live timer. */
data class NewBestBanner(val runId: Long, val bests: List<BestsBoard.NewBest>)

class RacingExtrasViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val dao = RacingDatabase.get(application).dao()

    private val _customs = MutableStateFlow(CustomRunPrefs.load(application))
    val customs: StateFlow<List<CustomRun>> = _customs.asStateFlow()

    /** Built-in figures, then yours. */
    val defs: StateFlow<List<MetricDef>> get() = _defs
    private val _defs = MutableStateFlow(Metrics.all + _customs.value.map { it.def })

    private val figuresFlow = combine(dao.observeRuns(), _customs) { runs, customs ->
        runs.map { run ->
            val live = RacingCodec.metrics(run.metrics)
            val extra = if (customs.isEmpty()) emptyList() else CustomRuns.timeFor(run.mode, RacingCodec.trace(run.trace), customs)
            RunFigures(run, live + extra.filter { e -> live.none { it.id == e.id } })
        }
    }.flowOn(Dispatchers.Default)

    val figures: StateFlow<List<RunFigures>> = figuresFlow.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val cars: StateFlow<List<Car>> = CarRepository.get(application).observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The car the bests board shows; null is every car together. */
    private val _boardCar = MutableStateFlow(TrackingPrefs.activeCarId(application))
    val boardCar: StateFlow<Long?> = _boardCar.asStateFlow()

    val board: StateFlow<List<BestsBoard.Best>> = combine(figures, _defs, _boardCar) { figures, defs, car ->
        BestsBoard.board(figures.map { it.entry }, defs, car)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trackBests: StateFlow<List<Pair<RaceTrack, BestsBoard.TrackBest>>> =
        combine(dao.observeLaps(), dao.observeSessions(), dao.observeTracks(), _boardCar) { laps, sessions, tracks, car ->
            val byId = tracks.associateBy { it.id }
            BestsBoard.trackBests(laps, sessions, car).mapNotNull { b -> byId[b.trackId]?.let { it to b } }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _newBest = MutableStateFlow<NewBestBanner?>(null)
    val newBest: StateFlow<NewBestBanner?> = _newBest.asStateFlow()

    init {
        // Watch for a run being saved, and check it against that car's earlier times.
        viewModelScope.launch {
            var newestSeen: Long? = null
            figuresFlow.collect { list ->
                val newest = list.maxByOrNull { it.run.id }
                val seen = newestSeen
                // The first list is what was already saved: nothing new in it.
                if (seen != null && newest != null && newest.run.id > seen) {
                    val bests = BestsBoard.newBests(newest.entry, list.map { it.entry }, _defs.value)
                    if (bests.isNotEmpty()) _newBest.value = NewBestBanner(newest.run.id, bests)
                }
                newestSeen = newest?.run?.id ?: 0
            }
        }
    }

    fun clearNewBest() {
        _newBest.value = null
    }

    fun showCar(carId: Long?) {
        _boardCar.value = carId
    }

    fun addCustom(run: CustomRun): Boolean {
        val updated = CustomRuns.add(_customs.value, run)
        if (updated.size == _customs.value.size) return false
        setCustoms(updated)
        return true
    }

    fun removeCustom(run: CustomRun) = setCustoms(_customs.value.filter { it.id != run.id })

    private fun setCustoms(list: List<CustomRun>) {
        CustomRunPrefs.save(app, list)
        _customs.value = list
        _defs.value = Metrics.all + list.map { it.def }
    }

    suspend fun hasPath(key: String): Boolean = withContext(Dispatchers.IO) { RunPaths.load(app, key).size >= 2 }

    fun exportRunCsv(run: RaceRun, uri: Uri) = write(uri) { RunExport.runCsv(RacingCodec.trace(run.trace)) }

    fun exportRunGpx(run: RaceRun, name: String, uri: Uri) = write(uri) {
        RunExport.gpx(name, listOf(RunExport.Segment(name, run.startedAt, RunPaths.load(app, RunPaths.runKey(run.id)))))
    }

    fun exportSessionCsv(laps: List<LapRecord>, uri: Uri) = write(uri) {
        RunExport.sessionCsv(laps, laps.associate { it.id to RunPaths.load(app, RunPaths.lapKey(it.id)) })
    }

    fun exportSessionGpx(name: String, laps: List<LapRecord>, uri: Uri) = write(uri) {
        RunExport.gpx(
            name,
            laps.map { lap ->
                // A lap's path is timed from its start, which is its finish minus its lap time.
                RunExport.Segment(txt(R.string.race_lap_segment, lap.number), lap.finishedAt - (lap.time * 1000).toLong(), RunPaths.load(app, RunPaths.lapKey(lap.id)))
            },
        )
    }

    private fun write(uri: Uri, text: () -> String) {
        viewModelScope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    val content = text()
                    app.contentResolver.openOutputStream(uri, "wt")?.use { it.write(content.toByteArray(Charsets.UTF_8)) } ?: error(txt(R.string.race_cant_open))
                }
                txt(R.string.race_saved)
            } catch (e: Exception) {
                e.message ?: txt(R.string.race_went_wrong)
            }
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
    }
}

internal fun figureLabel(id: String): String = CustomRuns.def(id)?.label?.let(::raceLabel) ?: id

/**
 * A figure's name as shown: "0-60 mph", "1/4 mile" and "60 ft" keep their numbers, and the
 * unit words are put in the app's language ("mi/h", "mille", "pi" in French). The timing
 * code keeps the English names, which are also what saved runs are matched by.
 */
internal fun raceLabel(english: String): String =
    english.replace("mph", txt(R.string.race_unit_mph)).replace("mile", txt(R.string.race_unit_mile)).replace(" ft", " " + txt(R.string.race_unit_ft))

// ---------- Your own figures (Live section) ----------

/** The builder for custom speed ranges and distances, and the list of the ones you've added. */
internal fun LazyListScope.customRunItems(vm: RacingViewModel) {
    item(key = "custom-runs") {
        val extras: RacingExtrasViewModel = viewModel()
        val customs by extras.customs.collectAsStateWithLifecycle()
        var kind by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
        var from by rememberSaveable { mutableStateOf("") }
        var to by rememberSaveable { mutableStateOf("") }
        var speedUnit by rememberSaveable { mutableStateOf(CustomRun.KMH_UNIT) }
        var distanceUnit by rememberSaveable { mutableStateOf(CustomRun.M_UNIT) }
        var error by remember { mutableStateOf<String?>(null) }
        GroupedSection(
            header = txt(R.string.race_own_figures),
            footer = error ?: txt(R.string.race_own_figures_note),
        ) {
            Column(Modifier.padding(12.dp)) {
                SegmentedControl(options = listOf(txt(R.string.race_speed_range), txt(R.string.app_distance)), selected = kind, onSelect = { kind = it })
            }
            if (kind == 0) {
                InputRow(txt(R.string.race_from), from, { from = it }, "0", unit = CustomRun.unitLabel(speedUnit), number = true)
                RowDivider(16.dp)
                InputRow(txt(R.string.race_to), to, { to = it }, "130", unit = CustomRun.unitLabel(speedUnit), number = true)
            } else {
                InputRow(txt(R.string.app_distance), to, { to = it }, "200", unit = distanceUnit, number = true)
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val units = if (kind == 0) CustomRun.speedUnits else CustomRun.distanceUnits
                val selected = if (kind == 0) speedUnit else distanceUnit
                units.forEach { u ->
                    FilterChip(selected = u == selected, onClick = { if (kind == 0) speedUnit = u else distanceUnit = u }, label = { Text(CustomRun.unitLabel(u)) })
                }
                Spacer(Modifier.weight(1f))
                TintedButton(
                    txt(R.string.race_add),
                    icon = Icons.Rounded.Add,
                    onClick = {
                        val built = if (kind == 0) CustomRuns.speed(from, to, speedUnit) else CustomRuns.distance(to, distanceUnit)
                        error = when (built) {
                            is CustomRuns.Built.Error -> built.message
                            is CustomRuns.Built.Ok -> if (extras.addCustom(built.run)) {
                                from = ""
                                to = ""
                                null
                            } else {
                                txt(R.string.race_already_timed, raceLabel(built.run.label))
                            }
                        }
                    },
                )
            }
            customs.forEach { run ->
                RowDivider(16.dp)
                GroupedRow(
                    raceLabel(run.label),
                    subtitle = when (run.kind) {
                        MetricKind.Speed -> txt(R.string.race_from_stop)
                        MetricKind.Distance -> txt(R.string.race_distance_from_stop)
                        MetricKind.Range -> txt(R.string.race_roll_on)
                        MetricKind.Braking -> txt(R.string.race_braking_to_stop)
                    },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (run.kind == MetricKind.Range) {
                                TintedButton(
                                    txt(R.string.race_time_it),
                                    icon = Icons.Rounded.Bolt,
                                    onClick = {
                                        vm.setRollOn(run.id)
                                        vm.start(RacingMode.RollOn)
                                    },
                                    modifier = Modifier.heightIn(min = 36.dp),
                                )
                            }
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = txt(R.string.race_remove_named, raceLabel(run.label)),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp).clickable { extras.removeCustom(run) }.padding(6.dp),
                            )
                        }
                    },
                )
            }
        }
    }
}

// ---------- Bests board (Data section) ----------

/** Per-car personal bests for every figure and track, each with a consistency score. */
internal fun LazyListScope.bestsBoardItems(vm: RacingViewModel, mph: Boolean) {
    item(key = "bests-title") { SectionTitle(txt(R.string.race_personal_bests)) }
    item(key = "bests-board") {
        val extras: RacingExtrasViewModel = viewModel()
        val cars by extras.cars.collectAsStateWithLifecycle()
        val car by extras.boardCar.collectAsStateWithLifecycle()
        val board by extras.board.collectAsStateWithLifecycle()
        val tracks by extras.trackBests.collectAsStateWithLifecycle()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cars.size > 1) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = car == null, onClick = { extras.showCar(null) }, label = { Text(txt(R.string.race_all_cars)) })
                    cars.forEach { c -> FilterChip(selected = car == c.id, onClick = { extras.showCar(c.id) }, label = { Text(c.name) }) }
                }
            }
            if (board.isEmpty() && tracks.isEmpty()) {
                GlassCard { Text(txt(R.string.race_no_times), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (board.isNotEmpty()) {
                GlassCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    board.forEachIndexed { i, b ->
                        if (i > 0) RowDivider(inset = 16.dp)
                        BestRow(
                            title = raceLabel(b.def.label),
                            subtitle = listOfNotNull(formatDate(b.at), consistencyText(b.consistency)).joinToString(" · "),
                            value = formatRunSeconds(b.metric.seconds),
                            extra = when (b.def.kind) {
                                MetricKind.Distance -> b.metric.speed?.let { "@ " + formatSpeedIn(it, mph) }
                                MetricKind.Braking -> b.metric.meters?.let { String.format(Locale.getDefault(), "%.1f m", it) }
                                else -> null
                            },
                            onClick = { vm.open(RacingPage.Run(b.runId)) },
                        )
                    }
                }
            }
            if (tracks.isNotEmpty()) {
                GlassCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    tracks.forEachIndexed { i, (track, b) ->
                        if (i > 0) RowDivider(inset = 16.dp)
                        BestRow(
                            title = track.name,
                            subtitle = listOfNotNull(plural(R.plurals.race_laps, b.laps), formatDate(b.at), consistencyText(b.consistency)).joinToString(" · "),
                            value = formatLap(b.time),
                            extra = txt(R.string.race_best_lap_lower),
                            onClick = null,
                        )
                    }
                }
            }
            Text(
                txt(R.string.race_consistency_note, BestsBoard.CONSISTENCY_RUNS),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

private fun consistencyText(c: BestsBoard.Consistency?): String? =
    c?.let { txt(R.string.race_consistency, it.score, String.format(Locale.getDefault(), "%.2f", it.spread / 2), it.runs) }

@Composable
private fun BestRow(title: String, subtitle: String, value: String, extra: String?, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.apple.racing)
            if (extra != null) Text(extra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------- A run's page: custom figures, compare, export ----------

internal fun LazyListScope.runExtrasItems(run: RaceRun, title: String, mph: Boolean) {
    item(key = "run-extras") {
        val extras: RacingExtrasViewModel = viewModel()
        val figures by extras.figures.collectAsStateWithLifecycle()
        val customs by extras.customs.collectAsStateWithLifecycle()
        val mine = figures.firstOrNull { it.run.id == run.id }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val custom = customs.mapNotNull { c -> mine?.metric(c.id)?.let { c to it } }
            if (custom.isNotEmpty()) {
                GroupedSection(header = txt(R.string.race_your_figures)) {
                    custom.forEachIndexed { i, (c, m) ->
                        if (i > 0) RowDivider(inset = 16.dp)
                        GroupedRow(
                            raceLabel(c.label),
                            subtitle = when (c.kind) {
                                MetricKind.Distance -> m.speed?.let { txt(R.string.race_trap, formatSpeedIn(it, mph)) }
                                MetricKind.Braking -> m.meters?.let { txt(R.string.race_stopped_in, String.format(Locale.getDefault(), "%.1f", it)) }
                                else -> m.meters?.let { txt(R.string.race_over_cap, String.format(Locale.getDefault(), "%.0f", it)) }
                            },
                            value = formatRunSeconds(m.seconds),
                        )
                    }
                }
            }
            if (mine != null) CompareCard(mine, figures, mph)
            if (mine != null) RunCardButton(mine, extras)
            if (mine != null) RunVideoCard(mine, extras, mph)
            ExportCard(
                footer = txt(R.string.race_export_run_note),
                gpxKey = RunPaths.runKey(run.id),
                baseName = "driven-run-${run.id}",
                onCsv = { extras.exportRunCsv(run, it) },
                onGpx = { extras.exportRunGpx(run, title, it) },
            )
        }
    }
}

internal fun LazyListScope.sessionExportItem(sessionId: Long, trackName: String, laps: List<LapRecord>) {
    if (laps.isEmpty()) return
    item(key = "session-export") {
        val extras: RacingExtrasViewModel = viewModel()
        ExportCard(
            footer = txt(R.string.race_export_session_note),
            gpxKey = RunPaths.lapKey(laps.last().id),
            baseName = "driven-laps-$sessionId",
            onCsv = { extras.exportSessionCsv(laps, it) },
            onGpx = { extras.exportSessionGpx(trackName, laps, it) },
        )
    }
}

/** Save as CSV or GPX through the system file picker. GPX needs a saved path, which older runs don't have. */
@Composable
private fun ExportCard(footer: String, gpxKey: String, baseName: String, onCsv: (Uri) -> Unit, onGpx: (Uri) -> Unit) {
    val extras: RacingExtrasViewModel = viewModel()
    var hasPath by remember(gpxKey) { mutableStateOf(false) }
    LaunchedEffect(gpxKey) { hasPath = extras.hasPath(gpxKey) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let(onCsv) }
    val gpx = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { it?.let(onGpx) }
    GlassCard {
        Text(txt(R.string.race_export), style = MaterialTheme.typography.titleMedium)
        Text(
            footer + if (hasPath) "" else " " + txt(R.string.race_export_no_gpx),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TintedButton("CSV", icon = Icons.Rounded.IosShare, onClick = { csv.launch("$baseName.csv") }, modifier = Modifier.weight(1f))
            TintedButton("GPX", icon = Icons.Rounded.IosShare, enabled = hasPath, onClick = { gpx.launch("$baseName.gpx") }, modifier = Modifier.weight(1f))
        }
    }
}

/** Shares the run as a picture with its time and the conditions it was set in. */
@Composable
private fun RunCardButton(mine: RunFigures, extras: RacingExtrasViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cars by extras.cars.collectAsStateWithLifecycle()
    val accent = MaterialTheme.apple.racing
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val content = com.dannylombardo.gpstracker.racing.RunCardContent.of(
        mine.run,
        mine.metrics,
        cars.firstOrNull { it.id == mine.run.carId }?.name,
        formatDate(mine.run.startedAt),
        gpsGradeLabel(runGrade(SavedRun(mine.run, mine.metrics))),
    ) ?: return
    GlassCard {
        Text(txt(R.string.race_card_title), style = MaterialTheme.typography.titleMedium)
        Text(
            txt(R.string.race_card_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        TintedButton(
            txt(R.string.race_share_card),
            icon = Icons.Rounded.IosShare,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val intent = withContext(Dispatchers.IO) {
                        val bitmap = com.dannylombardo.gpstracker.share.RunCard.render(content, accent.toArgb(), context.getString(com.dannylombardo.gpstracker.R.string.app_name))
                        com.dannylombardo.gpstracker.share.DriveSharing.prepare(context, bitmap, "driven-run-${mine.run.id}.png", title = txt(R.string.race_share_run_card))
                    }
                    context.startActivity(intent)
                }
            },
        )
    }
}

/** Where the run video is: not made, being made (0 to 1), ready to share, or failed. */
private sealed interface RunVideoState {
    data object Idle : RunVideoState

    data class Making(val progress: Float) : RunVideoState

    data class Ready(val file: java.io.File) : RunVideoState

    data object Failed : RunVideoState
}

/**
 * Makes a short vertical video of the run (gauge, timer, result, the car's name) on the
 * phone, with progress and a way to stop. Nothing is shared until "Share video" is tapped.
 */
@Composable
private fun RunVideoCard(mine: RunFigures, extras: RacingExtrasViewModel, mph: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cars by extras.cars.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val trace = remember(mine.run.id) { RacingCodec.trace(mine.run.trace) }
    val plan = remember(mine.run.id, mine.metrics, mph) {
        val metric = com.dannylombardo.gpstracker.racing.RunCardContent.headline(mine.run, mine.metrics)
        val def = metric?.let { CustomRuns.def(it.id) }
        if (metric == null || def == null) null else com.dannylombardo.gpstracker.racing.RunVideo.plan(trace, def, metric, mph)
    } ?: return
    var state by remember(mine.run.id) { mutableStateOf<RunVideoState>(RunVideoState.Idle) }
    var job by remember(mine.run.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val look = com.dannylombardo.gpstracker.share.RunVideoLook(
        background = MaterialTheme.colorScheme.background.toArgb(),
        text = MaterialTheme.colorScheme.onBackground.toArgb(),
        muted = MaterialTheme.colorScheme.onSurfaceVariant.toArgb(),
        accent = MaterialTheme.apple.racing.toArgb(),
    )
    GlassCard {
        Text(txt(R.string.race_video_title), style = MaterialTheme.typography.titleMedium)
        Text(
            txt(R.string.race_video_body, String.format(Locale.getDefault(), "%.0f", plan.durationSeconds)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        when (val now = state) {
            is RunVideoState.Making -> {
                androidx.compose.material3.LinearProgressIndicator(progress = { now.progress }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Text(
                    txt(R.string.race_video_making, (now.progress * 100).toInt()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                TintedButton(txt(R.string.app_cancel), modifier = Modifier.fillMaxWidth(), onClick = { job?.cancel() })
            }
            is RunVideoState.Ready -> TintedButton(
                txt(R.string.race_video_share),
                icon = Icons.Rounded.IosShare,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    // Sharing a picture empties the same folder, so the video may be gone by now.
                    if (now.file.exists()) {
                        context.startActivity(com.dannylombardo.gpstracker.share.RunVideoEncoder.shareIntent(context, now.file, txt(R.string.race_video_share)))
                    } else {
                        state = RunVideoState.Idle
                    }
                },
            )
            else -> {
                if (now is RunVideoState.Failed) {
                    Text(txt(R.string.race_video_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(10.dp))
                }
                TintedButton(
                    txt(R.string.race_video_make),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val words = com.dannylombardo.gpstracker.share.RunVideoWords(
                            appName = context.getString(com.dannylombardo.gpstracker.R.string.app_name),
                            car = cars.firstOrNull { it.id == mine.run.carId }?.name?.takeIf { it.isNotBlank() },
                            figure = raceLabel(plan.def.label),
                            unit = speedUnit(plan.mph),
                            footer = txt(R.string.race_video_footer),
                            locale = Locale.getDefault(),
                        )
                        state = RunVideoState.Making(0f)
                        job = scope.launch {
                            val folder = com.dannylombardo.gpstracker.share.RunVideoEncoder.folder(context)
                            val file = java.io.File(folder, "driven-run-${mine.run.id}.mp4")
                            try {
                                withContext(Dispatchers.Default) {
                                    // Only the latest video is kept.
                                    folder.listFiles { f -> f.name.endsWith(".mp4") }?.forEach { it.delete() }
                                    var shown = -1
                                    com.dannylombardo.gpstracker.share.RunVideoEncoder.encode(file, plan, trace, look, words) { p ->
                                        // A whole percent at a time is plenty for the bar.
                                        val percent = (p * 100).toInt()
                                        if (percent != shown) {
                                            shown = percent
                                            state = RunVideoState.Making(p)
                                        }
                                    }
                                }
                                state = RunVideoState.Ready(file)
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                state = RunVideoState.Idle
                                throw e
                            } catch (e: Exception) {
                                android.util.Log.w("RunVideo", "Could not make the run video", e)
                                state = RunVideoState.Failed
                            }
                        }
                    },
                )
            }
        }
    }
}

/** Pick a figure and one or two other runs, and see them on one chart with the gap at the finish. */
@Composable
private fun CompareCard(mine: RunFigures, all: List<RunFigures>, mph: Boolean) {
    var figureId by rememberSaveable(mine.run.id) { mutableStateOf(mine.metrics.firstOrNull()?.id) }
    var picked by rememberSaveable(mine.run.id) { mutableStateOf(listOf<Long>()) }
    val id = figureId ?: return
    val def = CustomRuns.def(id) ?: return
    val others = all.filter { it.run.id != mine.run.id && it.metric(id) != null }.take(12)
    if (all.none { it.run.id != mine.run.id }) return
    val chosen = picked.filter { p -> others.any { it.run.id == p } }
    val result = remember(mine.run.id, id, chosen) {
        val inputs = listOf(mine) + chosen.mapNotNull { p -> others.firstOrNull { it.run.id == p } }
        RunCompare.compare(inputs.map { RunCompare.Input(it.run.id, if (it.run.id == mine.run.id) txt(R.string.race_this_run) else formatDate(it.run.startedAt), RacingCodec.trace(it.run.trace)) }, def)
    }
    val colors = listOf(MaterialTheme.apple.racing, MaterialTheme.apple.blue, MaterialTheme.apple.green)
    GlassCard {
        Text(txt(R.string.race_compare), style = MaterialTheme.typography.titleMedium)
        Text(txt(R.string.race_compare_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            mine.metrics.forEach { m ->
                FilterChip(selected = m.id == id, onClick = { figureId = m.id }, label = { Text(figureLabel(m.id)) })
            }
        }
        if (others.isEmpty()) {
            Text(txt(R.string.race_no_other_run, raceLabel(def.label)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            return@GlassCard
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            others.forEach { o ->
                val on = o.run.id in chosen
                FilterChip(
                    selected = on,
                    onClick = { picked = if (on) chosen - o.run.id else (chosen + o.run.id).takeLast(RunCompare.MAX_RUNS - 1) },
                    label = { Text("${formatDate(o.run.startedAt)} ${formatTime(o.run.startedAt)} · ${formatRunSeconds(o.metric(id)!!.seconds)}") },
                )
            }
        }
        val r = result ?: return@GlassCard
        // Each run keeps its colour whichever chart or row it's in: this run is always the first colour.
        val order = listOf(mine.run.id) + chosen
        fun colorOf(runId: Long) = colors[order.indexOf(runId).coerceIn(0, colors.size - 1)]
        Spacer(Modifier.height(12.dp))
        r.series.forEach { s ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(colorOf(s.runId), CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(s.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (s.gapSeconds <= 0.0) txt(R.string.race_quickest) else txt(R.string.race_gap_back, String.format(Locale.getDefault(), "%.2f", s.gapSeconds), String.format(Locale.getDefault(), "%.1f", s.gapMeters)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(10.dp))
                Text(formatRunSeconds(s.seconds), style = MaterialTheme.typography.titleSmall.tabular())
            }
        }
        val lines = r.series.map { colorOf(it.runId) to it.points }
        val grid = MaterialTheme.colorScheme.outlineVariant
        Spacer(Modifier.height(10.dp))
        ChartCaption(txt(R.string.race_against_time, speedUnit(mph)), String.format(Locale.getDefault(), "%.1f s", r.maxSeconds))
        OverlayChart(lines, r.maxSeconds, r.maxSpeed, grid, Modifier.fillMaxWidth().height(150.dp)) { it.t }
        Spacer(Modifier.height(12.dp))
        ChartCaption(txt(R.string.race_against_distance, speedUnit(mph)), String.format(Locale.getDefault(), "%.0f m", r.maxMeters))
        OverlayChart(lines, r.maxMeters, r.maxSpeed, grid, Modifier.fillMaxWidth().height(150.dp)) { it.distance }
    }
}

@Composable
private fun ChartCaption(left: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(left, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(right, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Several speed lines on one set of axes; [x] picks time or distance. */
@Composable
private fun OverlayChart(lines: List<Pair<Color, List<TracePoint>>>, maxX: Double, maxSpeed: Double, grid: Color, modifier: Modifier, x: (TracePoint) -> Double) {
    Canvas(modifier.background(MaterialTheme.apple.fill.copy(alpha = 0.35f), RoundedCornerShape(10.dp))) {
        val spanX = maxX.coerceAtLeast(1e-6)
        val spanY = (maxSpeed * 1.05).coerceAtLeast(1e-6)
        for (i in 1..3) {
            val gy = size.height * i / 4
            drawLine(grid, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
        }
        // Slowest first, so the quickest line is drawn on top.
        lines.reversed().forEach { (color, points) ->
            val path = Path()
            points.forEachIndexed { i, p ->
                val px = (x(p) / spanX * size.width).toFloat()
                val py = (size.height - p.speed / spanY * size.height).toFloat()
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            points.lastOrNull()?.let { p ->
                drawCircle(color, 4.dp.toPx(), Offset((x(p) / spanX * size.width).toFloat(), (size.height - p.speed / spanY * size.height).toFloat()))
            }
        }
    }
}

// ---------- Live timer: haptics and the new-best banner ----------

/**
 * Taps for the live timer and the banner for a new personal best. The taps go through
 * the view's own haptic feedback, so they follow the phone's touch-feedback setting and
 * need no vibrate permission.
 */
@Composable
internal fun RacingLiveFeedback(state: RacingState?) {
    val extras: RacingExtrasViewModel = viewModel()
    val view = LocalView.current
    val previous = remember { arrayOfNulls<RacingState>(1) }
    LaunchedEffect(state) {
        RacingHaptics.cue(previous[0], state)?.let { view.buzz(it) }
        previous[0] = state
    }
    val banner by extras.newBest.collectAsStateWithLifecycle()
    val b = banner ?: return
    LaunchedEffect(b.runId) {
        view.buzz(RacingHaptics.Cue.Firm)
        delay(15_000)
        extras.clearNewBest()
    }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).background(Color(0xFFF7B733), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color.Black, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(txt(R.string.race_new_pb), style = MaterialTheme.typography.labelLarge, color = Color.Black)
            Text(
                b.bests.take(3).joinToString("  ·  ") { "${raceLabel(it.def.label)} ${formatRunSeconds(it.seconds)} (−${String.format(Locale.getDefault(), "%.2f", it.improvedBy)})" },
                style = MaterialTheme.typography.bodySmall,
                color = Color.Black.copy(alpha = 0.8f),
            )
        }
    }
}

private fun View.buzz(cue: RacingHaptics.Cue) {
    performHapticFeedback(
        when (cue) {
            RacingHaptics.Cue.Tick -> HapticFeedbackConstants.CLOCK_TICK
            RacingHaptics.Cue.Firm -> HapticFeedbackConstants.LONG_PRESS
        },
    )
}
