package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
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
 * stringResource(R.string.fuel_scan_title) at the top of a new fill-up: a photo of the pump's screen (camera or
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
        header = stringResource(R.string.fuel_scan_title),
        footer = if (scan == null) {
            stringResource(R.string.fuel_scan_footer)
        } else {
            null
        },
    ) {
        if (photos.busy) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.fuel_scan_reading), style = MaterialTheme.typography.bodyLarge)
            }
            return@GroupedSection
        }
        if (scan != null) {
            ScanResult(scan)
            GroupedRow(
                stringResource(R.string.fuel_scan_keep),
                onClick = { onKeepPhotoChange(!keepPhoto) },
                trailing = { Checkbox(checked = keepPhoto, onCheckedChange = onKeepPhotoChange) },
            )
            RowDivider(inset = 16.dp)
        }
        GroupedRow(
            if (scan == null) stringResource(R.string.fuel_scan_photo) else stringResource(R.string.fuel_scan_again),
            icon = Icons.Rounded.DocumentScanner,
            iconColor = MaterialTheme.apple.teal,
            onClick = photos.takePhoto,
        )
        RowDivider()
        GroupedRow(
            stringResource(R.string.fuel_scan_choose),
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
        scan.result is PumpPhoto.Result.Failed -> stringResource(R.string.fuel_scan_failed) to scan.result.message
        reading == null || !scan.filledSomething ->
            stringResource(R.string.fuel_scan_nothing) to listOfNotNull(
                reading?.total?.let { stringResource(R.string.fuel_scan_only_total, formatMoney(it)) },
                stringResource(R.string.fuel_scan_try_again),
            ).joinToString(" ")
        else -> stringResource(R.string.fuel_read_from_photo) to scanSummary(reading)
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
@Composable
private fun scanSummary(reading: PumpReading.Reading): String {
    val figures = listOfNotNull(
        reading.litres?.let { "${plainFigure(it)} L" },
        reading.pricePerLitre?.let { stringResource(R.string.fuel_scan_at, formatPricePerLitre(it)) },
        reading.total?.let { "= ${formatMoney(it)}" },
    ).joinToString(" ")
    val check = when {
        reading.confident -> stringResource(R.string.fuel_scan_confident)
        reading.derived == PumpReading.Field.PRICE -> stringResource(R.string.fuel_scan_derived_price)
        reading.derived == PumpReading.Field.LITRES -> stringResource(R.string.fuel_scan_derived_litres)
        reading.derived == PumpReading.Field.TOTAL -> stringResource(R.string.fuel_scan_no_total)
        else -> stringResource(R.string.fuel_scan_partial)
    }
    return "$figures. $check"
}

internal fun plainFigure(value: Double): String = value.toBigDecimal().stripTrailingZeros().toPlainString()
