package com.dannylombardo.gpstracker.ui.garage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.HouseholdDriver
import com.dannylombardo.gpstracker.data.WeeklySummary
import com.dannylombardo.gpstracker.garage.DriverSummary
import com.dannylombardo.gpstracker.garage.Recalls
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.TintedButton
import java.io.File
import java.time.LocalDate

/**
 * The recall check, off until turned on here. Says where the list comes from, that it's by
 * make, model and year (not this very car), and when it last looked.
 */
@Composable
internal fun RecallsScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val garage by vm.garage.collectAsStateWithLifecycle()
    val changed by vm.recallsChanged.collectAsStateWithLifecycle()
    val outcome by vm.recallOutcome.collectAsStateWithLifecycle()
    val g = garage
    // Re-read the saved state whenever a check finishes or the switch flips.
    val enabled = remember(changed) { Recalls.isEnabled(context) }
    val blocked = remember(changed) { Recalls.isBlocked(context) }
    val found = remember(changed, g?.car?.id) { g?.let { Recalls.cached(context, it.car.id) }.orEmpty() }
    val last = remember(changed, g?.car?.id) { g?.let { Recalls.lastCheck(context, it.car.id) } ?: 0L }
    val hasDetails = Recalls.url(g?.spec?.make, g?.spec?.model, g?.spec?.year) != null
    LaunchedEffect(enabled, g?.car?.id) { if (enabled) vm.checkRecalls(force = false) }

    GarageList(title = "Recall check", subtitle = g?.spec?.title ?: g?.car?.name, onBack = onBack) {
        item {
            GroupedSection(
                footer = "When on, the app asks Transport Canada's public Vehicle Recalls Database about this car's make, model and year, " +
                    "at most once a day. Only those three things are sent. This app isn't Transport Canada or an official notice: the list is " +
                    "for the model year, not your own car, and can't tell if a recall was already repaired. Confirm with a dealer or the maker.",
            ) {
                GroupedRow("Check for recalls", subtitle = "Off unless you turn it on", trailing = { AppSwitch(enabled, vm::setRecallsEnabled) })
            }
        }
        if (!enabled) return@GarageList
        item {
            GroupedSection(
                header = "Listed for this model year",
                footer = when {
                    blocked -> "The database refused the app's request, so it has stopped asking. Turn the switch off and on to try again another day."
                    !hasDetails -> "Add the car's make, model and year on its spec sheet first."
                    outcome == Recalls.Outcome.Failed -> "Couldn't reach the database just now. It will try again tomorrow."
                    last > 0 -> "Source: ${Recalls.SOURCE}. Last checked ${shortDate(last)}."
                    else -> "Source: ${Recalls.SOURCE}."
                },
            ) {
                if (found.isEmpty()) {
                    GroupedRow(if (last > 0 && hasDetails && !blocked) "No recalls listed" else "Not checked yet")
                }
                found.forEachIndexed { i, r ->
                    if (i > 0) RowDivider(16.dp)
                    GroupedRow("Recall ${r.number}", subtitle = r.date?.let { "Issued $it" })
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasDetails && !blocked) TintedButton("Check now", onClick = { vm.checkRecalls(force = true) })
                TintedButton("Look a recall up at Transport Canada", onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Recalls.SEARCH_PAGE))) }
                })
            }
        }
    }
}

/**
 * A named driver's week, shown first and shared only by a tap: as text, or as a picture.
 * Nothing leaves the phone otherwise.
 */
@Composable
internal fun DriverSummaryDialog(vm: GarageViewModel, driver: HouseholdDriver, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var which by remember { mutableIntStateOf(0) }
    val thisWeek = WeeklySummary.weekStartOf(LocalDate.now())
    val week = remember(driver.id, which) { vm.driverWeek(driver, if (which == 0) thisWeek else thisWeek.minusWeeks(1)) }
    val lines = DriverSummary.lines(week)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${driver.name}'s weekly summary") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SegmentedControl(listOf("This week", "Last week"), which, { which = it })
                lines.drop(1).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    "Totals only: no places, routes or times. It's shared only if ${driver.name} taps Share; nothing is sent on its own and nobody is tracked live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, DriverSummary.text(week))
                context.startActivity(Intent.createChooser(send, "Share the summary"))
            }) { Text("Share as text") }
        },
        dismissButton = {
            TextButton(onClick = {
                val uri = summaryPicture(context, lines)
                val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                context.startActivity(Intent.createChooser(send, "Share the summary"))
            }) { Text("Share as picture") }
        },
    )
}

/** Draws the summary's lines on a plain card and saves it in the app's shared cache folder. */
private fun summaryPicture(context: Context, lines: List<String>): Uri {
    val w = 1080
    val pad = 72f
    val head = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 50f; typeface = Typeface.DEFAULT_BOLD }
    val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(225, 228, 235); textSize = 44f }
    val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(150, 155, 165); textSize = 34f }
    fun wrap(text: String, paint: Paint): List<String> {
        val out = mutableListOf<String>()
        var line = ""
        for (word in text.split(' ')) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(next) > w - 2 * pad && line.isNotEmpty()) {
                out += line
                line = word
            } else {
                line = next
            }
        }
        return out + line
    }
    val drawn = wrap(lines.first(), head).map { it to head } + lines.drop(1).flatMap { l -> wrap(l, body).map { it to body } } +
        listOf("Driven" to small)
    val h = (pad * 2 + drawn.size * 72f).toInt()
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.rgb(22, 24, 30))
    var y = pad + 40f
    for ((text, paint) in drawn) {
        canvas.drawText(text, pad, y, paint)
        y += 72f
    }
    // The same cache folder the camera uses, the only one the FileProvider shares.
    val file = File(File(context.cacheDir, "camera").apply { mkdirs() }, "weekly-summary.png")
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
