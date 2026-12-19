package com.dannylombardo.gpstracker.pro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementTest {
    private val day = 24L * 60 * 60 * 1000
    private val launch = 1_000 * day
    private val now = 1_100 * day

    private fun of(enabled: Boolean = true, install: Long? = launch + day, purchase: ProPurchase? = null, at: Long = now) =
        Entitlements.of(enabled, install, launch, purchase, at)

    @Test
    fun theMasterSwitchIsOffInThisBuild() {
        // Flipping it is a release decision; this test is here so it can't happen by accident.
        assertFalse(ProConfig.ENABLED)
        assertNull(ProConfig.LAUNCHED_AT)
        assertFalse(NoBilling.canPurchase)
    }

    @Test
    fun withTheSwitchOffNothingIsLockedForAnyone() {
        val e = of(enabled = false, install = null)
        assertEquals(Tier.FREE, e.tier)
        assertTrue(ProFeature.entries.all { e.allows(it) })
        assertTrue(e.canAddCar(25))
        assertNull(e.logbookFrom(now))
    }

    @Test
    fun freePlanGetsTwoCarsAndThirtyDaysOfLogbook() {
        val e = of()
        assertEquals(Tier.FREE, e.tier)
        assertTrue(e.canAddCar(0) && e.canAddCar(1))
        assertFalse(e.canAddCar(2))
        assertFalse(e.allows(ProFeature.MORE_CARS))
        assertEquals(now - 30 * day, e.logbookFrom(now))
    }

    @Test
    fun anyoneInstalledBeforeLaunchIsAFoundingMemberForLife() {
        val e = of(install = launch - 1)
        assertEquals(Tier.FOUNDING, e.tier)
        assertTrue(e.canAddCar(10))
        assertNull(e.logbookFrom(now))
        // Still founding years later, with no purchase.
        assertEquals(Tier.FOUNDING, of(install = launch - 1, at = now + 3650 * day).tier)
        // Installed on or after launch day: not founding.
        assertEquals(Tier.FREE, of(install = launch).tier)
        // No recorded date: not assumed.
        assertEquals(Tier.FREE, of(install = null).tier)
        // Before any launch date is set, everyone already installed counts.
        assertTrue(Entitlements.isFounding(5, null))
    }

    @Test
    fun aSubscriptionCountsUntilItEndsAndLifetimeNeverDoes() {
        val monthly = ProPurchase(ProPlan.MONTHLY, startedAt = now - 10 * day, pricePaid = 5.99, expiresAt = now + 20 * day)
        assertEquals(Tier.PRO, of(purchase = monthly).tier)
        assertEquals(Tier.FREE, of(purchase = monthly, at = now + 20 * day).tier)
        val lifetime = ProPurchase(ProPlan.LIFETIME, startedAt = now, pricePaid = 99.99, expiresAt = now - day)
        assertEquals(Tier.PRO, of(purchase = lifetime, at = now + 9999 * day).tier)
        assertTrue(of(purchase = monthly).canAddCar(7))
    }

    @Test
    fun onlyTheYearlyPlanHasAFourteenDayTrial() {
        val yearly = ProPurchase(ProPlan.YEARLY, startedAt = now, pricePaid = 49.99, expiresAt = now + 14 * day, inTrial = true)
        assertEquals(now + 14 * day, Entitlements.trialEndsAt(yearly))
        assertEquals(Tier.PRO, of(purchase = yearly, at = now + 13 * day).tier)
        assertNull(Entitlements.trialEndsAt(yearly.copy(inTrial = false)))
        assertNull(Entitlements.trialEndsAt(ProPurchase(ProPlan.MONTHLY, now, 5.99, inTrial = true)))
        assertEquals(listOf(ProPlan.YEARLY), ProPlan.entries.filter { it.hasTrial })
    }

    @Test
    fun priceLockNeverRaisesASubscribersPrice() {
        val early = ProPurchase(ProPlan.MONTHLY, startedAt = now, pricePaid = 5.99)
        assertEquals(5.99, Entitlements.renewalPrice(early, listPriceNow = 7.99), 1e-9)
        assertEquals(4.99, Entitlements.renewalPrice(early, listPriceNow = 4.99), 1e-9)
    }

    @Test
    fun pricesAreTheOnesDecided() {
        assertEquals("$5.99 a month", Entitlements.priceLine(ProPlan.MONTHLY))
        assertEquals("$49.99 a year, after 14 days free", Entitlements.priceLine(ProPlan.YEARLY))
        assertEquals("$99.99 once", Entitlements.priceLine(ProPlan.LIFETIME))
    }

    @Test
    fun theEarliestInstallDateWins() {
        assertEquals(5L, Entitlements.earliestInstall(9, 5))
        assertEquals(9L, Entitlements.earliestInstall(9, null))
        assertEquals(5L, Entitlements.earliestInstall(null, 5))
        assertNull(Entitlements.earliestInstall(null, null))
        // A zero or junk date from a damaged backup can't make anyone founding.
        assertEquals(9L, Entitlements.earliestInstall(9, 0))
    }
}
