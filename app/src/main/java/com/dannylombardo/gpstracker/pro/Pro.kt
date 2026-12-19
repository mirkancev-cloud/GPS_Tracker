package com.dannylombardo.gpstracker.pro

import android.app.Activity
import android.content.Context
import androidx.core.content.edit

/**
 * WHERE BILLING PLUGS IN.
 *
 * The app has no way to take money yet, on purpose. When Google Play Billing is added, it
 * implements this interface and replaces [NoBilling] in [Pro.billing]; nothing else in the
 * app needs to know how a purchase is made. Until then [canPurchase] is false, the paywall's
 * buy buttons are disabled, and [start] does nothing.
 */
interface ProBilling {
    /** The user's current purchase, or null. Must come from the store, never from a local flag. */
    fun purchase(context: Context): ProPurchase?

    /** Whether a purchase can be started at all on this build. */
    val canPurchase: Boolean

    /** Opens the store's own purchase sheet for [plan]. */
    fun start(activity: Activity, plan: ProPlan)
}

/** No store connected: nobody has bought anything and nobody can. */
object NoBilling : ProBilling {
    override fun purchase(context: Context): ProPurchase? = null
    override val canPurchase: Boolean = false
    override fun start(activity: Activity, plan: ProPlan) = Unit
}

/** The phone side of Pro: the recorded first-install date and the current [Entitlement]. */
object Pro {
    /** Swap in the real billing implementation here when there is one. */
    var billing: ProBilling = NoBilling

    const val FILE = "pro"
    const val KEY_FIRST_INSTALL = "first_install"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun firstInstall(context: Context): Long? = prefs(context).getLong(KEY_FIRST_INSTALL, 0).takeIf { it > 0 }

    /**
     * Notes when the app was first installed, once, so founding members can be recognised
     * when Pro launches. Android's own record is used, so people who installed long before
     * this code existed get their real date.
     */
    fun recordFirstInstall(context: Context) {
        val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrNull()
        rememberInstall(context, installed ?: System.currentTimeMillis())
    }

    /** Keeps the earliest date known: from this phone, or from a restored backup of an older install. */
    fun rememberInstall(context: Context, candidate: Long?) {
        val earliest = Entitlements.earliestInstall(firstInstall(context), candidate) ?: return
        if (earliest != firstInstall(context)) prefs(context).edit { putLong(KEY_FIRST_INSTALL, earliest) }
    }

    fun entitlement(context: Context, now: Long = System.currentTimeMillis()): Entitlement =
        Entitlements.of(ProConfig.ENABLED, firstInstall(context), ProConfig.LAUNCHED_AT, billing.purchase(context), now)
}
