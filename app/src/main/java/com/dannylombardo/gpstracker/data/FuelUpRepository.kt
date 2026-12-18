package com.dannylombardo.gpstracker.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Fill-ups, and their receipt photos: whenever a fill-up is removed for good, its photo
 * file goes with it through [deleteReceipts].
 */
class FuelUpRepository(
    private val dao: FuelUpDao,
    private val deleteReceipts: (List<String>) -> Unit = {},
) {

    fun observeAll(): Flow<List<FuelUp>> = dao.observeAll()

    /** Adds [fuelUp] if it's new (id 0), otherwise saves the changes to it. */
    suspend fun save(fuelUp: FuelUp) {
        if (fuelUp.id == 0L) dao.insert(fuelUp) else dao.update(fuelUp)
    }

    fun observeBinned(): Flow<List<FuelUp>> = dao.observeBinned()

    /** Moves a fill-up to Recently deleted, out of every total. Its receipt stays, in case it comes back. */
    suspend fun moveToBin(id: Long, now: Long) = dao.setDeletedAt(id, now)

    suspend fun restore(id: Long) = dao.setDeletedAt(id, null)

    /** Removes a fill-up for good, with its receipt photo. */
    suspend fun delete(id: Long) {
        val receipt = dao.receiptFile(id)
        dao.delete(id)
        if (receipt != null) removeReceipts(listOf(receipt))
    }

    suspend fun emptyBin() {
        val receipts = dao.binnedReceiptFiles()
        dao.emptyBin()
        removeReceipts(receipts)
    }

    /** Clears out fill-ups that have sat in Recently deleted longer than [DriveBin.KEEP_DAYS]. */
    suspend fun purgeExpired(now: Long) {
        val cutoff = DriveBin.expiryCutoff(now)
        val receipts = dao.binnedReceiptFilesBefore(cutoff)
        dao.deleteBinnedBefore(cutoff)
        removeReceipts(receipts)
    }

    /** Every receipt photo a fill-up still points to. */
    suspend fun receiptsInUse(): Set<String> = dao.allReceiptFiles().toSet()

    private suspend fun removeReceipts(names: List<String>) {
        if (names.isNotEmpty()) withContext(Dispatchers.IO) { deleteReceipts(names) }
    }

    companion object {
        fun get(context: Context): FuelUpRepository {
            val app = context.applicationContext
            return FuelUpRepository(AppDatabase.get(app).fuelUpDao()) { Receipts.delete(app, it) }
        }
    }
}
