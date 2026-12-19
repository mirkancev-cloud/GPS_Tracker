package com.dannylombardo.gpstracker.ui

import com.dannylombardo.gpstracker.R
import androidx.compose.ui.res.stringResource
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dannylombardo.gpstracker.garage.Parking
import com.dannylombardo.gpstracker.ui.garage.IconTile
import com.dannylombardo.gpstracker.ui.theme.LocalDarkTheme
import com.dannylombardo.gpstracker.ui.theme.apple

/**
 * "Parked here": where the latest drive ended, on the same map as a drive's page with its
 * red end dot, when it ended, and a button for walking directions back in Google Maps.
 * The map is a still preview; tapping it opens the drive the spot came from.
 */
@Composable
internal fun ParkedCard(spot: Parking.Spot, onOpenDrive: () -> Unit) {
    val context = LocalContext.current
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.LocalParking, MaterialTheme.apple.blue)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.drv_parked_here), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.drv_parked_drive_ended, DateUtils.getRelativeDateTimeString(
                            context,
                            spot.endedAt,
                            DateUtils.MINUTE_IN_MILLIS,
                            DateUtils.WEEK_IN_MILLIS,
                            0,
                        ).toString()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.apple.fill),
        ) {
            RouteMap(
                // A one-point "route": just the drive's end dot, framed at street level.
                points = listOf(LatLon(spot.latitude, spot.longitude)),
                routeColor = MaterialTheme.colorScheme.primary,
                dark = LocalDarkTheme.current,
                modifier = Modifier.fillMaxSize(),
            )
            // Keeps the preview still while the Garage scrolls.
            Box(Modifier.matchParentSize().clickable(onClick = onOpenDrive))
            MapAttribution(Modifier.align(Alignment.BottomStart))
        }
        Spacer(Modifier.height(12.dp))
        TintedButton(
            stringResource(R.string.drv_directions),
            icon = Icons.Rounded.Directions,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val url = Parking.directionsUrl(spot.latitude, spot.longitude)
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, context.getString(R.string.drv_no_maps_app), Toast.LENGTH_SHORT).show()
                }
            },
        )
        // A reminder to move the car before snow removal, with the time typed off the signs.
        SnowRemovalRow(spot, Modifier.padding(top = 8.dp))
    }
}
