package com.dannylombardo.gpstracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * A car's lease: when it runs, how many kilometres a year it allows and what each extra
 * one costs. [kmAtStart] is what the car had already done on the lease before the app
 * started counting its drives (0 for a lease that began after).
 */
@Entity(tableName = "car_leases")
data class CarLease(
    @PrimaryKey val carId: Long,
    val startTime: Long,
    val endTime: Long,
    val yearlyKm: Double,
    val feePerKm: Double,
    val kmAtStart: Double = 0.0,
)

/**
 * Something the car cost besides fuel and upkeep. With [monthly] set it repeats every month
 * from [time] until [endTime] (or still, when that's null). [category] is an [ExpenseCategory] name.
 */
@Entity(tableName = "car_expenses")
data class CarExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val category: String,
    val amount: Double,
    val time: Long,
    val monthly: Boolean = false,
    val endTime: Long? = null,
    val note: String? = null,
)

enum class ExpenseCategory(private val key: String) {
    INSURANCE("lg_expense_insurance"),
    REGISTRATION("lg_expense_registration"),
    PAYMENT("lg_expense_payment"),
    PARKING("lg_expense_parking"),
    WASH("lg_expense_wash"),
    TICKET("lg_expense_ticket"),
    OTHER("lg_expense_other"),
    ;

    /** In the phone's language. */
    val label: String get() = Words.get(key)

    /** Always English, for files other programs read. */
    val labelEnglish: String get() = Words.english(key)

    companion object {
        fun of(name: String?): ExpenseCategory = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/**
 * The papers that live in the glovebox, per car. [photos] are file names in the receipts
 * folder ([Receipts]), separated by commas. [reminded] remembers which expiry reminders
 * were already sent, so each goes out once.
 */
@Entity(tableName = "glovebox")
data class Glovebox(
    @PrimaryKey val carId: Long,
    val insurer: String? = null,
    val policyNumber: String? = null,
    val insuranceRenewal: Long? = null,
    val registrationExpiry: Long? = null,
    val licenceExpiry: Long? = null,
    val roadsideNumber: String? = null,
    val photos: String? = null,
    val reminded: String? = null,
) {
    val photoFiles: List<String> get() = photos?.split(',')?.filter { it.isNotBlank() }.orEmpty()
}

@Dao
interface OwnershipDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLease(lease: CarLease)

    @Query("DELETE FROM car_leases WHERE carId = :carId")
    suspend fun deleteLease(carId: Long)

    @Query("SELECT * FROM car_leases")
    fun observeLeases(): Flow<List<CarLease>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveExpense(expense: CarExpense): Long

    @Query("DELETE FROM car_expenses WHERE id = :id")
    suspend fun deleteExpense(id: Long)

    @Query("SELECT * FROM car_expenses ORDER BY time DESC")
    fun observeExpenses(): Flow<List<CarExpense>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveGlovebox(glovebox: Glovebox)

    @Query("SELECT * FROM glovebox")
    fun observeGloveboxes(): Flow<List<Glovebox>>

    @Query("SELECT * FROM glovebox")
    suspend fun gloveboxes(): List<Glovebox>

    @Query("DELETE FROM car_leases WHERE carId = :carId")
    suspend fun clearLease(carId: Long)

    @Query("DELETE FROM car_expenses WHERE carId = :carId")
    suspend fun clearExpenses(carId: Long)

    @Query("DELETE FROM glovebox WHERE carId = :carId")
    suspend fun clearGlovebox(carId: Long)
}
