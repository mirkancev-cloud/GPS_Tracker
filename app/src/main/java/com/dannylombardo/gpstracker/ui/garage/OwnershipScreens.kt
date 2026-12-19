package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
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
            gs(R.string.gar_lease_kilometres),
            icon = Icons.Rounded.Speed,
            iconColor = MaterialTheme.apple.indigo,
            subtitle = status?.let {
                if (it.aheadKm > 0) gs(R.string.gar_over_the_pace, formatKmWhole(it.aheadKm)) else gs(R.string.gar_under_the_pace, formatKmWhole(-it.aheadKm))
            } ?: gs(R.string.gar_track_a_leases_km_allowance),
            showChevron = true,
            onClick = { vm.open(GaragePage.Lease) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_true_cost),
            icon = Icons.Rounded.Payments,
            iconColor = MaterialTheme.apple.green,
            subtitle = cost?.perKm?.let { gs(R.string.gar_per_km_a_month, formatMoney(it), formatMoney(cost!!.perMonth)) } ?: gs(R.string.gar_insurance_payments_and_the_rest),
            showChevron = true,
            onClick = { vm.open(GaragePage.Costs) },
        )
        RowDivider()
        GroupedRow(
            gs(R.string.gar_glovebox),
            icon = Icons.Rounded.Badge,
            iconColor = MaterialTheme.apple.orange,
            subtitle = box?.let { b -> GloveboxDates.due(b, System.currentTimeMillis(), ZoneId.systemDefault()).firstOrNull()?.let(GloveboxDates::text) }
                ?: gs(R.string.gar_insurance_registration_roadside_number),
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

    GarageList(title = gs(R.string.gar_lease_kilometres), subtitle = gs(R.string.gar_allowance_pace_and_overage), onBack = onBack) {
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
                                GaugeLabel(gs(R.string.gar_used))
                            }
                        }
                        Spacer(Modifier.size(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Figure(gs(R.string.gar_driven_of, formatKmWhole(st.allowedKm)), formatKmWhole(st.drivenKm))
                            Figure(
                                if (over) gs(R.string.gar_over_the_pace_2) else gs(R.string.gar_under_the_pace_2),
                                formatKmWhole(abs(st.aheadKm)),
                                color = if (over) MaterialTheme.apple.orange else MaterialTheme.apple.green,
                            )
                            Figure(gs(R.string.gar_days_left_2), st.daysLeft.toString())
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val bill = LeasePlan.overageBill(st, l)
                    Text(
                        gs(R.string.gar_at_this_pace_youll_finish_at, formatKmWhole(st.projectedKm)) +
                            if (st.projectedOverKm > 0) {
                                gs(R.string.gar_over_about_at_km, formatKmWhole(st.projectedOverKm), formatMoney(bill), formatMoney(l.feePerKm))
                            } else {
                                gs(R.string.gar_inside_the_allowance)
                            } + (LeasePlan.kmPerDayLeft(st)?.let { gs(R.string.gar_to_land_on_it_exactly_km_a, it.roundToInt()) } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            GroupedSection(
                header = gs(R.string.gar_the_lease),
                footer = gs(R.string.gar_counts_this_cars_drives_since_the_lease),
            ) {
                GroupedRow(gs(R.string.gar_starts), value = s?.let(::shortDate) ?: gs(R.string.gar_pick), showChevron = true, onClick = { pickDate(context, s) { start = it } })
                RowDivider(16.dp)
                GroupedRow(gs(R.string.gar_ends), value = e?.let(::shortDate) ?: gs(R.string.gar_pick), showChevron = true, onClick = { pickDate(context, e) { end = it } })
                InputRow(gs(R.string.gar_allowance), yearly, { yearly = it }, "20000", unit = gs(R.string.gar_km_year), number = true)
                InputRow(gs(R.string.gar_fee_over_the_allowance), fee, { fee = it }, "0.15", unit = "$ / km", number = true)
                InputRow(gs(R.string.gar_already_driven_on_the_lease), already, { already = it }, "0", unit = "km", number = true)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrimaryButton(
                    gs(R.string.gar_save),
                    enabled = canSave,
                    onClick = {
                        if (car != null && s != null && e != null && yearlyKm != null) {
                            vm.saveLease(CarLease(car, s, e, yearlyKm, parseNumber(fee) ?: 0.0, parseNumber(already) ?: 0.0))
                        }
                    },
                )
                if (l != null) TintedButton(gs(R.string.gar_remove_lease), color = MaterialTheme.apple.red, onClick = { vm.deleteLease(l.carId) })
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

    GarageList(title = gs(R.string.gar_true_cost), subtitle = gs(R.string.gar_everything_this_car_costs), onBack = onBack) {
        cost?.let { c ->
            item {
                GlassCard {
                    Row {
                        Figure(gs(R.string.gar_per_km), c.perKm?.let { formatMoney(it) } ?: "–", Modifier.weight(1f))
                        Figure(gs(R.string.gar_per_month), formatMoney(c.perMonth), Modifier.weight(1f))
                        Figure(if (c.months == 12) gs(R.string.gar_last_12_months) else gs(R.string.gar_last_mo, c.months), formatMoney(c.total), Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    val parts = listOf(gs(R.string.gar_fuel) to c.fuel, gs(R.string.gar_maintenance) to c.maintenance) + c.byCategory.map { it.key.label to it.value }
                    parts.filter { it.second > 0 }.forEach { (label, value) ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(formatMoney(value), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        gs(R.string.gar_fuel_from_your_fill_ups_maintenance_from, formatKmWhole(c.km)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_add_a_cost), footer = gs(R.string.gar_monthly_costs_repeat_every_month_from_their)) {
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
                InputRow(gs(R.string.gar_amount), amount, { amount = it }, "0.00", unit = "$", number = true)
                InputRow(gs(R.string.gar_note), note, { note = it.take(80) }, gs(R.string.gar_optional))
                GroupedRow(gs(R.string.gar_date), value = shortDate(time), showChevron = true, onClick = { pickDate(context, time) { time = it } })
                RowDivider(16.dp)
                GroupedRow(gs(R.string.gar_every_month), trailing = { AppSwitch(monthly, { monthly = it }) })
            }
        }
        item {
            val value = parseNumber(amount)?.takeIf { it > 0 }
            val car = carId
            PrimaryButton(
                gs(R.string.gar_add),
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
            item { SectionTitle(gs(R.string.gar_costs_entered)) }
            item {
                GroupedSection {
                    expenses.forEachIndexed { i, x ->
                        if (i > 0) RowDivider(16.dp)
                        GroupedRow(
                            ExpenseCategory.of(x.category).label + (x.note?.let { " · $it" } ?: ""),
                            subtitle = (if (x.monthly) gs(R.string.gar_monthly_since) else "") + shortDate(x.time),
                            value = formatMoney(x.amount),
                            trailing = {
                                IconButton(onClick = { vm.deleteExpense(x.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = gs(R.string.gar_delete_cost), tint = MaterialTheme.apple.red)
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

    GarageList(title = gs(R.string.gar_glovebox), subtitle = gs(R.string.gar_the_cars_papers_on_your_phone), onBack = onBack) {
        if (box == null) return@GarageList
        item {
            GroupedSection(header = gs(R.string.gar_insurance)) {
                InputRow(gs(R.string.gar_insurer), insurer, { insurer = it.take(60) }, gs(R.string.gar_optional))
                InputRow(gs(R.string.gar_policy_number), policy, { policy = it.take(40) }, gs(R.string.gar_optional))
                DateRow(gs(R.string.gar_renewal), box.insuranceRenewal, context, { vm.saveGlovebox(box.copy(insuranceRenewal = it)) })
                InputRow(gs(R.string.gar_roadside_assistance_number), roadside, { roadside = it.take(30) }, gs(R.string.gar_optional))
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_expiry_dates), footer = gs(R.string.gar_youre_reminded_30_days_and_7_days)) {
                DateRow(gs(R.string.gar_registration), box.registrationExpiry, context, { vm.saveGlovebox(box.copy(registrationExpiry = it)) })
                RowDivider(16.dp)
                DateRow(gs(R.string.gar_drivers_licence), box.licenceExpiry, context, { vm.saveGlovebox(box.copy(licenceExpiry = it)) })
            }
        }
        item {
            GroupedSection(header = gs(R.string.gar_photos_of_the_papers), footer = gs(R.string.gar_kept_in_the_apps_private_storage_on)) {
                if (box.photoFiles.isNotEmpty()) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        box.photoFiles.forEach { name ->
                            Box {
                                PaperThumb(name, onOpen = { viewing = name })
                                IconButton(onClick = { vm.removeGloveboxPhoto(box, name) }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                    Icon(Icons.Outlined.Delete, contentDescription = gs(R.string.gar_remove_photo), tint = MaterialTheme.apple.red)
                                }
                            }
                        }
                    }
                }
                if (photos.busy) {
                    GroupedRow(gs(R.string.gar_saving_photo))
                } else {
                    GroupedRow(gs(R.string.gar_take_photo), icon = Icons.Rounded.PhotoCamera, iconColor = MaterialTheme.apple.orange, onClick = photos.takePhoto)
                    RowDivider()
                    GroupedRow(gs(R.string.gar_choose_photo), icon = Icons.Rounded.PhotoLibrary, iconColor = MaterialTheme.apple.blue, onClick = photos.choosePhoto)
                }
            }
        }
    }
    viewing?.let { ReceiptViewer(it, onClose = { viewing = null }) }
}

@Composable
private fun DateRow(label: String, date: Long?, context: Context, onPick: (Long) -> Unit) {
    GroupedRow(label, value = date?.let(::shortDate) ?: gs(R.string.gar_not_set), showChevron = true, onClick = { pickDate(context, date, onPick) })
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
        image?.let { Image(it, contentDescription = gs(R.string.gar_photo_of_a_paper), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
