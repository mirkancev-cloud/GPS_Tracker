package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit

/**
 * Settings that live in small preference files next to the database and belong in a
 * backup: each car's monthly whole-car budget, the warranty list, each car's vehicle
 * type and a plug-in hybrid's gas-only consumption. In the backup file each is one entry
 * named "file/key", so older app versions simply skip the ones they don't know.
 */
object BackupPrefs {
    const val BUDGET = "car_budget"
    const val WARRANTIES = "warranties"
    const val VEHICLE_TYPES = "vehicle_types"
    const val PHEV = "phev_gas"

    fun name(file: String, key: String) = "$file/$key"

    /** Splits "file/key" back; null for the plain Garage settings, which have no slash. */
    fun split(name: String): Pair<String, String>? =
        name.indexOf('/').takeIf { it > 0 }?.let { name.substring(0, it) to name.substring(it + 1) }

    fun export(context: Context): Map<String, Any?> = buildMap {
        for (file in listOf(BUDGET, WARRANTIES, VEHICLE_TYPES, PHEV)) {
            context.getSharedPreferences(file, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                if (value is Number || value is String) put(name(file, key), value)
            }
        }
    }

    /** Puts back what [export] saved. A backup made before these existed changes nothing. */
    fun import(context: Context, values: Map<String, Any?>) {
        val byFile = values.mapNotNull { (name, value) -> split(name)?.let { Triple(it.first, it.second, value) } }.groupBy { it.first }
        if (byFile.isEmpty()) return
        byFile[BUDGET]?.let { list ->
            context.getSharedPreferences(BUDGET, Context.MODE_PRIVATE).edit {
                clear()
                list.forEach { (_, key, value) -> (value as? Number)?.let { putFloat(key, it.toFloat()) } }
            }
        }
        byFile[PHEV]?.let { list ->
            context.getSharedPreferences(PHEV, Context.MODE_PRIVATE).edit {
                clear()
                list.forEach { (_, key, value) -> (value as? Number)?.let { putFloat(key, it.toFloat()) } }
            }
        }
        byFile[WARRANTIES]?.firstOrNull { it.second == "items" }?.let { (_, _, value) ->
            WarrantyPrefs.save(context, Warranty.decode(value as? String))
        }
        byFile[VEHICLE_TYPES]?.let { list ->
            // Through VehicleTypes itself, so screens already open see the change.
            VehicleTypes.all(context).value.orEmpty().keys.forEach { VehicleTypes.set(context, it, VehicleType.CAR) }
            VehicleType.decode(list.associate { it.second to it.third }).forEach { (carId, type) -> VehicleTypes.set(context, carId, type) }
        }
    }

    /** A plug-in hybrid's L/100km when running on gas, to work out how far it went on electricity. */
    fun phevGasLitresPer100(context: Context, carId: Long): Double? =
        context.getSharedPreferences(PHEV, Context.MODE_PRIVATE).getFloat("car_$carId", -1f).takeIf { it > 0 }?.toDouble()

    fun setPhevGasLitresPer100(context: Context, carId: Long, value: Double?) =
        context.getSharedPreferences(PHEV, Context.MODE_PRIVATE).edit { putFloat("car_$carId", value?.toFloat() ?: -1f) }
}
