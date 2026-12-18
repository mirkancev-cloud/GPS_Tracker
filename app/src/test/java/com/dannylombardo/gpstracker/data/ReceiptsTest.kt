package com.dannylombardo.gpstracker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptsTest {

    @Test
    fun bigPhotosShrinkToTheLongEdgeKeepingTheirShape() {
        assertEquals(1600 to 1200, Receipts.scaledSize(4000, 3000))
        assertEquals(900 to 1600, Receipts.scaledSize(2268, 4032))
        assertEquals(1600 to 1600, Receipts.scaledSize(3000, 3000))
    }

    @Test
    fun smallPhotosKeepTheirSize() {
        assertEquals(1200 to 800, Receipts.scaledSize(1200, 800))
        assertEquals(1600 to 1000, Receipts.scaledSize(1600, 1000))
    }

    @Test
    fun decodeStepNeverDropsBelowTheTargetSize() {
        assertEquals(1, Receipts.sampleSize(1200, 800))
        assertEquals(1, Receipts.sampleSize(3000, 2000))
        assertEquals(2, Receipts.sampleSize(4032, 3024))
        assertEquals(4, Receipts.sampleSize(8000, 6000))
        // 8000 / 4 = 2000, still at least 1600; / 8 would be 1000.
        assertTrue(8000 / Receipts.sampleSize(8000, 6000) >= Receipts.MAX_EDGE)
        assertEquals(2, Receipts.sampleSize(800, 600, maxEdge = 320))
    }

    @Test
    fun onlyNamesTheAppMadeAreAccepted() {
        val name = Receipts.newName(1_796_000_000_000)
        assertTrue(name, Receipts.isReceiptName(name))
        assertTrue(Receipts.isReceiptName("receipt-1796000000000-0a1b2c3d.jpg"))
        assertFalse(Receipts.isReceiptName("../databases/gps_tracker.db"))
        assertFalse(Receipts.isReceiptName("receipt-1-0a1b2c3d.jpg/../../x"))
        assertFalse(Receipts.isReceiptName("photo.jpg"))
    }

    @Test
    fun newNamesDontRepeat() {
        assertFalse(Receipts.newName(5) == Receipts.newName(5))
    }

    @Test
    fun sweepTakesOnlyOldUnusedReceipts() {
        val now = 10_000_000L
        val old = now - Receipts.SWEEP_GRACE_MILLIS - 1
        val used = "receipt-1-00000001.jpg"
        val unused = "receipt-2-00000002.jpg"
        val justPicked = "receipt-3-00000003.jpg"
        val files = listOf(
            used to old,
            unused to old,
            justPicked to now - 1_000,
            "notes.txt" to old,
        )
        assertEquals(listOf(unused), Receipts.orphans(files, referenced = setOf(used), now = now))
    }
}
