package com.dannylombardo.gpstracker.ui.racing

import com.dannylombardo.gpstracker.plural
import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.racing.Metrics
import com.dannylombardo.gpstracker.racing.RacingMode
import com.dannylombardo.gpstracker.racing.RacingState
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.HeroCard
import com.dannylombardo.gpstracker.ui.LargeTitle
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatDate
import com.dannylombardo.gpstracker.ui.formatTime
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular

/** The Racing tab: Live (start timing), Data (every run and your bests) and Track (lap timing). */
@Composable
fun RacingScreen(vm: RacingViewModel, listState: LazyListState, padding: PaddingValues) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val live by vm.live.collectAsStateWithLifecycle()
    val runs by vm.runs.collectAsStateWithLifecycle()
    val bests by vm.bests.collectAsStateWithLifecycle()
    val tracks by vm.trackSummaries.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val rollout by vm.rollout.collectAsStateWithLifecycle()
    val mph by vm.mph.collectAsStateWithLifecycle()
    val rollOn by vm.rollOn.collectAsStateWithLifecycle()
    val sounds by vm.sounds.collectAsStateWithLifecycle()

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
        item { LargeTitle(txt(R.string.race_title), subtitle = txt(R.string.race_subtitle)) }
        live?.let { state ->
            item(key = "session") { SessionBanner(state, mph, onOpen = { vm.open(RacingPage.Live) }) }
        }
        item(key = "sections") {
            SegmentedControl(
                options = listOf(txt(R.string.race_tab_live), txt(R.string.race_tab_data), txt(R.string.race_tab_track)),
                selected = section,
                onSelect = { section = it },
                icons = listOf(Icons.Rounded.Speed, Icons.Rounded.Timer, Icons.Rounded.SportsScore),
            )
        }
        when (section) {
            0 -> liveSection(vm, rollout, mph, rollOn, sounds, active = live != null)
            1 -> dataSection(vm, runs, bests, mph)
            else -> trackSection(vm, tracks, sessions, active = live?.mode == RacingMode.Laps)
        }
    }
}

@Composable
private fun SessionBanner(state: RacingState, mph: Boolean, onOpen: () -> Unit) {
    val red = MaterialTheme.apple.racing
    GlassCard(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(red, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (state.mode) {
                        RacingMode.Drag -> txt(R.string.race_on_drag)
                        RacingMode.RollOn -> txt(R.string.race_on_roll)
                        RacingMode.Laps -> txt(R.string.race_on_laps)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    listOfNotNull(state.speed?.let { formatSpeedIn(it, mph) }, txt(R.string.race_gps_grade, gpsGradeLabel(state.gps.grade))).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = txt(R.string.race_open_live))
        }
    }
}

private fun LazyListScope.liveSection(
    vm: RacingViewModel,
    rollout: Boolean,
    mph: Boolean,
    rollOn: String,
    sounds: Boolean,
    active: Boolean,
) {
    item(key = "hero") {
        val red = MaterialTheme.apple.racing
        HeroCard(listOf(red, red.copy(red = 0.55f, green = 0f, blue = 0f)), watermark = Icons.Rounded.Speed) {
            Text(txt(R.string.race_meter), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(
                txt(R.string.race_meter_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            PrimaryButton(
                if (active) txt(R.string.race_open_live) else txt(R.string.race_start_stop),
                onClick = { if (active) vm.open(RacingPage.Live) else vm.start(RacingMode.Drag) },
                icon = Icons.Rounded.PlayArrow,
                container = Color.White,
                content = red,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    item(key = "rollon") {
        GlassCard {
            Text(txt(R.string.race_roll_on), style = MaterialTheme.typography.titleMedium)
            Text(
                txt(R.string.race_roll_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metrics.rollOn.forEach { def ->
                    FilterChip(selected = def.id == rollOn, onClick = { vm.setRollOn(def.id) }, label = { Text(raceLabel(def.label)) })
                }
            }
            Spacer(Modifier.height(8.dp))
            TintedButton(txt(R.string.race_start_roll), onClick = { vm.start(RacingMode.RollOn) }, icon = Icons.Rounded.Bolt, modifier = Modifier.fillMaxWidth())
        }
    }
    customRunItems(vm)
    item(key = "options") {
        GroupedSection(header = txt(R.string.race_options), footer = txt(R.string.race_options_note)) {
            GroupedRow(txt(R.string.race_rollout), icon = Icons.Rounded.Straighten, subtitle = txt(R.string.race_rollout_sub), trailing = { AppSwitch(rollout, vm::setRollout) })
            RowDivider()
            GroupedRow(txt(R.string.race_show_mph), icon = Icons.Rounded.Speed, trailing = { AppSwitch(mph, vm::setMph) })
            RowDivider()
            GroupedRow(txt(R.string.race_beeps), icon = Icons.Rounded.MusicNote, subtitle = txt(R.string.race_beeps_sub), trailing = { AppSwitch(sounds, vm::setSounds) })
        }
    }
    item(key = "how") {
        GroupedSection(header = txt(R.string.race_accurate)) {
            GroupedRow(
                txt(R.string.race_acc1),
                icon = Icons.Rounded.SatelliteAlt,
                subtitle = txt(R.string.race_acc1_sub),
            )
            RowDivider()
            GroupedRow(
                txt(R.string.race_acc2),
                icon = Icons.Rounded.Bolt,
                subtitle = txt(R.string.race_acc2_sub),
            )
            RowDivider()
            GroupedRow(
                txt(R.string.race_acc3),
                icon = Icons.Rounded.Flag,
                subtitle = txt(R.string.race_acc3_sub),
            )
        }
    }
    item(key = "safety") {
        Text(
            txt(R.string.race_safety),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** The figures on the bests card, in order. */
private val headline = listOf("0-60mph", "0-100kmh", "60ft", "1/8mi", "1/4mi", "1/2mi", "100-200kmh", "100-0kmh")

private fun LazyListScope.dataSection(vm: RacingViewModel, runs: List<SavedRun>, bests: List<PersonalBest>, mph: Boolean) {
    if (runs.isEmpty()) {
        item(key = "empty") {
            GlassCard {
                Text(txt(R.string.race_no_runs), style = MaterialTheme.typography.titleMedium)
                Text(
                    txt(R.string.race_no_runs_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    bestsBoardItems(vm, mph)
    item(key = "runs-title") { SectionTitle(txt(R.string.race_all_runs), trailing = "${runs.size}") }
    items(runs, key = { "run-${it.run.id}" }) { r -> RunRow(r, mph, onClick = { vm.open(RacingPage.Run(r.run.id)) }) }
}

@Composable
private fun RunRow(r: SavedRun, mph: Boolean, onClick: () -> Unit) {
    val headlineMetric = listOf("0-100kmh", "0-60mph", "1/4mi").firstNotNullOfOrNull { id -> r.metric(id)?.let { id to it } }
        ?: r.metrics.firstOrNull()?.let { it.id to it }
    GlassCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.apple.racing.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (r.run.mode == "drag") Icons.Rounded.Speed else Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.apple.racing)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    headlineMetric?.let { (id, m) -> "${figureLabel(id)}  ${formatRunSeconds(m.seconds)}" } ?: txt(R.string.race_run),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val quarter = r.metric("1/4mi")
                Text(
                    listOfNotNull(
                        "${formatDate(r.run.startedAt)} ${formatTime(r.run.startedAt)}",
                        quarter?.let { txt(R.string.race_quarter, formatRunSeconds(it.seconds)) },
                        txt(R.string.race_top_speed_short, formatSpeedIn(r.run.peakSpeed, mph)),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.size(8.dp).background(gpsGradeColor(runGrade(r)), CircleShape))
        }
    }
}

/** A run's signal grade from what was saved with it, same scale as live. */
internal fun runGrade(r: SavedRun): Int {
    val run = r.run
    return when {
        run.gpsHz >= 5 && (run.speedAccuracy ?: 0.3) <= 0.5 -> 3
        (run.gpsHz >= 1.5 || run.accelUsed) && (run.speedAccuracy ?: 0.5) <= 1.0 -> 2
        else -> 1
    }
}

private fun LazyListScope.trackSection(vm: RacingViewModel, tracks: List<TrackSummary>, sessions: List<SessionSummary>, active: Boolean) {
    item(key = "lap-hero") {
        val green = Color(0xFF0B7A3E)
        HeroCard(listOf(green, Color(0xFF053D20)), watermark = Icons.Rounded.SportsScore) {
            Text(txt(R.string.race_lap_timer), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(
                txt(R.string.race_lap_body),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            PrimaryButton(
                if (active) txt(R.string.race_open_laps) else txt(R.string.race_new_track),
                onClick = { if (active) vm.open(RacingPage.Live) else vm.start(RacingMode.Laps) },
                icon = Icons.Rounded.Flag,
                container = Color.White,
                content = green,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    if (tracks.isNotEmpty()) {
        item(key = "tracks-title") { SectionTitle(txt(R.string.race_your_tracks)) }
        items(tracks, key = { "track-${it.track.id}" }) { t ->
            TrackRow(t, onStart = { vm.start(RacingMode.Laps, t.track.id) }, onRename = { vm.renameTrack(t.track, it) }, onDelete = { vm.deleteTrack(t.track) })
        }
    }
    if (sessions.isNotEmpty()) {
        item(key = "sessions-title") { SectionTitle(txt(R.string.race_sessions)) }
        items(sessions, key = { "session-${it.session.id}" }) { s ->
            GlassCard(onClick = { vm.open(RacingPage.Session(s.session.id)) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.track?.name ?: txt(R.string.race_tab_track), style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${formatDate(s.session.startedAt)} · ${plural(R.plurals.race_laps, s.laps.size)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    s.best?.let { Text(formatLap(it.time), style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.apple.green) }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(t: TrackSummary, onStart: () -> Unit, onRename: (String) -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    GlassCard(onClick = onStart) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.apple.green.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SportsScore, contentDescription = null, tint = MaterialTheme.apple.green)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(t.track.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(
                        t.track.bestLapTime?.let { txt(R.string.race_best_lap, formatLap(it)) },
                        plural(R.plurals.race_laps, t.laps),
                        txt(R.string.race_tap_to_start),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = txt(R.string.race_track_options)) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(txt(R.string.race_rename)) }, onClick = {
                        menu = false
                        renaming = true
                    })
                    DropdownMenuItem(text = { Text(txt(R.string.app_delete)) }, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
        }
    }
    if (renaming) {
        var name by remember { mutableStateOf(t.track.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(txt(R.string.race_rename_track)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(txt(R.string.app_name_field)) }) },
            confirmButton = {
                TextButton(onClick = {
                    onRename(name)
                    renaming = false
                }) { Text(txt(R.string.app_save)) }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(txt(R.string.app_cancel)) } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(txt(R.string.race_delete_track, t.track.name)) },
            text = { Text(txt(R.string.race_delete_track_body)) },
            confirmButton = {
                TextButton(onClick = {
                    onDelete()
                    deleting = false
                }) { Text(txt(R.string.app_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(txt(R.string.app_cancel)) } },
        )
    }
}
