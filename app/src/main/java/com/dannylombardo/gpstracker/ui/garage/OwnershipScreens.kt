package com.dannylombardo.gpstracker.ui.garage

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.CarExpense
import com.dannylombardo.gpstracker.data.CarLease
import com.dannylombardo.gpstracker.data.ExpenseCategory
import com.dannylombardo.gpstracker.data.Glovebox
import com.dannylombardo.gpstracker.data.Receipts
import com.dannylombardo.gpstracker.garage.GloveboxDates
import com.dannylombardo.gpstracker.garage.LeasePlan
import com.dannylombardo.gpstracker.ui.AppSwitch
import com.dannylombardo.gpstracker.ui.GlassCard
import com.dannylombardo.gpstracker.ui.GroupedRow
import com.dannylombardo.gpstracker.ui.GroupedSection
import com.dannylombardo.gpstracker.ui.PrimaryButton
import com.dannylombardo.gpstracker.ui.ReceiptViewer
import com.dannylombardo.gpstracker.ui.RowDivider
import com.dannylombardo.gpstracker.ui.SegmentedControl
import com.dannylombardo.gpstracker.ui.SectionTitle
import com.dannylombardo.gpstracker.ui.TintedButton
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.rememberPhotoSource
import com.dannylombardo.gpstracker.ui.theme.apple
import java.time.ZoneId
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt

/** A date picker for any day, past or future (lease ends and renewals are ahead). */
private fun pickDate(context: Context, current: Long?, onPick: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = current ?: System.currentTimeMillis() }
    DatePickerDialog(
        context,
        { _, y, m, d ->
            c.set(y, m, d, 12, 0, 0)
            onPick(c.timeInMillis)
        },
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH),
        c.get(Calendar.DAY_OF_MONTH),
    ).show()
}

/** The Garage tab's way into the lease tracker, running costs and glovebox. */
@Composable
internal fun OwningRows(vm: GarageViewModel) {
    val status by vm.leaseStatus.collectAsStateWithLifecycle()
    val cost by vm.trueCost.collectAsStateWithLifecycle()
    val box by vm.glovebox.collectAsStateWithLifecycle()
    GroupedSection {
        GroupedRow(
            "Lease kilometres",
            icon = Icons.Rounded.Speed,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = status?.let {
                if (it.aheadKm > 0) "${formatKmWhole(it.aheadKm)} over the pace" else "${formatKmWhole(-it.aheadKm)} under the pace"
            } ?: "Track a lease's km allowance",
            showChevron = true,
            onClick = { vm.open(GaragePage.Lease) },
        )
        RowDivider()
        GroupedRow(
            "True cost",
            icon = Icons.Rounded.Payments,
            iconColor = MaterialTheme.apple.green,
            subtitle = cost?.perKm?.let { "${formatMoney(it)} per km, ${formatMoney(cost!!.perMonth)} a month" } ?: "Insurance, payments and the rest",
            showChevron = true,
            onClick = { vm.open(GaragePage.Costs) },
        )
        RowDivider()
        GroupedRow(
            "Glovebox",
            icon = Icons.Rounded.Badge,
            iconColor = MaterialTheme.apple.orange,
            subtitle = box?.let { b -> GloveboxDates.due(b, System.currentTimeMillis(), ZoneId.systemDefault()).firstOrNull()?.let(GloveboxDates::text) }
                ?: "Insurance, registration, roadside number",
            showChevron = true,
            onClick = { vm.open(GaragePage.Glovebox) },
        )
    }
}

@Composable
internal fun LeaseScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val carId by vm.carId.collectAsStateWithLifecycle()
    val lease by vm.lease.collectAsStateWithLifecycle()
    val status by vm.leaseStatus.collectAsStateWithLifecycle()
    var start by remember(lease) { mutableStateOf(lease?.startTime) }
    var end by remember(lease) { mutableStateOf(lease?.endTime) }
    var yearly by remember(lease) { mutableStateOf(plainNumber(lease?.yearlyKm)) }
    var fee by remember(lease) { mutableStateOf(plainNumber(lease?.feePerKm)) }
    var already by remember(lease) { mutableStateOf(plainNumber(lease?.kmAtStart?.takeIf { it > 0 })) }
    val car = carId
    val s = start
    val e = end
    val yearlyKm = parseNumber(yearly)?.takeIf { it > 0 }
    val canSave = car != null && s != null && e != null && e > s && yearlyKm != null

    GarageList(title = "Lease kilometres", subtitle = "Allowance, pace and overage", onBack = onBack) {
        val st = status
        val l = lease
        if (st != null && l != null) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val over = st.aheadKm > 0
                        ProgressRing(st.progress, if (over) MaterialTheme.apple.orange else MaterialTheme.apple.green, size = 120.dp, thickness = 12.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${(st.progress * 100).roundToInt()}%", style = MaterialTheme.typography.titleLarge)
                                GaugeLabel("used")
                            }
                        }
                        Spacer(Modifier.size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Figure("Driven of ${formatKmWhole(st.allowedKm)}", formatKmWhole(st.drivenKm))
                            Figure(
                                if (over) "Over the pace" else "Under the pace",
                                formatKmWhole(abs(st.aheadKm)),
                                color = if (over) MaterialTheme.apple.orange else MaterialTheme.apple.green,
                            )
                            Figure("Days left", st.daysLeft.toString())
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val bill = LeasePlan.overageBill(st, l)
                    Text(
                        "At this pace you'll finish at ${formatKmWhole(st.projectedKm)}" +
                            if (st.projectedOverKm > 0) {
                                ", ${formatKmWhole(st.projectedOverKm)} over: about ${formatMoney(bill)} at ${formatMoney(l.feePerKm)}/km."
                            } else {
                                ", inside the allowance."
                            } + (LeasePlan.kmPerDayLeft(st)?.let { " To land on it exactly: ${it.roundToInt()} km a day from here." } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            GroupedSection(
                header = "The lease",
                footer = "Counts this car's drives since the lease began. If the car had already done some of the allowance before the app was tracking it, put those km in.",
            ) {
                GroupedRow("Starts", value = s?.let(::shortDate) ?: "Pick", showChevron = true, onClick = { pickDate(context, s) { start = it } })
                RowDivider(16.dp)
                GroupedRow("Ends", value = e?.let(::shortDate) ?: "Pick", showChevron = true, onClick = { pickDate(context, e) { end = it } })
                InputRow("Allowance", yearly, { yearly = it }, "20000", unit = "km / year", number = true)
                InputRow("Fee over the allowance", fee, { fee = it }, "0.15", unit = "$ / km", number = true)
                InputRow("Already driven on the lease", already, { already = it }, "0", unit = "km", number = true)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    "Save",
                    enabled = canSave,
                    onClick = {
                        if (car != null && s != null && e != null && yearlyKm != null) {
                            vm.saveLease(CarLease(car, s, e, yearlyKm, parseNumber(fee) ?: 0.0, parseNumber(already) ?: 0.0))
                        }
                    },
                )
                if (l != null) TintedButton("Remove lease", color = MaterialTheme.apple.red, onClick = { vm.deleteLease(l.carId) })
            }
        }
    }
}

@Composable
internal fun CostsScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val carId by vm.carId.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val cost by vm.trueCost.collectAsStateWithLifecycle()
    var category by remember { mutableStateOf(ExpenseCategory.INSURANCE) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf(false) }
    var time by remember { mutableLongStateOf(System.currentTimeMillis()) }

    GarageList(title = "True cost", subtitle = "Everything this car costs", onBack = onBack) {
        cost?.let { c ->
            item {
                GlassCard {
                    Row {
                        Figure("Per km", c.perKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                        Figure("Per month", formatMoney(c.perMonth), Modifier.weight(1f))
                        Figure(if (c.months == 12) "Last 12 months" else "Last ${c.months} mo.", formatMoney(c.total), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    val parts = listOf("Fuel" to c.fuel, "Maintenance" to c.maintenance) + c.byCategory.map { it.key.label to it.value }
                    parts.filter { it.second > 0 }.forEach { (label, value) ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatMoney(value), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Fuel from your fill-ups, maintenance from the upkeep log, the rest from below, over ${formatKmWhole(c.km)} driven.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            GroupedSection(header = "Add a cost", footer = "Monthly costs repeat every month from their date until you delete them.") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ExpenseCategory.entries.forEach { c ->
                        val on = c == category
                        Text(
                            c.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.small)
                                .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.apple.fill)
                                .clickable { category = c }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
                InputRow("Amount", amount, { amount = it }, "0.00", unit = "$", number = true)
                InputRow("Note", note, { note = it.take(80) }, "Optional")
                GroupedRow("Date", value = shortDate(time), showChevron = true, onClick = { pickDate(context, time) { time = it } })
                RowDivider(16.dp)
                GroupedRow("Every month", trailing = { AppSwitch(monthly, { monthly = it }) })
            }
        }
        item {
            val value = parseNumber(amount)?.takeIf { it > 0 }
            val car = carId
            PrimaryButton(
                "Add",
                enabled = value != null && car != null,
                onClick = {
                    if (value != null && car != null) {
                        vm.saveExpense(CarExpense(carId = car, category = category.name, amount = value, time = time, monthly = monthly, note = note.trim().ifEmpty { null }))
                        amount = ""
                        note = ""
                    }
                },
            )
        }
        if (expenses.isNotEmpty()) {
            item { SectionTitle("Costs entered") }
            item {
                GroupedSection {
                    expenses.forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            ExpenseCategory.of(x.category).label + (x.note?.let { " · $it" } ?: ""),
                            subtitle = (if (x.monthly) "Monthly since " else "") + shortDate(x.time),
                            value = formatMoney(x.amount),
                            trailing = {
                                IconButton(onClick = { vm.deleteExpense(x.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete cost", tint = MaterialTheme.apple.red)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GloveboxScreen(vm: GarageViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val carId by vm.carId.collectAsStateWithLifecycle()
    val saved by vm.glovebox.collectAsStateWithLifecycle()
    val car = carId
    val box = saved ?: car?.let { Glovebox(carId = it) }
    var insurer by remember(saved?.carId) { mutableStateOf(saved?.insurer.orEmpty()) }
    var policy by remember(saved?.carId) { mutableStateOf(saved?.policyNumber.orEmpty()) }
    var roadside by remember(saved?.carId) { mutableStateOf(saved?.roadsideNumber.orEmpty()) }
    var viewing by remember { mutableStateOf<String?>(null) }
    // Typed fields save themselves a moment after typing stops.
    LaunchedEffect(insurer, policy, roadside) {
        val b = box ?: return@LaunchedEffect
        val next = b.copy(insurer = insurer.trim().ifEmpty { null }, policyNumber = policy.trim().ifEmpty { null }, roadsideNumber = roadside.trim().ifEmpty { null })
        if (next != b) {
            kotlinx.coroutines.delay(700)
            vm.saveGlovebox(next)
        }
    }
    val photos = rememberPhotoSource(onSaved = { name ->
        box?.let { vm.saveGlovebox(it.copy(photos = (it.photoFiles + name).joinToString(","))) }
    })

    GarageList(title = "Glovebox", subtitle = "The car's papers, on your phone", onBack = onBack) {
        if (box == null) return@GarageList
        item {
            GroupedSection(header = "Insurance") {
                InputRow("Insurer", insurer, { insurer = it.take(60) }, "Optional")
                InputRow("Policy number", policy, { policy = it.take(40) }, "Optional")
                DateRow("Renewal", box.insuranceRenewal, context, { vm.saveGlovebox(box.copy(insuranceRenewal = it)) })
                InputRow("Roadside assistance number", roadside, { roadside = it.take(30) }, "Optional")
            }
        }
        item {
            GroupedSection(header = "Expiry dates", footer = "You're reminded 30 days and 7 days before each date (with the Garage's maintenance reminders on).") {
                DateRow("Registration", box.registrationExpiry, context, { vm.saveGlovebox(box.copy(registrationExpiry = it)) })
                RowDivider(16.dp)
                DateRow("Driver's licence", box.licenceExpiry, context, { vm.saveGlovebox(box.copy(licenceExpiry = it)) })
            }
        }
        item {
            GroupedSection(header = "Photos of the papers", footer = "Kept in the app's private storage on this phone. Like receipts, they aren't in the backup file.") {
                if (box.photoFiles.isNotEmpty()) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        box.photoFiles.forEach { name ->
                            Box {
                                PaperThumb(name, onOpen = { viewing = name })
                                IconButton(onClick = { vm.removeGloveboxPhoto(box, name) }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove photo", tint = MaterialTheme.apple.red)
                                }
                            }
                        }
                    }
                }
                if (photos.busy) {
                    GroupedRow("Saving photo…")
                } else {
                    GroupedRow("Take photo", icon = Icons.Rounded.PhotoCamera, iconColor = MaterialTheme.apple.orange, onClick = photos.takePhoto)
                    RowDivider()
                    GroupedRow("Choose photo", icon = Icons.Rounded.PhotoLibrary, iconColor = MaterialTheme.apple.blue, onClick = photos.choosePhoto)
                }
            }
        }
    }
    viewing?.let { ReceiptViewer(it, onClose = { viewing = null }) }
}

@Composable
private fun DateRow(label: String, date: Long?, context: Context, onPick: (Long) -> Unit) {
    GroupedRow(label, value = date?.let(::shortDate) ?: "Not set", showChevron = true, onClick = { pickDate(context, date, onPick) })
}

@Composable
private fun PaperThumb(name: String, onOpen: () -> Unit) {
    val context = LocalContext.current
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, name) {
        value = Receipts.load(context, name, maxEdge = 320)?.asImageBitmap()
    }
    Box(
        Modifier.size(width = 96.dp, height = 124.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.apple.fill).clickable(onClick = onOpen),
        contentAlignment = Alignment.Center,
    ) {
        image?.let { Image(it, contentDescription = "Photo of a paper", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
