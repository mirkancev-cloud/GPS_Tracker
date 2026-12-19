package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.dannylombardo.gpstracker.garage.ReviewPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.Recap
import com.dannylombardo.gpstracker.ui.formatConsumption
import com.dannylombardo.gpstracker.ui.formatMoney
import com.dannylombardo.gpstracker.ui.formatSpeed
import com.dannylombardo.gpstracker.ui.theme.tabular
import kotlinx.coroutines.launch
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private class Story(val colors: List<Color>, val content: @Composable () -> Unit)

/** A month or year of driving as swipeable story cards, tap left or right to move. */
@Composable
internal fun WrappedScreen(vm: GarageViewModel, period: Recap.Period, onBack: () -> Unit) {
    val flow = remember(period) { vm.recap(period) }
    val recap by flow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val r = recap
    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0E))) {
        if (r == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            return@Box
        }
        val stories = remember(r) { stories(r) }
        val pager = rememberPagerState { stories.size }
        val scope = rememberCoroutineScope()
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            val story = stories[index]
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(story.colors))
                    .pointerInput(index) {
                        detectTapGestures { offset ->
                            scope.launch {
                                if (offset.x < size.width / 3) {
                                    pager.animateScrollToPage((index - 1).coerceAtLeast(0))
                                } else {
                                    pager.animateScrollToPage((index + 1).coerceAtMost(stories.size - 1))
                                }
                            }
                        }
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 90.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                story.content()
            }
        }
        // Story progress bars, close and share along the top.
        Column(Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(stories.size) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (i <= pager.currentPage) 0.95f else 0.3f)),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    gs(R.string.gar_wrapped, period.title),
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                RoundButton(Icons.Rounded.IosShare, gs(R.string.gar_share)) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(r))
                    context.startActivity(Intent.createChooser(send, gs(R.string.gar_share_your_recap)))
                }
                Spacer(Modifier.width(8.dp))
                RoundButton(Icons.Rounded.Close, gs(R.string.gar_close)) {
                    // Finishing a recap is a good moment to ask for a rating.
                    if (pager.currentPage == stories.lastIndex) ReviewPrompt.ask(context)
                    onBack()
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.25f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

private fun km(meters: Double) = String.format(Locale.getDefault(), "%,.0f", com.dannylombardo.gpstracker.data.Units.distance(meters))

private fun hours(millis: Long): String {
    val h = millis / 3_600_000.0
    return if (h >= 10) String.format(Locale.getDefault(), "%.0f", h) else String.format(Locale.getDefault(), "%.1f", h)
}

private fun shareText(r: Recap): String = buildString {
    append(gs(R.string.gar_my_behind_the_wheel_over_drives, r.period.phrase, km(r.distanceMeters), com.dannylombardo.gpstracker.data.Units.distanceUnit(), r.driveCount))
    append(gs(R.string.gar_hours_of_seat_time, hours(r.drivingMillis)))
    r.topSpeed?.let { append(gs(R.string.gar_top_speed_2, formatSpeed(it))) }
    r.averageScore?.let { append(gs(R.string.gar_driving_score_100, it)) }
    append(".")
}

private fun stories(r: Recap): List<Story> {
    val isYear = r.period is Recap.Period.Year
    val list = mutableListOf<Story>()
    list += Story(GarageColors.racing) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(gs(R.string.gar_your, r.period.phrase))
            Huge(gs(R.string.gar_wrapped_2))
            Body(if (r.driveCount == 0) gs(R.string.gar_no_drives_this_time_next_ones_yours) else gs(R.string.gar_buckle_up_heres_how_your_on_the, if (isYear) gs(R.string.gar_period_year) else gs(R.string.gar_period_month)))
        }
    }
    if (r.driveCount == 0) return list
    list += Story(GarageColors.night) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(gs(R.string.gar_you_drove))
            CountUp(com.dannylombardo.gpstracker.data.Units.distance(r.distanceMeters), suffix = " " + com.dannylombardo.gpstracker.data.Units.distanceUnit())
            val laps = r.earthLaps
            Body(
                if (laps >= 1) String.format(Locale.getDefault(), gs(R.string.gar_thats_times_around_the_earth), laps)
                else gs(R.string.gar_thats_of_the_way_around_the_earth, (laps * 100).roundToInt().coerceAtLeast(1)),
            )
            r.changeVsPrevious?.let {
                val pct = (it * 100).roundToInt()
                Body(
                    when {
                        pct > 0 -> gs(R.string.gar_more_than_the_before, pct, if (isYear) gs(R.string.gar_period_year_before) else gs(R.string.gar_period_month_before))
                        pct < 0 -> gs(R.string.gar_less_than_the_before, -pct, if (isYear) gs(R.string.gar_period_year_before) else gs(R.string.gar_period_month_before))
                        else -> gs(R.string.gar_exactly_the_same_as_before_consistent)
                    },
                )
            }
        }
    }
    list += Story(GarageColors.ocean) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Kicker(gs(R.string.gar_seat_time))
            Huge("${hours(r.drivingMillis)} h")
            Body(gs(R.string.gar_across_drives_on_different_days, r.driveCount, r.activeDays))
            r.averageSpeed?.let { Body(gs(R.string.gar_averaging_stops_and_all, formatSpeed(it))) }
            Buckets(r.buckets, if (isYear) gs(R.string.gar_jan) to gs(R.string.gar_dec) else gs(R.string.gar_1st) to gs(R.string.gar_th, r.buckets.size))
        }
    }
    if (r.topSpeed != null || r.longestDriveMeters != null) {
        list += Story(GarageColors.sunset) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                r.topSpeed?.let {
                    Kicker(gs(R.string.gar_top_speed))
                    Huge(formatSpeed(it))
                    r.topSpeedTime?.let { t -> Body(gs(R.string.gar_set_on, shortDate(t))) }
                    Spacer(Modifier.height(18.dp))
                }
                r.longestDriveMeters?.let {
                    Kicker(gs(R.string.gar_longest_drive))
                    Big("${km(it)} ${com.dannylombardo.gpstracker.data.Units.distanceUnit()}")
                    r.longestDriveTime?.let { t -> Body(gs(R.string.gar_on_road_trip_energy, shortDate(t))) }
                }
            }
        }
    }
    list += Story(GarageColors.night) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kicker(gs(R.string.gar_your_habits))
            r.busiestDay?.let { Big("${it.getDisplayName(TextStyle.FULL, Locale.getDefault())}s") }
            Body(gs(R.string.gar_were_your_biggest_driving_day))
            r.favouriteHour?.let { Body(gs(R.string.gar_you_hit_the_road_most_around_00, it)) }
            if (r.nightDrives > 0) Body(gq(R.plurals.gar_drives_after_dark_night_rider, r.nightDrives, r.nightDrives))
            r.topPlace?.let { Body(gs(R.string.gar_favourite_spot_that_isnt_home_or_work, it)) }
        }
    }
    if (r.fillUps > 0) {
        list += Story(GarageColors.gold) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(gs(R.string.gar_at_the_pump))
                Huge(formatMoney(r.moneySpent))
                Body(String.format(Locale.getDefault(), gs(R.string.gar_over_fill_ups), com.dannylombardo.gpstracker.data.Units.volume(r.litres), com.dannylombardo.gpstracker.data.Units.volumeName().lowercase(), r.fillUps))
                r.litresPer100Km?.let { Body(gs(R.string.gar_averaging, formatConsumption(it))) }
            }
        }
    }
    r.averageScore?.let { score ->
        list += Story(GarageColors.live) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Kicker(gs(R.string.gar_driving_score))
                CountUp(score.toDouble(), suffix = "/100", decimals = 0)
                Body(
                    when {
                        score >= 90 -> gs(R.string.gar_silky_smooth_your_passengers_thank_you)
                        score >= 75 -> gs(R.string.gar_solid_and_smooth_with_the_odd_spirited)
                        else -> gs(R.string.gar_plenty_of_spirit_easing_off_earlier_would)
                    },
                )
                Body(gq(R.plurals.gar_hard_brakes_in_total, r.hardBrakes, r.hardBrakes))
            }
        }
    }
    list += Story(GarageColors.carbon) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Kicker(gs(R.string.gar_in_one_look, r.period.title))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Stat(com.dannylombardo.gpstracker.data.Units.distanceUnit(), km(r.distanceMeters))
                Stat(gs(R.string.gar_drives), r.driveCount.toString())
                Stat(gs(R.string.gar_hours), hours(r.drivingMillis))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                r.topSpeed?.let { Stat(gs(R.string.gar_top_2), formatSpeed(it)) }
                if (r.fillUps > 0) Stat(gs(R.string.gar_on_fuel), formatMoney(r.moneySpent))
                r.averageScore?.let { Stat(gs(R.string.gar_score), it.toString()) }
            }
            Body(gs(R.string.gar_tap_share_to_show_it_off))
        }
    }
    return list
}

@Composable
private fun Kicker(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.sp, fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.8f))

@Composable
private fun Huge(text: String) =
    Text(text, style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 66.sp).tabular(), color = Color.White)

@Composable
private fun Big(text: String) = Text(text, style = MaterialTheme.typography.displaySmall.tabular(), color = Color.White)

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.92f))

@Composable
private fun Stat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineSmall.tabular(), color = Color.White)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun CountUp(target: Double, suffix: String, decimals: Int = 0) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(target) { shown.animateTo(target.toFloat(), tween(1_400, easing = FastOutSlowInEasing)) }
    Huge(String.format(Locale.getDefault(), "%,.${decimals}f", shown.value) + suffix)
}

@Composable
private fun Buckets(values: List<Double>, labels: Pair<String, String>) {
    Column {
        Canvas(Modifier.fillMaxWidth().height(90.dp)) {
            val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1.0
            val gap = size.width / values.size * 0.25f
            val w = size.width / values.size - gap
            values.forEachIndexed { i, v ->
                val h = (v / max * size.height).toFloat().coerceAtLeast(if (v > 0) 4f else 2f)
                drawRoundRect(
                    Color.White.copy(alpha = if (v > 0) 0.9f else 0.25f),
                    Offset(i * (w + gap), size.height - h),
                    Size(w, h),
                    CornerRadius(w / 3, w / 3),
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(labels.first, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
            Text(labels.second, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }
    }
}
