package com.dannylombardo.gpstracker.garage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewRuleTest {
    private val day = 24 * 60 * 60_000L
    private val now = 1_000 * day

    @Test
    fun asksOnceTheAppHasProvedItself() {
        assertTrue(ReviewRule.mayAsk(now, installedAt = now - 30 * day, lastAskedAt = null, drives = 10))
    }

    @Test
    fun neverInTheFirstThreeDays() {
        assertFalse(ReviewRule.mayAsk(now, installedAt = now - 3 * day + 1, lastAskedAt = null, drives = 50))
        assertTrue(ReviewRule.mayAsk(now, installedAt = now - 3 * day, lastAskedAt = null, drives = 50))
    }

    @Test
    fun neverBeforeTenDrives() {
        assertFalse(ReviewRule.mayAsk(now, installedAt = now - 30 * day, lastAskedAt = null, drives = 9))
    }

    @Test
    fun atMostOnceEveryNinetyDays() {
        val installed = now - 400 * day
        assertFalse(ReviewRule.mayAsk(now, installed, lastAskedAt = now - 89 * day, drives = 100))
        assertTrue(ReviewRule.mayAsk(now, installed, lastAskedAt = now - 90 * day, drives = 100))
    }

    @Test
    fun aRecordNeedsAnEarlierBestToBeat() {
        assertFalse(ReviewRule.isNewRecord(null, 120.0))
        assertFalse(ReviewRule.isNewRecord(120.0, 120.0))
        assertFalse(ReviewRule.isNewRecord(120.0, null))
        assertTrue(ReviewRule.isNewRecord(120.0, 121.5))
    }
}
