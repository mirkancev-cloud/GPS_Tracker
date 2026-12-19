package com.dannylombardo.gpstracker.ui

import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.data.RouteSmoother
import com.dannylombardo.gpstracker.data.Trip
import com.dannylombardo.gpstracker.garage.GarageRepository
import com.dannylombardo.gpstracker.share.DriveCard
import com.dannylombardo.gpstracker.share.DriveSharing
import com.dannylombardo.gpstracker.share.ShareRoute
import com.dannylombardo.gpstracker.trips.Polyline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The top bar's share button on a drive's page: makes a picture of the drive (its route
 * line with the ends cut off, distance, time, score and date, no places) and opens the
 * share sheet with it.
 */
@Composable
internal fun ShareDriveButton(trip: Trip, viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    var busy by remember { mutableStateOf(false) }
    GlassIconButton(
        Icons.Rounded.Share,
        contentDescription = stringResource(R.string.drv_share_as_picture),
        enabled = !busy,
        onClick = {
            busy = true
            scope.launch {
                try {
                    val route = if (trip.isManual) {
                        trip.plannedRoute?.let(Polyline::decode).orEmpty()
                    } else {
                        withContext(Dispatchers.Default) {
                            RouteSmoother.smooth(viewModel.routePoints(trip.id)).map { LatLon(it.latitude, it.longitude) }
                        }
                    }
                    val score = GarageRepository.get(context).insights.first().firstOrNull { it.tripId == trip.id }?.score
                    val content = DriveCard.Content(
                        date = formatDayAndDate(trip.startTime) + ", " + localDateOf(trip.startTime).year,
                        distance = formatKm(trip.distanceMeters),
                        duration = formatDuration((trip.endTime ?: trip.startTime) - trip.startTime),
                        score = score,
                        route = withContext(Dispatchers.Default) { ShareRoute.trimEnds(route) },
                    )
                    val share = withContext(Dispatchers.IO) {
                        val bitmap = DriveCard.render(content, accent, context.getString(R.string.app_name))
                        DriveSharing.prepare(context, bitmap, "driven-drive-${trip.id}.png").also { bitmap.recycle() }
                    }
                    context.startActivity(share)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, context.getString(R.string.drv_no_app_share_pictures), Toast.LENGTH_SHORT).show()
                } finally {
                    busy = false
                }
            }
        },
    )
}
