package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat as AndroidDateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.FuelCheck
import com.dannylombardo.gpstracker.data.FuelEconomy
import com.dannylombardo.gpstracker.data.FuelGrade
import com.dannylombardo.gpstracker.data.FuelUp
import com.dannylombardo.gpstracker.data.Units
import com.dannylombardo.gpstracker.data.Receipts
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.util.Calendar

/**
 * The fill-up form as a Material sheet that slides up over the page: Cancel on the left,
 * Save on the right, the fields as outlined text fields, and Delete at the bottom for one already
 * logged. Drawn in the page rather than a dialog window so it gets the real system bar
 * and keyboard insets. Shown while [draft] isn't null.
 */
@Composable
internal fun FuelUpSheet(
    draft: FuelUp?,
    stats: FuelEconomy.FuelUpStats?,
    cars: List<Car>,
    onSave: (FuelUp) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    suspect: FuelCheck.Suspect? = null,
) {
    // Keeps the last form on screen while it slides away.
    var shown by remember { mutableStateOf(draft) }
    // Photos taken or picked since the sheet opened (receipts, pump scans). When it closes,
    // saved or not, every one that isn't the saved fill-up's receipt is thrown away.
    val context = LocalContext.current
    var newPhotos by remember { mutableStateOf(emptySet<String>()) }
    fun discardPhotos(keep: String? = null) {
        Receipts.delete(context, newPhotos - setOfNotNull(keep))
        newPhotos = emptySet()
    }
    val dismiss = {
        discardPhotos()
        onDismiss()
    }
    if (draft != null) shown = draft
    val visible = draft != null
    val scrim by animateFloatAsState(if (visible) 0.4f else 0f, tween(300), label = "scrim")

    if (scrim > 0f) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .pointerInput(Unit) { detectTapGestures { dismiss() } },
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(tween(380)) { it },
        exit = slideOutVertically(tween(300)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        val current = shown ?: return@AnimatedVisibility
        BackHandler(enabled = visible, onBack = dismiss)
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp), contentAlignment = Alignment.BottomCenter) {
            FuelUpForm(
                current,
                stats,
                cars,
                onSave = {
                    discardPhotos(keep = it.receiptFile)
                    onSave(it)
                },
                onDelete = {
                    discardPhotos()
                    onDelete()
                },
                onDismiss = dismiss,
                onPhotoAdded = { newPhotos = newPhotos + it },
                suspect = suspect,
            )
        }
    }
}

@Composable
private fun FuelUpForm(
    draft: FuelUp,
    stats: FuelEconomy.FuelUpStats?,
    cars: List<Car>,
    onSave: (FuelUp) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onPhotoAdded: (String) -> Unit,
    suspect: FuelCheck.Suspect? = null,
) {
    val context = LocalContext.current
    val isNew = draft.id == 0L
    var litresText by remember(draft) { mutableStateOf(if (isNew) "" else Units.editable(Units.volume(draft.litres))) }
    var priceText by remember(draft) { mutableStateOf(if (isNew) "" else Units.editable(Units.pricePerVolume(draft.pricePerLitre))) }
    var station by remember(draft) { mutableStateOf(draft.stationName.orEmpty()) }
    var fullTank by remember(draft) { mutableStateOf(draft.isFullTank) }
    var time by remember(draft) { mutableLongStateOf(draft.time) }
    var carId by remember(draft) { mutableStateOf(draft.carId) }
    var receipt by remember(draft) { mutableStateOf(draft.receiptFile) }
    var grade by remember(draft) { mutableStateOf(draft.fuelGrade) }
    var missedBefore by remember(draft) { mutableStateOf(draft.missedBefore) }
    // In Quebec, a new fill-up at a listed station starts from its posted price (still editable).
    GasPricePrefill(draft, grade, priceText.isEmpty()) { perLitre -> priceText = parseNumber(perLitre)?.let { Units.editable(Units.pricePerVolume(it)) } ?: perLitre }
    // A photo of the pump read into the form, and which fields it filled (until edited).
    var scan by remember(draft) { mutableStateOf<PumpScan?>(null) }
    var receiptBeforeScan by remember(draft) { mutableStateOf(draft.receiptFile) }
    var litresFromPhoto by remember(draft) { mutableStateOf(false) }
    var priceFromPhoto by remember(draft) { mutableStateOf(false) }

    fun scanned(result: PumpScan) {
        onPhotoAdded(result.photo)
        if (receipt != scan?.photo) receiptBeforeScan = receipt
        scan = result
        // Kept as the receipt unless unticked.
        receipt = result.photo
        val reading = result.reading
        reading?.litres?.let {
            litresText = Units.editable(Units.volume(it))
            litresFromPhoto = true
        }
        reading?.pricePerLitre?.let {
            priceText = Units.editable(Units.pricePerVolume(it))
            priceFromPhoto = true
        }
    }

    // Typed in the units picked in Settings (US: gallons and price per gallon); kept in litres.
    val litres = parseNumber(litresText)?.takeIf { it > 0 }?.let { Units.litresFrom(it) }
    val price = parseNumber(priceText)?.takeIf { it > 0 }?.let { Units.pricePerLitreFrom(it) }
    val canSave = litres != null && price != null

    fun save() {
        if (litres != null && price != null) {
            onSave(
                draft.copy(
                    time = time,
                    litres = litres,
                    pricePerLitre = price,
                    isFullTank = fullTank,
                    stationName = station.trim().ifEmpty { null },
                    carId = carId,
                    receiptFile = receipt,
                    grade = grade?.name,
                    missedBefore = missedBefore,
                ),
            )
        }
    }

    fun pickDateTime() = showDateTimePicker(context, time) { time = it }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .shadow(8.dp, sheetShape)
            .clip(sheetShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            // Swallows taps so they don't fall through to the scrim and close the sheet.
            .pointerInput(Unit) { detectTapGestures { } }
            .imePadding(),
    ) {
        // The grabber and the bar: Cancel, title, Save.
        Box(
            Modifier
                .padding(top = 12.dp)
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), CircleShape)
                .align(Alignment.CenterHorizontally),
        )
        Box(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp)) {
            SheetTextButton(stringResource(R.string.fuel_cancel), onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart))
            Text(
                if (isNew) stringResource(R.string.fuel_form_add) else stringResource(R.string.fuel_fill_up),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(Alignment.Center),
            )
            SheetTextButton(
                stringResource(R.string.fuel_save),
                onClick = ::save,
                enabled = canSave,
                bold = true,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            if (!isNew && stats != null) FuelUpStatsPanel(draft, stats)
            if (!isNew && suspect != null && suspect.fuelUpId == draft.id) {
                SuspectPanel(
                    suspect,
                    onPartFill = { onSave(draft.copy(isFullTank = false)) },
                    onMissed = { onSave(draft.copy(missedBefore = true)) },
                )
            }

            if (isNew) {
                val scanned = scan
                PumpScanSection(
                    scan = scanned,
                    keepPhoto = scanned != null && receipt == scanned.photo,
                    onKeepPhotoChange = { keep ->
                        if (scanned != null) receipt = if (keep) scanned.photo else receiptBeforeScan
                    },
                    onScanned = ::scanned,
                )
            }

            if (cars.size > 1) {
                Column {
                    Text(
                        stringResource(R.string.fuel_car),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
                    )
                    CarChoiceChips(cars, selectedId = carId, onSelect = { carId = it })
                }
            }

            GroupedSection(
                header = stringResource(R.string.fuel_fill_up),
                footer = if (canSave) stringResource(R.string.fuel_total, formatMoney(litres!! * price!!)) else null,
            ) {
                NumberRow(
                    Units.volumeName(),
                    litresText,
                    onChange = {
                        litresText = it
                        litresFromPhoto = false
                    },
                    placeholder = "0.0",
                    unit = Units.volumeUnit(),
                    note = stringResource(R.string.fuel_read_from_photo).takeIf { litresFromPhoto },
                )
                NumberRow(
                    Units.pricePerVolumeName(),
                    priceText,
                    onChange = {
                        priceText = it
                        priceFromPhoto = false
                    },
                    placeholder = "0.000",
                    unit = "/" + Units.volumeUnit(),
                    note = stringResource(R.string.fuel_read_from_photo).takeIf { priceFromPhoto },
                )
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        stringResource(R.string.fuel_grade),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    SegmentedControl(
                        options = FuelGrade.entries.map { it.short },
                        selected = grade?.ordinal,
                        onSelect = { grade = FuelGrade.entries[it] },
                    )
                }
                GroupedRow(
                    stringResource(R.string.fuel_full_tank),
                    subtitle = stringResource(R.string.fuel_full_tank_hint),
                    trailing = { AppSwitch(checked = fullTank, onCheckedChange = { fullTank = it }) },
                )
            }

            GroupedSection(header = stringResource(R.string.fuel_details)) {
                TextRow(stringResource(R.string.fuel_station), station, onChange = { station = it }, placeholder = stringResource(R.string.fuel_optional))
                GroupedRow(
                    stringResource(R.string.fuel_date),
                    value = "${formatDate(time)}, ${formatTime(time)}",
                    onClick = ::pickDateTime,
                    showChevron = true,
                )
            }

            ReceiptSection(
                receipt = receipt,
                onAdded = {
                    onPhotoAdded(it)
                    receipt = it
                },
                onRemove = { receipt = null },
            )

            if (!isNew) {
                GroupedSection(footer = stringResource(R.string.fuel_missed_hint)) {
                    GroupedRow(
                        stringResource(R.string.fuel_missed),
                        trailing = { AppSwitch(checked = missedBefore, onCheckedChange = { missedBefore = it }) },
                    )
                }
            }

            if (!isNew) {
                GroupedSection {
                    GroupedRow(
                        stringResource(R.string.fuel_delete),
                        titleColor = MaterialTheme.apple.red,
                        onClick = onDelete,
                    )
                }
            }
        }
    }
}

/** The phone's date picker then time picker, for a moment no later than today. */
internal fun showDateTimePicker(context: Context, time: Long, onPick: (Long) -> Unit) {
    val calendar = Calendar.getInstance().apply { timeInMillis = time }
    DatePickerDialog(
        context,
        { _, year, month, day ->
            calendar.set(year, month, day)
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                    calendar.set(Calendar.MINUTE, minute)
                    onPick(calendar.timeInMillis)
                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                AndroidDateFormat.is24HourFormat(context),
            ).show()
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH),
    ).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
}

/** A sheet's bar action: Save is a filled button, Cancel and Back are text buttons. */
@Composable
internal fun SheetTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    bold: Boolean = false,
) {
    if (bold) {
        androidx.compose.material3.Button(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text) }
    } else {
        androidx.compose.material3.TextButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(text) }
    }
}

/** A grouped row with its label on the left and a right-aligned number field. */
@Composable
internal fun NumberRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    unit: String,
    note: String? = null,
) {
    FieldRow(label, value, onChange, placeholder, KeyboardType.Decimal, unit, note)
}

@Composable
private fun TextRow(label: String, value: String, onChange: (String) -> Unit, placeholder: String) {
    FieldRow(label, value, onChange, placeholder, KeyboardType.Text, null)
}

@Composable
private fun FieldRow(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    keyboard: KeyboardType,
    unit: String?,
    note: String? = null,
) {
    // A field filled from a photo is outlined and captioned in the accent colour until edited.
    val accent = MaterialTheme.colorScheme.tertiary
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        suffix = unit?.let { { Text(it) } },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        supportingText = note?.let { { Text(it) } },
        colors = if (note != null) {
            OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = accent,
                focusedBorderColor = accent,
                unfocusedSupportingTextColor = accent,
                focusedSupportingTextColor = accent,
                unfocusedLabelColor = accent,
            )
        } else {
            OutlinedTextFieldDefaults.colors()
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/** What this fill-up tells you, above the form when you open one you've already logged. */
@Composable
private fun FuelUpStatsPanel(fuelUp: FuelUp, stats: FuelEconomy.FuelUpStats) {
    val since = stats.distanceSincePreviousMeters
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (since == null) {
                Text(
                    stringResource(R.string.fuel_first_for_car),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                return@Column
            }
            Row {
                PanelStat(stringResource(R.string.fuel_since_last_title), formatKm(since), Modifier.weight(1f))
                PanelStat(stringResource(R.string.fuel_time_since), stats.millisSincePrevious?.let { formatGap(it.toDouble()) } ?: "–", Modifier.weight(1f))
            }
            val interval = stats.interval
            if (interval != null && interval.distanceMeters > 0) {
                Row {
                    PanelStat(stringResource(R.string.fuel_this_tank), interval.litresPer100Km?.let(::formatConsumption) ?: "–", Modifier.weight(1f))
                    PanelStat(stringResource(R.string.fuel_cost_per_km), interval.costPerKm?.let(::formatCostPerKm) ?: "–", Modifier.weight(1f))
                }
                if (interval.distanceMeters != since) {
                    Text(
                        stringResource(R.string.fuel_tank_measured, formatKm(interval.distanceMeters)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                    )
                }
            } else {
                Text(
                    if (fuelUp.isFullTank) stringResource(R.string.fuel_needs_full_before)
                    else stringResource(R.string.fuel_part_fill_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun PanelStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), color = MaterialTheme.colorScheme.onTertiaryContainer)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f))
    }
}

/** Accepts either a comma or a dot as the decimal separator. */
private fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

private fun plainNumber(value: Double): String = value.toBigDecimal().stripTrailingZeros().toPlainString()

/** A fill-up whose L/100km can't be right, with the two one-tap fixes. */
@Composable
private fun SuspectPanel(suspect: FuelCheck.Suspect, onPartFill: () -> Unit, onMissed: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.fuel_looks_off), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                stringResource(R.string.fuel_suspect_compare, formatConsumption(suspect.litresPer100Km), formatConsumption(suspect.usual)) + " " +
                    if (suspect.kind == FuelCheck.Kind.TOO_LOW) {
                        stringResource(R.string.fuel_suspect_too_low)
                    } else {
                        stringResource(R.string.fuel_suspect_too_high)
                    },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TintedButton(stringResource(R.string.fuel_was_part), onClick = onPartFill)
                TintedButton(stringResource(R.string.fuel_missed_one), onClick = onMissed)
            }
        }
    }
}
