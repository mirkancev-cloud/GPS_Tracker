package com.dannylombardo.gpstracker.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * What a car's odometer said on a given day, typed in by you. The tax logbook wants each
 * car's reading at the start and end of the year; the app asks for one around New Year.
 */
@Entity(tableName = "odometer_readings")
data class OdometerReading(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val carId: Long,
    val time: Long,
    val km: Double,
)

@Dao
interface OdometerDao {
    @Insert
    suspend fun insert(reading: OdometerReading): Long

    @Query("DELETE FROM odometer_readings WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM odometer_readings ORDER BY time DESC")
    fun observeAll(): Flow<List<OdometerReading>>
}
