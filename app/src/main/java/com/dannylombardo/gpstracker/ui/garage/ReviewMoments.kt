package com.dannylombardo.gpstracker.ui.garage

import com.dannylombardo.gpstracker.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.dannylombardo.gpstracker.garage.Records
import com.dannylombardo.gpstracker.garage.ReviewPrompt

/**
 * On the Hall of fame: a longer longest drive, a bigger day or a better score than last time
 * it was open is a happy moment worth a rating ask. Top speed is left out on purpose.
 */
@Composable
internal fun ReviewOnNewRecord(bests: Records.Bests?) {
    val context = LocalContext.current
    LaunchedEffect(bests) {
        if (bests == null) return@LaunchedEffect
        val beaten = listOf(
            ReviewPrompt.noteBest(context, "longest_drive", bests.longestDrive?.value),
            ReviewPrompt.noteBest(context, "most_km_in_a_day", bests.mostKmInADay?.value),
            ReviewPrompt.noteBest(context, gs(R.string.gar_score), bests.bestScore?.value?.toDouble()),
        )
        if (beaten.any { it }) ReviewPrompt.ask(context)
    }
}

/** On the Fuel tab: the first time a real L/100km appears is a happy moment. */
@Composable
internal fun ReviewOnFirstEconomy(hasEconomy: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(hasEconomy) {
        if (ReviewPrompt.noteEconomy(context, hasEconomy)) ReviewPrompt.ask(context)
    }
}
