package com.dannylombardo.gpstracker.pro

import com.dannylombardo.gpstracker.AppText
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.txt
import com.dannylombardo.gpstracker.txtOr

/**
 * The Pro plan's rules, in one place and in plain Kotlin so they can be tested.
 *
 * Everything here is dormant: while [ProConfig.ENABLED] is false nothing in the app is
 * locked, no price is shown and nobody can be charged. The app has no purchase flow at
 * all yet; see [ProBilling] for where one would plug in.
 */
object ProConfig {
    /**
     * THE master switch. Off: every user has everything, exactly as before Pro existed.
     * Turning it on is a release decision, not a setting.
     */
    const val ENABLED = false

    /**
     * When Pro launched, in epoch milliseconds, or null while it hasn't. Anyone whose first
     * install is before this is a founding member. Set it in the same release that turns
     * [ENABLED] on; while it's null, everyone already installed counts as founding.
     */
    val LAUNCHED_AT: Long? = null

    /** Free covers unlimited logging and fuel, backups, this many cars... */
    const val FREE_CARS = 2

    /** ...and the business logbook for this many days back. */
    const val FREE_LOGBOOK_DAYS = 30

    const val TRIAL_DAYS = 14
}

/** What Pro can be bought as. Prices are in Canadian dollars. */
enum class ProPlan(private val english: String, private val labelRes: Int, val priceCad: Double, val per: String?, val hasTrial: Boolean) {
    MONTHLY("Monthly", R.string.app_pro_monthly, 5.99, "month", false),
    YEARLY("Yearly", R.string.app_pro_yearly, 49.99, "year", true),
    LIFETIME("Lifetime", R.string.app_pro_lifetime, 99.99, null, false),
    ;

    /** In the app's language; plain unit tests, which run without Android, get the English. */
    val label: String get() = txtOr(english, labelRes)
}

/**
 * A purchase as the billing side reports it. [pricePaid] is what they first subscribed at,
 * kept so the price-lock promise can be honoured. [expiresAt] is null for lifetime and for a
 * subscription in good standing with no known end.
 */
data class ProPurchase(
    val plan: ProPlan,
    val startedAt: Long,
    val pricePaid: Double,
    val expiresAt: Long? = null,
    val inTrial: Boolean = false,
)

enum class Tier { FREE, PRO, FOUNDING }

/** The things the free plan limits. Everything else in the app is free for everyone. */
enum class ProFeature {
    MORE_CARS,
    FULL_LOGBOOK,
    ;

    val label: String
        get() = when (this) {
            MORE_CARS -> txtOr("More than %1\$d cars", R.string.app_pro_more_cars, ProConfig.FREE_CARS)
            FULL_LOGBOOK -> txtOr("The whole business logbook", R.string.app_pro_full_logbook)
        }

    val detail: String
        get() = when (this) {
            MORE_CARS -> txtOr("Add as many cars as you own", R.string.app_pro_more_cars_sub)
            FULL_LOGBOOK -> txtOr("Every year, not just the last %1\$d days", R.string.app_pro_full_logbook_sub, ProConfig.FREE_LOGBOOK_DAYS)
        }
}

/**
 * What one user may do. With [gated] false (the master switch off) the tier doesn't
 * matter: everything is allowed.
 */
data class Entitlement(val tier: Tier, val gated: Boolean) {
    val hasPro: Boolean get() = !gated || tier != Tier.FREE

    fun allows(feature: ProFeature): Boolean = hasPro

    /** Whether one more car can be added to [carCount] already there. Existing cars are never taken away. */
    fun canAddCar(carCount: Int): Boolean = hasPro || carCount < ProConfig.FREE_CARS

    /** The earliest moment the logbook may reach back to, or null for no limit. */
    fun logbookFrom(now: Long): Long? =
        if (hasPro) null else now - ProConfig.FREE_LOGBOOK_DAYS * 24L * 60 * 60 * 1000
}

object Entitlements {
    private const val DAY = 24L * 60 * 60 * 1000

    /**
     * Founding members installed before Pro launched: free for life. Without a recorded
     * install date nobody is assumed founding (the date is recorded from the release that
     * introduced this, well before any launch).
     */
    fun isFounding(firstInstall: Long?, launchedAt: Long?): Boolean =
        firstInstall != null && (launchedAt == null || firstInstall < launchedAt)

    /** Lifetime never ends; a subscription counts until its end, trial included. */
    fun isActive(purchase: ProPurchase?, now: Long): Boolean =
        purchase != null && (purchase.plan == ProPlan.LIFETIME || purchase.expiresAt == null || now < purchase.expiresAt)

    fun of(enabled: Boolean, firstInstall: Long?, launchedAt: Long?, purchase: ProPurchase?, now: Long): Entitlement = Entitlement(
        tier = when {
            isFounding(firstInstall, launchedAt) -> Tier.FOUNDING
            isActive(purchase, now) -> Tier.PRO
            else -> Tier.FREE
        },
        gated = enabled,
    )

    /** When a yearly plan's free trial ends and the first charge would happen; null when there's no trial. */
    fun trialEndsAt(purchase: ProPurchase): Long? =
        if (purchase.plan.hasTrial && purchase.inTrial) purchase.startedAt + ProConfig.TRIAL_DAYS * DAY else null

    /**
     * The price-lock promise: what a subscriber renews at never rises above what they first
     * paid, whatever the list price becomes. (If the list price ever drops, they get that.)
     */
    fun renewalPrice(purchase: ProPurchase, listPriceNow: Double): Double = minOf(purchase.pricePaid, listPriceNow)

    /** The earlier of two recorded install dates, so restoring a backup can't make someone a later joiner. */
    fun earliestInstall(a: Long?, b: Long?): Long? = listOfNotNull(a, b).filter { it > 0 }.minOrNull()

    /** "$5.99 a month", "$49.99 a year, after 14 days free", "$99.99 once". */
    fun priceLine(plan: ProPlan): String {
        if (AppText.resources != null) {
            // In the app: the number in the reader's own style ("5.99" or "5,99"), the dollar sign where their language puts it.
            val price = txt(R.string.app_pro_price, String.format(java.util.Locale.getDefault(), "%.2f", plan.priceCad))
            val per = when (plan.per) {
                "month" -> txt(R.string.app_pro_per_month)
                "year" -> txt(R.string.app_pro_per_year)
                else -> null
            }
            return when {
                per == null -> txt(R.string.app_pro_price_once, price)
                plan.hasTrial -> txt(R.string.app_pro_price_trial, price, per, ProConfig.TRIAL_DAYS)
                else -> txt(R.string.app_pro_price_per, price, per)
            }
        }
        val price = String.format(java.util.Locale.CANADA, "$%.2f", plan.priceCad)
        return when {
            plan.per == null -> "$price once"
            plan.hasTrial -> "$price a ${plan.per}, after ${ProConfig.TRIAL_DAYS} days free"
            else -> "$price a ${plan.per}"
        }
    }
}
