package com.dannylombardo.gpstracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One visit to the pump. [isFullTank] matters for L/100km: consumption is only
 * worked out between two fill-ups that both topped the tank right up.
 * [tripId] is the drive that stopped at the station, when the app spotted it.
 * [carId] is the car that was filled, and only that car's drives count towards its L/100km.
 * [deletedAt] is set while it sits in Recently deleted, left out of every total.
 * [receiptFile] names its receipt photo in the app's private files (see [Receipts]), if one was added.
 * [grade] is the fuel that went in ([FuelGrade] by name), null for fill-ups logged before grades existed.
 */
@Entity(tableName = "fuel_ups")
data class FuelUp(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val litres: Double,
    val pricePerLitre: Double,
    val isFullTank: Boolean = true,
    val stationName: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val tripId: Long? = null,
    val carId: Long? = null,
    val deletedAt: Long? = null,
    val receiptFile: String? = null,
    val grade: String? = null,
    /**
     * A fill-up before this one was never logged, so the stretch ending here can't be
     * measured: consumption starts counting again from this fill-up.
     */
    @androidx.room.ColumnInfo(defaultValue = "0") val missedBefore: Boolean = false,
) {
    val totalCost: Double get() = litres * pricePerLitre

    val fuelGrade: FuelGrade? get() = FuelGrade.fromName(grade)
}
