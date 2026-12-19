package com.dannylombardo.gpstracker.garage

import android.content.Context
import androidx.core.content.edit
import com.dannylombardo.gpstracker.pro.Pro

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

    /** The files this covers, in the order they're written. */
    val FILES = listOf(BUDGET, WARRANTIES, VEHICLE_TYPES, PHEV)

    /** What goes in the backup for [files] (each file's keys and values): numbers and text, named "file/key". */
    fun entries(files: Map<String, Map<String, *>>): Map<String, Any> = buildMap {
        for (file in FILES) {
            files[file].orEmpty().forEach { (key, value) -> if (value is Number || value is String) put(name(file, key), value) }
        }
    }

    /**
     * What each file should hold after restoring a backup's [values]. Every file is replaced
     * outright, even by nothing: a backup's cars replace the phone's cars, so a budget or
     * vehicle type left behind would end up on whichever car now has that number. A backup
     * from before these settings existed therefore restores them as empty.
     */
    fun plan(values: Map<String, Any?>): Map<String, Map<String, Any>> {
        val byFile = values.mapNotNull { (name, value) ->
            val (file, key) = split(name) ?: return@mapNotNull null
            if (file in FILES && (value is Number || value is String)) Triple(file, key, value as Any) else null
        }.groupBy { it.first }
        return FILES.associateWith { file -> byFile[file].orEmpty().associate { it.second to it.third } }
    }

    fun export(context: Context): Map<String, Any?> =
        entries(FILES.associateWith { context.getSharedPreferences(it, Context.MODE_PRIVATE).all }) +
            // When the app was first installed, so founding-member status survives a new phone.
            listOfNotNull(Pro.firstInstall(context)?.let { name(Pro.FILE, Pro.KEY_FIRST_INSTALL) to it })

    /** Puts back what [export] saved, replacing what the phone had. */
    fun import(context: Context, values: Map<String, Any?>) {
        val plan = plan(values)
        // Never replaced, only moved earlier: the oldest install date known wins.
        Pro.rememberInstall(context, (values[name(Pro.FILE, Pro.KEY_FIRST_INSTALL)] as? Number)?.toLong())
        for (file in listOf(BUDGET, PHEV)) {
            context.getSharedPreferences(file, Context.MODE_PRIVATE).edit {
                clear()
                plan.getValue(file).forEach { (key, value) -> (value as? Number)?.let { putFloat(key, it.toFloat()) } }
            }
        }
        WarrantyPrefs.save(context, Warranty.decode(plan.getValue(WARRANTIES)["items"] as? String))
        // Through VehicleTypes itself, so screens already open see the change.
        VehicleTypes.all(context).value.orEmpty().keys.forEach { VehicleTypes.set(context, it, VehicleType.CAR) }
        VehicleType.decode(plan.getValue(VEHICLE_TYPES)).forEach { (carId, type) -> VehicleTypes.set(context, carId, type) }
    }

    /** A plug-in hybrid's L/100km when running on gas, to work out how far it went on electricity. */
    fun phevGasLitresPer100(context: Context, carId: Long): Double? =
        context.getSharedPreferences(PHEV, Context.MODE_PRIVATE).getFloat("car_$carId", -1f).takeIf { it > 0 }?.toDouble()

    fun setPhevGasLitresPer100(context: Context, carId: Long, value: Double?) =
        context.getSharedPreferences(PHEV, Context.MODE_PRIVATE).edit { putFloat("car_$carId", value?.toFloat() ?: -1f) }
}
