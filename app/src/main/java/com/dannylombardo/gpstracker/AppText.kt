package com.dannylombardo.gpstracker

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

/**
 * The app's words, in the language picked in Settings.
 *
 * Text lives in res/values (English) and res/values-fr (Quebec French). Code that has no
 * Context of its own (formatters, enum labels, the racing service's notifications) reads it
 * through [txt] and [plural], which use the resources attached here. [attach] is called when
 * the app's process starts (before any screen, service, receiver or widget exists), whenever
 * a screen is drawn and when the language changes, so the words always match the picked
 * language.
 *
 * Nothing has to remember to call [attach] first: if text is asked for before it ran (a
 * background thread racing the start, a test that builds a view model before any screen),
 * the resources are found from the running application instead.
 */
object AppText {
    @Volatile
    private var attached: Resources? = null

    /** Null only where there is no Android at all: a plain unit test on a computer. */
    val resources: Resources?
        get() = attached ?: runningApplication()?.let { app ->
            // The application itself may answer with these very resources (GpsTrackerApp does), so don't ask it in a loop.
            if (finding.get() == true) return null
            finding.set(true)
            try {
                attach(app)
            } finally {
                finding.set(false)
            }
            attached
        }

    private val finding = ThreadLocal<Boolean>()

    /** True once [attach] has run (or the resources were found without it). */
    internal val isAttached: Boolean get() = attached != null

    fun attach(context: Context) {
        // While the application is still being put together it has no "application context" yet.
        attached = AppLanguage.localized(context.applicationContext ?: context).resources
    }

    /** Only for tests that need to go back to "nothing attached yet". */
    internal fun detach() {
        attached = null
    }

    /** The application of this process, without having been handed a Context. Null off a phone. */
    @android.annotation.SuppressLint("PrivateApi", "DiscouragedPrivateApi")
    private fun runningApplication(): Context? = try {
        Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Context
    } catch (e: Throwable) {
        null
    }
}

/** The string [id] in the app's language, with [args] filled into its %1$s style placeholders. */
fun txt(@StringRes id: Int, vararg args: Any?): String {
    val resources = AppText.resources ?: error("AppText.attach() hasn't been called yet")
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

/**
 * Like [txt], for plain-Kotlin logic that unit tests run without Android: with no resources
 * attached it returns [english], which must stay word for word what res/values says.
 */
fun txtOr(english: String, @StringRes id: Int, vararg args: Any?): String {
    val resources = AppText.resources ?: return if (args.isEmpty()) english else String.format(Locale.US, english, *args)
    return if (args.isEmpty()) resources.getString(id) else resources.getString(id, *args)
}

/** The right singular or plural of [id] for [count], which is also its first placeholder. */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any?): String {
    val resources = AppText.resources ?: error("AppText.attach() hasn't been called yet")
    return resources.getQuantityString(id, count, count, *args)
}

/**
 * The app's own language setting: English, Français, or whatever the phone uses.
 *
 * On Android 13 and newer this is the system's per-app language (it also shows under the
 * phone's Settings > Apps > Driven > Language). On Android 10 to 12, which have no such thing,
 * the choice is kept in the app's own settings and applied to each screen as it's created.
 */
object AppLanguage {
    enum class Choice(val tag: String?) {
        SYSTEM(null),

        // Canadian variants, so numbers, dates and money follow Canadian habits in both languages.
        ENGLISH("en-CA"),
        FRENCH("fr-CA"),
    }

    /**
     * True below Android 13, where the phone has no per-app language and the app applies the
     * pick itself. (Tests switch it on to check that path on a newer Android.)
     */
    @Volatile
    internal var appliesItself = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

    private const val FILE = "language"
    private const val KEY = "app_language"

    /** Which choice a saved or system language tag stands for. Anything else follows the phone. */
    fun choiceFor(tag: String?): Choice = when {
        tag.isNullOrBlank() -> Choice.SYSTEM
        tag.lowercase(Locale.ROOT).startsWith("fr") -> Choice.FRENCH
        tag.lowercase(Locale.ROOT).startsWith("en") -> Choice.ENGLISH
        else -> Choice.SYSTEM
    }

    /** The locale the app should use: the picked one, or the phone's own when following the phone. */
    fun localeFor(choice: Choice, phone: Locale): Locale = choice.tag?.let(Locale::forLanguageTag) ?: phone

    fun current(context: Context): Choice =
        if (!appliesItself && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val picked = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (picked.isEmpty) Choice.SYSTEM else choiceFor(picked[0].toLanguageTag())
        } else {
            choiceFor(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
        }

    /** Switches language. The screen redraws itself in the new one. */
    fun set(activity: Activity, choice: Choice) {
        if (!appliesItself && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // The system remembers it, recreates the screen and updates the default locale.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                choice.tag?.let(LocaleList::forLanguageTags) ?: LocaleList.getEmptyLocaleList()
        } else {
            activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, choice.tag).apply()
            // Read the choice back the same way a fresh start would, then redraw.
            applyToApp(activity.applicationContext)
            AppText.attach(activity)
            activity.recreate()
        }
    }

    /**
     * [base] with the picked language applied. On Android 13+ the system has already done it
     * and [base] comes back as it is. Below that, this is what makes a screen (and number and
     * date formatting, through the default locale) use the picked language.
     */
    fun localized(base: Context): Context {
        if (!appliesItself) return base
        val locales = pickedLocales(base)
        Locale.setDefault(locales[0])
        // Only the language is overridden; dark mode, font size and the rest keep following the phone.
        // "Follow the phone" is spelled out too, because [base] may still carry an earlier pick.
        val config = Configuration()
        config.setLocales(locales)
        return base.createConfigurationContext(config)
    }

    /** The picked language, or the phone's own languages (not ours: ours may already be the default from an earlier pick). */
    private fun pickedLocales(context: Context): LocaleList {
        val choice = choiceFor(context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
        return choice.tag?.let(LocaleList::forLanguageTags) ?: Resources.getSystem().configuration.locales
    }

    /** The resources the application, its services and its broadcast receivers all read from (Android 10 to 12). */
    @Volatile
    private var appResources: Resources? = null

    /**
     * Android 10 to 12, once, with the application's own base context. Screens get the picked
     * language through [localized]; services and receivers (notifications, widgets, the tile)
     * have no such step and read the application's resources, so the language is put there too.
     */
    fun attachApp(base: Context) {
        if (!appliesItself) return
        appResources = base.resources
        applyToApp(base)
    }

    /**
     * Puts the picked language on the application's resources and on number and date
     * formatting. Android puts the phone's own language back each time a phone setting
     * changes (rotation, dark mode), so the application calls this again then.
     */
    @Suppress("DEPRECATION") // The newer way (a context of its own) can't reach services and receivers.
    fun applyToApp(context: Context) {
        if (!appliesItself) return
        val resources = appResources ?: return
        val locales = pickedLocales(context)
        Locale.setDefault(locales[0])
        if (resources.configuration.locales == locales) return
        val config = Configuration(resources.configuration)
        config.setLocales(locales)
        resources.updateConfiguration(config, resources.displayMetrics)
    }
}
