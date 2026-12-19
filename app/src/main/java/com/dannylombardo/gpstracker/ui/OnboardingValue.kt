package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.R
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.OnboardingDemo
import com.dannylombardo.gpstracker.ui.theme.apple
import com.dannylombardo.gpstracker.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/*
 * The onboarding screens that come before and around the permission prompts: a sample
 * of what the app does, playing by itself, and then one plain-words screen per permission.
 */

@Composable
private fun Header(icon: ImageVector, title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBadge(icon, container = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer, size = 64.dp)
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A made-up drive that logs itself on a loop, then its fuel cost and the Garage, before anything is asked for. */
@Composable
internal fun ValuePreviewStep() {
    val loop = rememberInfiniteTransition(label = "demo")
    val progress by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(8_000, easing = LinearEasing), RepeatMode.Restart), label = "progress")
    val frame = OnboardingDemo.at(progress)
    val money = NumberFormat.getCurrencyInstance()
    Header(
        Icons.Rounded.PlayCircle,
        txt(R.string.app_onb_preview_title),
        txt(R.string.app_onb_preview_body),
    )
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (frame.done) txt(R.string.app_onb_saved) else txt(R.string.app_onb_recording),
                style = MaterialTheme.typography.titleMedium,
                color = if (frame.done) MaterialTheme.apple.green else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (frame.done) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.apple.green, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        val line = MaterialTheme.colorScheme.primary
        val track = MaterialTheme.apple.fill
        // A winding route that draws itself as the kilometres count up.
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val path = Path().apply {
                moveTo(size.width * 0.04f, size.height * 0.8f)
                cubicTo(size.width * 0.25f, size.height * 0.1f, size.width * 0.35f, size.height * 1.0f, size.width * 0.55f, size.height * 0.5f)
                cubicTo(size.width * 0.7f, size.height * 0.1f, size.width * 0.85f, size.height * 0.9f, size.width * 0.96f, size.height * 0.25f)
            }
            drawPath(path, track, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            val measure = PathMeasure().apply { setPath(path, false) }
            val drawn = Path()
            val share = (frame.km / OnboardingDemo.TOTAL_KM).toFloat()
            measure.getSegment(0f, measure.length * share, drawn, true)
            drawPath(drawn, line, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            val tip = measure.getPosition(measure.length * share)
            drawCircle(line, 7.dp.toPx(), Offset(tip.x, tip.y))
        }
        Spacer(Modifier.height(10.dp))
        Row {
            DemoFigure(String.format(Locale.getDefault(), "%.1f km", frame.km), txt(R.string.app_distance), Modifier.weight(1f))
            DemoFigure(txt(R.string.app_minutes, frame.minutes), txt(R.string.app_time), Modifier.weight(1f))
            DemoFigure(if (frame.done) "68 km/h" else "${frame.speedKmh} km/h", if (frame.done) txt(R.string.app_top_speed) else txt(R.string.app_speed), Modifier.weight(1f))
        }
    }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.LocalGasStation, MaterialTheme.apple.orange.copy(alpha = 0.16f), MaterialTheme.apple.orange)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(txt(R.string.app_onb_fuel_so_far, money.format(frame.fuelCost)), style = MaterialTheme.typography.titleMedium.tabular())
                Text(txt(R.string.app_onb_fuel_from), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Build, MaterialTheme.apple.blue.copy(alpha = 0.16f), MaterialTheme.apple.blue)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    txt(R.string.app_onb_oil_in, String.format(Locale.getDefault(), "%,.0f", 1_240 - frame.km)),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                )
                Text(txt(R.string.app_onb_garage_counts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Text(
        txt(R.string.app_onb_next),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DemoFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium.tabular(), maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One permission, on its own screen, in plain words: what it does for you, what it doesn't do, and the Allow button. */
@Composable
internal fun SinglePermissionStep(step: OnboardingDemo.Step, permissions: PermissionState, onChanged: () -> Unit) {
    val requestMany = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onChanged() }
    val requestOne = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    when (step) {
        OnboardingDemo.Step.LOCATION -> PermissionPage(
            icon = Icons.Rounded.LocationOn,
            title = txt(R.string.app_perm_location),
            body = txt(R.string.app_perm_location_body),
            points = listOf(
                txt(R.string.app_perm_location_p1),
                txt(R.string.app_perm_location_p2),
            ),
            granted = permissions.location,
            onAllow = { requestMany.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
        )
        OnboardingDemo.Step.ACTIVITY -> PermissionPage(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            title = txt(R.string.app_perm_activity),
            body = txt(R.string.app_perm_activity_body),
            points = listOf(
                txt(R.string.app_perm_activity_p1),
                txt(R.string.app_perm_activity_p2),
            ),
            granted = permissions.activityRecognition,
            onAllow = {
                val wanted = buildList {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                requestMany.launch(wanted.toTypedArray())
            },
        )
        else -> PermissionPage(
            icon = Icons.Rounded.MyLocation,
            title = txt(R.string.app_perm_background),
            body = txt(R.string.app_perm_background_body),
            points = listOf(
                if (permissions.location) txt(R.string.app_perm_background_pick) else txt(R.string.app_perm_background_first),
                txt(R.string.app_perm_background_p2),
            ),
            granted = permissions.backgroundLocation,
            enabled = permissions.location,
            onAllow = { requestOne.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) },
        )
    }
}

@Composable
private fun PermissionPage(icon: ImageVector, title: String, body: String, points: List<String>, granted: Boolean, onAllow: () -> Unit, enabled: Boolean = true) {
    Header(icon, title, body)
    GroupedSection {
        points.forEachIndexed { i, point ->
            if (i > 0) RowDivider(16.dp)
            GroupedRow(point)
        }
    }
    if (granted) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.apple.green)
            Spacer(Modifier.width(10.dp))
            Text(txt(R.string.app_allowed), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.apple.green)
        }
    } else {
        PrimaryButton(txt(R.string.app_allow_what, title), onClick = onAllow, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp))
        Text(
            txt(R.string.app_perm_later),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
