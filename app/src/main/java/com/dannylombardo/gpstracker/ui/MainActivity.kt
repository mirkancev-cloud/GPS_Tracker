package com.dannylombardo.gpstracker.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dannylombardo.gpstracker.garage.GarageIntents
import com.dannylombardo.gpstracker.tracking.FuelPrompt
import com.dannylombardo.gpstracker.ui.garage.GarageViewModel
import com.dannylombardo.gpstracker.racing.RacingService
import com.dannylombardo.gpstracker.ui.racing.RacingViewModel
import com.dannylombardo.gpstracker.ui.theme.AppTheme
import com.dannylombardo.gpstracker.ui.theme.LocalDarkTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val garageViewModel: GarageViewModel by viewModels()
    private val racingViewModel: RacingViewModel by viewModels()

    /** Below Android 13 the app applies its own language choice to each screen. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.dannylombardo.gpstracker.AppLanguage.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.dannylombardo.gpstracker.AppText.attach(this)
        enableEdgeToEdge()
        // On recreation (e.g. rotation) the view model still has any open fill-up form or drive.
        if (savedInstanceState == null) handle(intent)
        // Long-press shortcuts on the app icon; republished so they follow the picked icon,
        // and again when the language changes (the screen is rebuilt for that, not started anew).
        val language = resources.configuration.locales[0].toLanguageTag()
        if (savedInstanceState == null || language != shortcutsLanguage) {
            AppShortcuts.publish(this)
            // Notification channels keep the name they were created with, so rename them too.
            if (shortcutsLanguage != null && language != shortcutsLanguage) (application as? com.dannylombardo.gpstracker.GpsTrackerApp)?.nameChannels()
            shortcutsLanguage = language
        }
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val wallpaperColors by viewModel.wallpaperColors.collectAsStateWithLifecycle()
            val appearance by viewModel.appearance.collectAsStateWithLifecycle()
            AppTheme(themeMode, wallpaperColors, appearance) {
                // Status and navigation bar icons follow the app's theme, which can differ from the phone's.
                val dark = LocalDarkTheme.current
                DisposableEffect(dark) {
                    val style = if (dark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose { }
                }
                AppRoot(viewModel, garageViewModel, racingViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** Opens the fill-up form or a drive's page when we were launched from one of our notifications, the tile or a shortcut. */
    private fun handle(intent: Intent?) {
        if (intent == null || (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return
        FuelPrompt.draftFrom(intent)?.let(viewModel::openFuelUp)
        intent.getLongExtra(EXTRA_OPEN_TRIP_ID, -1).takeIf { it >= 0 }?.let(viewModel::openTrip)
        garageViewModel.handleOpen(intent.getStringExtra(GarageIntents.EXTRA_OPEN))
        racingViewModel.handleOpen(intent.getBooleanExtra(RacingService.EXTRA_OPEN_RACING, false))
        // The Quick Settings tile and the app icon's shortcuts.
        AppShortcuts.handle(this, intent, viewModel)
    }

    companion object {
        private const val EXTRA_OPEN_TRIP_ID = "openTripId"

        /** The language the icon's shortcuts were last published in. */
        private var shortcutsLanguage: String? = null

        /** Opens the app on a drive's page. */
        fun openTripIntent(context: Context, tripId: Long): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_TRIP_ID, tripId)
    }
}
