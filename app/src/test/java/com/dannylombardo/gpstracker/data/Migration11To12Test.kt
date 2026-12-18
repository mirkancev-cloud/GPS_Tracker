package com.dannylombardo.gpstracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Checks migration 11 -> 12 against the schema Room exports for version 12 at build time
 * (app/schemas): the new table is created exactly as Room expects it, and each new column
 * is added with the type and nullability the entities declare. Without a device there's no
 * real SQLite to run it on, so this guards the part that usually goes wrong: a typo or a
 * NOT NULL mismatch that makes Room refuse to open the upgraded database.
 */
class Migration11To12Test {

    private val schema: JSONObject? = File("schemas/com.dannylombardo.gpstracker.data.AppDatabase/12.json")
        .takeIf { it.isFile }?.let { JSONObject(it.readText()).getJSONObject("database") }

    private fun entity(table: String): JSONObject {
        val entities = schema!!.getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == table }
    }

    private fun field(table: String, column: String): JSONObject {
        val fields = entity(table).getJSONArray("fields")
        return (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == column }
    }

    @Test
    fun schemaIsVersion12() {
        assumeTrue(schema != null)
        assertEquals(12, schema!!.getInt("version"))
    }

    @Test
    fun newTableMatchesRoom() {
        assumeTrue(schema != null)
        val expected = entity("odometer_readings").getString("createSql").replace("\${TABLE_NAME}", "odometer_readings")
        assertEquals(expected, AppDatabase.MIGRATION_11_12_SQL.single { it.startsWith("CREATE TABLE") })
    }

    @Test
    fun newColumnsMatchTheEntities() {
        assumeTrue(schema != null)
        val added = AppDatabase.MIGRATION_11_12_SQL.filter { it.startsWith("ALTER TABLE") }.map {
            val parts = it.split(" ")
            Triple(parts[2], parts[5], parts[6])
        }
        assertEquals(3, added.size)
        for ((table, column, type) in added) {
            val f = field(table, column)
            assertEquals("$table.$column", type, f.getString("affinity"))
            // ALTER TABLE ... ADD COLUMN without NOT NULL: the entity field must be nullable.
            assertFalse("$table.$column", f.getBoolean("notNull"))
        }
    }
}
