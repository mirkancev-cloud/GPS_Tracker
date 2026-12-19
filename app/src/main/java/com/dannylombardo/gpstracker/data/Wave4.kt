package com.dannylombardo.gpstracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** What moves a car. Stored on the car by [name]; a car with none is a gas car, as every car was before. */
enum class Powertrain(private val key: String, val burnsFuel: Boolean, val plugsIn: Boolean) {
    GAS("lg_powertrain_gas", true, false),
    DIESEL("lg_powertrain_diesel", true, false),
    HYBRID("lg_powertrain_hybrid", true, false),
    PLUG_IN_HYBRID("lg_powertrain_plug_in_hybrid", true, true),
    ELECTRIC("lg_powertrain_electric", false, true),
    ;

    val label: String get() = Words.get(key)

    companion object {
        fun of(name: String?): Powertrain = entries.firstOrNull { it.name == name } ?: GAS
    }
}

/**
 * One charge of an electric or plug-in car. [cost] is what it cost in all: typed in for a
 * public charger, worked out from the car's home rate for a home charge. [isFull] matters
 * the way a full tank does: kWh/100km is measured between two charges to full.
 */
@Entity(tableName = "charges")
data class Charge(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val time: Long,
    val kwh: Double,
    val cost: Double,
    val atHome: Boolean,
    val isFull: Boolean,
)

/**
 * A set of tires for a car. While mounted ([mountedSince] set) it gathers the car's
 * kilometres; [kmBefore] is what it had done up to then. [dotDate] is the week and year
 * moulded on the sidewall, as typed.
 */
@Entity(tableName = "tire_sets")
data class TireSet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val name: String,
    val mountedSince: Long? = null,
    val kmBefore: Double = 0.0,
    val dotDate: String? = null,
    val storageNote: String? = null,
)

/** A tread depth reading for a tire set, in millimetres. */
@Entity(tableName = "tire_treads")
data class TireTread(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setId: Long,
    val time: Long,
    val depthMm: Double,
)

/** Money earned driving (deliveries, rides), for the profit view. */
@Entity(tableName = "incomes")
data class Income(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val amount: Double,
    val platform: String? = null,
)

/** Someone else in the household who drives your cars, so "Someone else" can have a name. */
@Entity(tableName = "household_drivers")
data class HouseholdDriver(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Dao
interface Wave4Dao {
    @Query("UPDATE cars SET powertrain = :powertrain WHERE id = :carId")
    suspend fun setPowertrain(carId: Long, powertrain: String)

    @Query("UPDATE cars SET homeRate = :rate WHERE id = :carId")
    suspend fun setHomeRate(carId: Long, rate: Double?)

    @Query("SELECT powertrain FROM cars WHERE id = :carId")
    suspend fun powertrain(carId: Long): String?

    @Insert
    suspend fun addCharge(charge: Charge): Long

    @androidx.room.Update
    suspend fun updateCharge(charge: Charge)

    @Query("DELETE FROM charges WHERE id = :id")
    suspend fun deleteCharge(id: Long)

    @Query("SELECT * FROM charges ORDER BY time DESC")
    fun observeCharges(): Flow<List<Charge>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTireSet(set: TireSet): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTireSets(sets: List<TireSet>)

    @Query("DELETE FROM tire_sets WHERE id = :id")
    suspend fun deleteTireSet(id: Long)

    @Query("DELETE FROM tire_treads WHERE setId = :setId")
    suspend fun deleteTreads(setId: Long)

    @Query("SELECT * FROM tire_sets ORDER BY id")
    fun observeTireSets(): Flow<List<TireSet>>

    @Insert
    suspend fun addTread(tread: TireTread): Long

    @Query("SELECT * FROM tire_treads ORDER BY time DESC")
    fun observeTreads(): Flow<List<TireTread>>

    @Insert
    suspend fun addIncome(income: Income): Long

    @Query("DELETE FROM incomes WHERE id = :id")
    suspend fun deleteIncome(id: Long)

    @Query("SELECT * FROM incomes ORDER BY time DESC")
    fun observeIncomes(): Flow<List<Income>>

    @Insert
    suspend fun addDriver(driver: HouseholdDriver): Long

    @Query("DELETE FROM household_drivers WHERE id = :id")
    suspend fun deleteDriver(id: Long)

    @Query("UPDATE trips SET driverId = NULL WHERE driverId = :id")
    suspend fun clearDriver(id: Long)

    @Query("SELECT * FROM household_drivers ORDER BY name")
    fun observeDrivers(): Flow<List<HouseholdDriver>>

    /** Names the person who drove; only meaningful on a "Someone else" drive. */
    @Query("UPDATE trips SET driverId = :driverId WHERE id = :tripId")
    suspend fun setTripDriver(tripId: Long, driverId: Long?)
}
