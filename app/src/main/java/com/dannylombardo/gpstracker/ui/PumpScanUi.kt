package com.dannylombardo.gpstracker.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.PumpPhoto
import com.dannylombardo.gpstracker.data.PumpReading
import com.dannylombardo.gpstracker.ui.theme.apple

/** A photo of the pump's display and what was read off it. */
internal class PumpScan(val photo: String, val result: PumpPhoto.Result) {
    val reading: PumpReading.Reading? get() = (result as? PumpPhoto.Result.Read)?.reading

    /** Whether anything went into the form: the litres or the price. */
    val filledSomething: Boolean get() = reading?.let { it.litres != null || it.pricePerLitre != null } == true
}

/**
 * "Scan pump display" at the top of a new fill-up: a photo of the pump's screen (camera or
 * gallery) is read on the phone and the litres and price fill themselves in. Nothing is ever
 * saved from it directly: the fields are marked for checking, and the panel says what was
 * read, what was worked out and when nothing could be. [keepPhoto] keeps the photo as the
 * fill-up's receipt.
 */
@Composable
internal fun PumpScanSection(
    scan: PumpScan?,
    keepPhoto: Boolean,
    onKeepPhotoChange: (Boolean) -> Unit,
    onScanned: (PumpScan) -> Unit,
) {
    val context = LocalContext.current
    val photos = rememberPhotoSource(onSaved = { name -> onScanned(PumpScan(name, PumpPhoto.read(context, name))) })
    // Opened from the "Snap the pump" shortcut: go straight to the camera, once.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (QuickRequests.snapPump.compareAndSet(expect = true, update = false)) photos.takePhoto()
    }

    GroupedSection(
        header = "Scan pump display",
        footer = if (scan == null) {
            "Take a photo of the pump's screen and the litres and price fill themselves in. It's read on this phone and " +
                "the photo is never uploaded. Google's text reader (ML Kit) sends Google anonymous usage statistics, not the photo or its text."
        } else {
            null
        },
    ) {
        if (photos.busy) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(16.dp))
                Text("Reading the pump…", style = MaterialTheme.typography.bodyLarge)
            }
            return@GroupedSection
        }
        if (scan != null) {
            ScanResult(scan)
            GroupedRow(
                "Keep photo as receipt",
                onClick = { onKeepPhotoChange(!keepPhoto) },
                trailing = { Checkbox(checked = keepPhoto, onCheckedChange = onKeepPhotoChange) },
            )
            RowDivider(inset = 16.dp)
        }
        GroupedRow(
            if (scan == null) "Photo of the pump" else "Scan again",
            icon = Icons.Rounded.DocumentScanner,
            iconColor = MaterialTheme.apple.teal,
            onClick = photos.takePhoto,
        )
        RowDivider()
        GroupedRow(
            "Choose a photo",
            icon = Icons.Rounded.PhotoLibrary,
            iconColor = MaterialTheme.apple.blue,
            onClick = photos.choosePhoto,
        )
    }
}

/** What the photo gave, in a tinted panel: the figures and how far to trust them. */
@Composable
private fun ScanResult(scan: PumpScan) {
    val reading = scan.reading
    val (title, detail) = when {
        scan.result is PumpPhoto.Result.Failed -> "Couldn't read the photo" to scan.result.message
        reading == null || !scan.filledSomething ->
            "No pump figures found" to listOfNotNull(
                reading?.total?.let { "Only the total (${formatMoney(it)}) could be read." },
                "Fill in the litres and price yourself, or try again closer and straight on, without glare.",
            ).joinToString(" ")
        else -> "Read from photo — check" to scanSummary(reading)
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (scan.filledSomething) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    ) {
        val onColor = if (scan.filledSomething) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onErrorContainer
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = onColor)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = onColor)
        }
    }
}

/** "47.123 L at $1.592/L = $75.03", then what to double-check. */
private fun scanSummary(reading: PumpReading.Reading): String {
    val figures = listOfNotNull(
        reading.litres?.let { "${plainFigure(it)} L" },
        reading.pricePerLitre?.let { "at ${formatPricePerLitre(it)}" },
        reading.total?.let { "= ${formatMoney(it)}" },
    ).joinToString(" ")
    val check = when {
        reading.confident -> "Litres × price matches the total. Check them against the pump, then save."
        reading.derived == PumpReading.Field.PRICE -> "The price was worked out from the total and litres. Check it against the pump."
        reading.derived == PumpReading.Field.LITRES -> "The litres were worked out from the total and price. Check them against the pump."
        reading.derived == PumpReading.Field.TOTAL -> "The total wasn't readable. Check the litres and price against the pump."
        else -> "Only part of the display could be read. Fill in the rest and check it against the pump."
    }
    return "$figures. $check"
}

internal fun plainFigure(value: Double): String = value.toBigDecimal().stripTrailingZeros().toPlainString()
