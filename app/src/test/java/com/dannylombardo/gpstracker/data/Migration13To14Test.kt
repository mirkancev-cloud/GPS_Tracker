package com.dannylombardo.gpstracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Checks migration 13 -> 14 against the schema Room exports for version 14, like [Migration11To12Test]. */
class Migration13To14Test {

    private val schema: JSONObject? = File("schemas/com.dannylombardo.gpstracker.data.AppDatabase/14.json")
        .takeIf { it.isFile }?.let { JSONObject(it.readText()).getJSONObject("database") }

    private fun entity(table: String): JSONObject {
        val entities = schema!!.getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == table }
    }

    @Test
    fun newTablesMatchRoom() {
        assumeTrue(schema != null)
        assertEquals(14, schema!!.getInt("version"))
        val created = AppDatabase.MIGRATION_13_14_SQL.filter { it.startsWith("CREATE TABLE") }
        val tables = listOf("charges", "tire_sets", "tire_treads", "incomes", "household_drivers")
        for (table in tables) {
            val expected = entity(table).getString("createSql").replace("\${TABLE_NAME}", table)
            assertTrue("$table: expected $expected", expected in created)
        }
        assertEquals(tables.size, created.size)
    }

    @Test
    fun newColumnsMatchTheEntities() {
        assumeTrue(schema != null)
        val added = AppDatabase.MIGRATION_13_14_SQL.filter { it.startsWith("ALTER TABLE") }.map { it.split(" ") }
        assertEquals(3, added.size)
        for (parts in added) {
            val fields = entity(parts[2]).getJSONArray("fields")
            val f = (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == parts[5] }
            assertEquals(parts[5], parts[6], f.getString("affinity"))
            assertFalse(parts[5], f.getBoolean("notNull"))
        }
    }
}
