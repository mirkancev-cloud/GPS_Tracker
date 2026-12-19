package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import com.dannylombardo.gpstracker.pro.Pro
import com.dannylombardo.gpstracker.pro.ProFeature
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Garage
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.vector.ImageVector
import com.dannylombardo.gpstracker.ui.theme.apple
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.data.Car
import com.dannylombardo.gpstracker.data.CarStats
import com.dannylombardo.gpstracker.ui.theme.HeroColors

/**
 * The chips under a screen's title: all cars together, or one car on its own.
 * With a single car there's nothing to switch, so it just offers to add another.
 */
@Composable
internal fun CarFilterRow(
    cars: List<Car>,
    viewedCarId: Long?,
    onSelect: (Long?) -> Unit,
    onManage: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (cars.size > 1) {
            Capsule(stringResource(R.string.fuel_cars_all), selected = viewedCarId == null, onClick = { onSelect(null) })
            cars.forEach { car ->
                Capsule(car.name, selected = viewedCarId == car.id, onClick = { onSelect(car.id) })
            }
            Capsule(stringResource(R.string.fuel_cars), selected = false, onClick = onManage, icon = Icons.Rounded.Garage)
        } else {
            cars.firstOrNull()?.let { car -> Capsule(car.name, selected = true, onClick = onManage, icon = Icons.Rounded.DirectionsCar) }
            Capsule(stringResource(R.string.fuel_cars_add), selected = false, onClick = onManage, icon = Icons.Rounded.Add)
        }
    }
}

/** A Material filter chip: filled with the accent when picked, outlined when not. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun Capsule(text: String, selected: Boolean, onClick: () -> Unit, icon: ImageVector? = null) {
    androidx.compose.material3.FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        shape = CircleShape,
        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

/** A row of chips to pick one car, e.g. which car a fill-up or drive belongs to. */
@Composable
internal fun CarChoiceChips(cars: List<Car>, selectedId: Long?, onSelect: (Long) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cars.forEach { car ->
            Capsule(
                car.name,
                selected = car.id == selectedId,
                onClick = { onSelect(car.id) },
                icon = if (car.id == selectedId) Icons.Rounded.Check else Icons.Rounded.DirectionsCar,
            )
        }
    }
}

/** The car's name with a drop-down to switch it, for picking the car new drives go to. */
@Composable
internal fun ActiveCarPicker(
    label: String,
    cars: List<Car>,
    active: Car?,
    onPick: (Long) -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Icon(Icons.Rounded.DirectionsCar, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("$label ${active?.name.orEmpty()}", color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.fuel_cars_change), tint = color, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            cars.forEach { car ->
                DropdownMenuItem(
                    text = { Text(car.name) },
                    leadingIcon = {
                        if (car.id == active?.id) Icon(Icons.Rounded.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
                    },
                    onClick = {
                        open = false
                        onPick(car.id)
                    },
                )
            }
        }
    }
}

/** Every car with its all-time numbers; add, rename, delete, and pick the one new drives go to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CarsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val overviews by viewModel.carOverviews.collectAsStateWithLifecycle()
    val activeCar by viewModel.activeCar.collectAsStateWithLifecycle()
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    // The free plan's car limit; never reached while Pro's master switch is off.
    val proContext = androidx.compose.ui.platform.LocalContext.current
    var paywall by remember { mutableStateOf(false) }
    if (paywall) ProScreen(ProFeature.MORE_CARS, onClose = { paywall = false })
    var renaming by remember { mutableStateOf<Car?>(null) }
    var deleting by remember { mutableStateOf<Car?>(null) }
    val listState = rememberLazyListState()
    val scrolled by listState.scrolledState()

    PageScaffold(title = stringResource(R.string.fuel_cars_title), scrolled = scrolled, onBack = onBack) { padding ->
        val (allTotals, perCar) = overviews ?: return@PageScaffold
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { AllCarsCard(allTotals, carCount = perCar.size) }
            item { SectionTitle(stringResource(R.string.fuel_cars)) }
            items(perCar, key = { "car-${it.car.id}" }) { overview ->
                CarCard(
                    overview = overview,
                    isActive = overview.car.id == activeCar?.id,
                    canDelete = perCar.size > 1,
                    onMakeActive = { viewModel.setActiveCar(overview.car.id) },
                    onRename = { renaming = overview.car },
                    onDelete = { deleting = overview.car },
                )
            }
            item {
                TintedButton(stringResource(R.string.fuel_cars_add), onClick = { if (Pro.entitlement(proContext).canAddCar(perCar.size)) adding = true else paywall = true }, icon = Icons.Rounded.Add, modifier = Modifier.fillMaxWidth())
            }
            item {
                Text(
                    stringResource(R.string.fuel_cars_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }

    if (adding) {
        CarNameDialog(
            title = stringResource(R.string.fuel_cars_add),
            initial = "",
            onSave = {
                adding = false
                viewModel.addCar(it)
            },
            onDismiss = { adding = false },
        )
    }
    renaming?.let { car ->
        CarNameDialog(
            title = stringResource(R.string.fuel_cars_rename_title),
            initial = car.name,
            onSave = {
                renaming = null
                viewModel.renameCar(car.id, it)
            },
            onDismiss = { renaming = null },
        )
    }
    deleting?.let { car ->
        DeleteCarDialog(
            car = car,
            others = cars.filter { it.id != car.id },
            onDelete = { moveTo ->
                deleting = null
                viewModel.deleteCar(car.id, moveTo)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun AllCarsCard(totals: CarStats.Totals, carCount: Int) {
    val onHero = HeroColors.content
    HeroCard(HeroColors.drive, watermark = Icons.Rounded.Garage) {
        run {
            Text(
                if (carCount == 1) stringResource(R.string.fuel_cars_all_time) else stringResource(R.string.fuel_cars_all_cars_all_time, carCount),
                style = MaterialTheme.typography.titleMedium,
                color = onHero,
            )
            BigNumber(kmNumber(totals.distanceMeters), distanceUnit(), color = onHero, style = MaterialTheme.typography.displayMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroStat(stringResource(R.string.fuel_cars_drives), totals.driveCount.toString(), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.fuel_spent_on_fuel), formatMoney(totals.moneySpent), onHero, Modifier.weight(1f))
                HeroStat(stringResource(R.string.fuel_litres), formatLitres(totals.litres), onHero, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CarCard(
    overview: CarOverview,
    isActive: Boolean,
    canDelete: Boolean,
    onMakeActive: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    GlassCard(contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(
                    rememberVehicleType(overview.car.id).icon,
                    container = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.apple.fill,
                    content = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        overview.car.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isActive) {
                        Pill(stringResource(R.string.fuel_cars_new_drives), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.fuel_cars_more, overview.car.name))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.fuel_rename)) },
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            onClick = {
                                menu = false
                                onRename()
                            },
                        )
                        // Car, motorcycle, snowmobile or ATV: changes the icon and the upkeep list.
                        VehicleTypeMenuItems(overview.car.id, onPicked = { menu = false })
                        if (canDelete) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.fuel_delete_short)) },
                                leadingIcon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
                                onClick = {
                                    menu = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(end = 12.dp)) {
                CarFigure(stringResource(R.string.fuel_cars_driven), formatKm(overview.totals.distanceMeters), Modifier.weight(1f))
                CarFigure(stringResource(R.string.fuel_cars_drives), overview.totals.driveCount.toString(), Modifier.weight(1f))
                CarFigure(stringResource(R.string.fuel_cars_economy), overview.litresPer100Km?.let(::formatConsumption) ?: "–", Modifier.weight(1.3f))
                CarFigure(stringResource(R.string.fuel_title), formatMoney(overview.totals.moneySpent), Modifier.weight(1f))
            }
            if (!isActive) {
                TintedButton(stringResource(R.string.fuel_cars_use_for_new), onClick = onMakeActive, modifier = Modifier.padding(end = 12.dp).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CarFigure(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CarNameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.DirectionsCar, contentDescription = null) },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.fuel_name)) },
                placeholder = { Text(stringResource(R.string.fuel_cars_name_hint)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name) }) { Text(stringResource(R.string.fuel_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.fuel_cancel)) } },
    )
}

/** Deleting a car asks where its drives and fill-ups go: another car, or the bin. */
@Composable
private fun DeleteCarDialog(car: Car, others: List<Car>, onDelete: (Long?) -> Unit, onDismiss: () -> Unit) {
    // Null means delete them along with the car.
    var moveTo by remember { mutableStateOf(others.firstOrNull()?.id) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Delete, contentDescription = null) },
        title = { Text(stringResource(R.string.fuel_cars_delete_title, car.name)) },
        text = {
            Column(Modifier.selectableGroup()) {
                Text(stringResource(R.string.fuel_cars_delete_question), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                others.forEach { other ->
                    ChoiceRow(stringResource(R.string.fuel_cars_delete_move, other.name), selected = moveTo == other.id, onClick = { moveTo = other.id })
                }
                ChoiceRow(stringResource(R.string.fuel_cars_delete_all), selected = moveTo == null, onClick = { moveTo = null })
            }
        },
        confirmButton = {
            TextButton(onClick = { onDelete(moveTo) }) { Text(stringResource(R.string.fuel_cars_delete), color = MaterialTheme.apple.red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.fuel_cancel)) } },
    )
}

@Composable
private fun ChoiceRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The car switch for a page's top bar: the car you're looking at (or stringResource(R.string.fuel_cars_all)) with a
 * drop-down to pick another, add one or manage them. Replaces the row of chips that used
 * to sit under every title.
 */
@Composable
internal fun CarMenuButton(viewModel: MainViewModel) {
    val cars by viewModel.cars.collectAsStateWithLifecycle()
    val viewedCarId by viewModel.viewedCarId.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val label = when {
        cars.size > 1 && viewedCarId == null -> stringResource(R.string.fuel_cars_all)
        else -> cars.firstOrNull { it.id == viewedCarId }?.name ?: cars.firstOrNull()?.name ?: stringResource(R.string.fuel_car)
    }
    Box {
        androidx.compose.material3.Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .padding(end = 4.dp)
                .height(36.dp)
                .widthIn(max = 150.dp),
        ) {
            Row(
                Modifier.padding(start = 12.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = stringResource(R.string.fuel_cars_change), modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val pick: (Long?) -> Unit = { id ->
                open = false
                haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                viewModel.viewCar(id)
            }
            if (cars.size > 1) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fuel_cars_all)) },
                    leadingIcon = { CheckOrSpace(viewedCarId == null) },
                    onClick = { pick(null) },
                )
                cars.forEach { car ->
                    DropdownMenuItem(
                        text = { Text(car.name) },
                        leadingIcon = { CheckOrSpace(viewedCarId == car.id) },
                        onClick = { pick(car.id) },
                    )
                }
                androidx.compose.material3.HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fuel_cars_manage)) },
                    leadingIcon = { Icon(Icons.Rounded.Garage, contentDescription = null) },
                    onClick = {
                        open = false
                        viewModel.openCars()
                    },
                )
            } else {
                cars.firstOrNull()?.let { car ->
                    DropdownMenuItem(
                        text = { Text(car.name) },
                        leadingIcon = { CheckOrSpace(true) },
                        onClick = { open = false },
                    )
                    androidx.compose.material3.HorizontalDivider()
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fuel_cars_add_another)) },
                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    onClick = {
                        open = false
                        viewModel.openCars()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.fuel_cars_rename_or_edit)) },
                    leadingIcon = { Icon(Icons.Rounded.Garage, contentDescription = null) },
                    onClick = {
                        open = false
                        viewModel.openCars()
                    },
                )
            }
        }
    }
}

@Composable
private fun CheckOrSpace(checked: Boolean) {
    if (checked) Icon(Icons.Rounded.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
}
