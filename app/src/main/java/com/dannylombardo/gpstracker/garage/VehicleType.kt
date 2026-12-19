package com.dannylombardo.gpstracker.garage

import com.dannylombardo.gpstracker.data.Words
import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What kind of vehicle one of your "cars" is. It changes the icon and the wording, and
 * leaves out upkeep that only a car has (a sled has no tires to rotate or swap for winter,
 * a motorcycle has no cabin filter or wipers) while adding the jobs that kind does have.
 * Drives, fill-ups and fuel economy work the same for all of them.
 */
enum class VehicleType(private val key: String) {
    CAR("lg_vehicle_car"),
    MOTORCYCLE("lg_vehicle_motorcycle"),
    SNOWMOBILE("lg_vehicle_snowmobile"),
    ATV("lg_vehicle_atv"),
    ;

    val label: String get() = Words.get(key)

    /** What to call it in a sentence: "your bike". */
    val noun: String get() = Words.get(key + "_noun")

    /** What a trip in it is called. */
    val tripWord: String get() = Words.get(if (this == CAR) "lg_vehicle_trip_drive" else "lg_vehicle_trip_ride")

    /** Car-only upkeep this kind of vehicle doesn't have. */
    val hiddenKinds: Set<MaintenanceKind>
        get() = when (this) {
            CAR -> emptySet()
            MOTORCYCLE -> setOf(MaintenanceKind.TIRE_ROTATION, MaintenanceKind.TIRE_SWAP, MaintenanceKind.CABIN_FILTER, MaintenanceKind.WIPERS)
            // No tires at all: it runs on a track and skis.
            SNOWMOBILE -> setOf(
                MaintenanceKind.TIRE_ROTATION, MaintenanceKind.TIRE_SWAP, MaintenanceKind.CABIN_FILTER,
                MaintenanceKind.WIPERS, MaintenanceKind.BRAKES, MaintenanceKind.INSPECTION,
            )
            ATV -> setOf(MaintenanceKind.TIRE_ROTATION, MaintenanceKind.TIRE_SWAP, MaintenanceKind.CABIN_FILTER, MaintenanceKind.WIPERS)
        }

    /** The seasonal winter tire reminder (Quebec's 1 December rule) is for cars and trucks. */
    val hasWinterTireReminder: Boolean get() = this == CAR

    /** Jobs this kind has that a car doesn't, as name to interval in km (null: no set distance). */
    val extraStarters: List<Pair<String, Int?>>
        get() = when (this) {
            CAR -> emptyList()
            MOTORCYCLE -> listOf(Words.get("lg_vehicle_job_chain_lube") to 1_000, Words.get("lg_vehicle_job_chain") to 25_000)
            SNOWMOBILE -> listOf(Words.get("lg_vehicle_job_track") to 2_000, Words.get("lg_vehicle_job_runners") to 3_000, Words.get("lg_vehicle_job_chaincase") to 5_000)
            ATV -> listOf(Words.get("lg_vehicle_job_air_filter") to 1_000, Words.get("lg_vehicle_job_driveline") to 2_000)
        }

    /** The upkeep list a new vehicle of this kind starts with: the usual jobs it has, in the usual order. */
    fun starterKinds(): List<MaintenanceKind> = MaintenanceKind.starters.filter { it !in hiddenKinds }

    /** Whether a job already on the list still makes sense for this kind. */
    fun shows(kind: MaintenanceKind): Boolean = kind !in hiddenKinds

    companion object {
        fun fromName(name: String?): VehicleType = entries.firstOrNull { it.name == name } ?: CAR

        private const val KEY_PREFIX = "car_"

        fun key(carId: Long) = "$KEY_PREFIX$carId"

        /** Reads saved types back by car id, skipping anything that isn't one of ours. */
        fun decode(saved: Map<String, *>): Map<Long, VehicleType> = saved.mapNotNull { (key, value) ->
            val id = key.takeIf { it.startsWith(KEY_PREFIX) }?.removePrefix(KEY_PREFIX)?.toLongOrNull()
            val type = entries.firstOrNull { it.name == value }
            if (id != null && type != null) id to type else null
        }.toMap()
    }
}

/**
 * Each car's [VehicleType], kept in a small preferences file by car id (so the database
 * doesn't change). A car with nothing saved is a car.
 */
object VehicleTypes {
    private const val FILE = "vehicle_types"
    private val _types = MutableStateFlow<Map<Long, VehicleType>?>(null)

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun all(context: Context): StateFlow<Map<Long, VehicleType>?> {
        if (_types.value == null) _types.value = VehicleType.decode(prefs(context).all)
        return _types.asStateFlow()
    }

    fun of(context: Context, carId: Long?): VehicleType = carId?.let { all(context).value?.get(it) } ?: VehicleType.CAR

    fun set(context: Context, carId: Long, type: VehicleType) {
        prefs(context).edit { if (type == VehicleType.CAR) remove(VehicleType.key(carId)) else putString(VehicleType.key(carId), type.name) }
        _types.value = VehicleType.decode(prefs(context).all)
    }
}
