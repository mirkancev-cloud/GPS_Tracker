package com.dannylombardo.gpstracker

import android.app.Application
import android.content.res.Configuration
import android.os.LocaleList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

/**
 * The language pick on Android 10 to 12, where the phone has no per-app language and the app
 * applies it itself. The test phone speaks English throughout; only the pick changes.
 */
@RunWith(RobolectricTestRunner::class)
class AppLanguageOlderPhonesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val jvmLocale = Locale.getDefault()

    @Before
    fun asOnAndroid12() {
        AppLanguage.appliesItself = true
    }

    @After
    fun backToNormal() {
        pick(null)
        AppLanguage.applyToApp(app)
        AppLanguage.appliesItself = false
        AppText.detach()
        Locale.setDefault(jvmLocale)
    }

    private fun pick(tag: String?) {
        app.getSharedPreferences("language", 0).edit().putString("app_language", tag).commit()
    }

    private fun fuelTab(context: android.content.Context) = context.getString(R.string.app_tab_fuel)

    @Test
    fun aScreenIsBuiltInThePickedLanguage() {
        pick("fr-CA")
        assertEquals("Essence", fuelTab(AppLanguage.localized(app)))
        assertEquals("fr-CA", Locale.getDefault().toLanguageTag())
        assertEquals("12,1", String.format(Locale.getDefault(), "%.1f", 12.1))

        pick("en-CA")
        assertEquals("Fuel", fuelTab(AppLanguage.localized(app)))
        assertEquals("12.1", String.format(Locale.getDefault(), "%.1f", 12.1))
    }

    @Test
    fun followingThePhoneGoesBackToThePhonesLanguage() {
        pick("fr-CA")
        val french = AppLanguage.localized(app)
        pick(null)
        // Built on top of a context that still carries the earlier pick.
        assertEquals("Fuel", fuelTab(AppLanguage.localized(french)))
        assertEquals("en", Locale.getDefault().language)
    }

    @Test
    fun servicesAndReceiversSpeakThePickedLanguageToo() {
        // They read the application's own resources.
        AppLanguage.attachApp(app.baseContext)
        assertEquals("Fuel", fuelTab(app.baseContext))

        pick("fr-CA")
        AppLanguage.applyToApp(app)
        assertEquals("Essence", fuelTab(app.baseContext))

        // What Android does when the phone is rotated or dark mode changes: the phone's language comes back...
        val resources = app.baseContext.resources
        val phone = Configuration(resources.configuration).apply { setLocales(LocaleList.forLanguageTags("en-US")) }
        @Suppress("DEPRECATION")
        resources.updateConfiguration(phone, resources.displayMetrics)
        assertEquals("Fuel", fuelTab(app.baseContext))
        // ...and the application puts the pick back.
        AppLanguage.applyToApp(app)
        assertEquals("Essence", fuelTab(app.baseContext))

        pick(null)
        AppLanguage.applyToApp(app)
        assertEquals("Fuel", fuelTab(app.baseContext))
    }

    @Test
    fun theAppsOwnWordsFollowThePick() {
        pick("fr-CA")
        AppText.attach(app)
        assertEquals("Essence", txt(R.string.app_tab_fuel))
        assertEquals("3 jours", plural(R.plurals.app_days, 3))

        pick("en-CA")
        AppText.attach(app)
        assertEquals("Fuel", txt(R.string.app_tab_fuel))
        assertEquals("1 day", plural(R.plurals.app_days, 1))
    }
}
