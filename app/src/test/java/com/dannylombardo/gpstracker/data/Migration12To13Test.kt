package com.dannylombardo.gpstracker.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Checks migration 12 -> 13 against the schema Room exports for version 13, like [Migration11To12Test]. */
class Migration12To13Test {

    private val schema: JSONObject? = File("schemas/com.dannylombardo.gpstracker.data.AppDatabase/13.json")
        .takeIf { it.isFile }?.let { JSONObject(it.readText()).getJSONObject("database") }

    private fun entity(table: String): JSONObject {
        val entities = schema!!.getJSONArray("entities")
        return (0 until entities.length()).map { entities.getJSONObject(it) }.single { it.getString("tableName") == table }
    }

    @Test
    fun newTablesMatchRoom() {
        assumeTrue(schema != null)
        assertEquals(13, schema!!.getInt("version"))
        val created = AppDatabase.MIGRATION_12_13_SQL.filter { it.startsWith("CREATE TABLE") }
        for (table in listOf("car_leases", "car_expenses", "glovebox")) {
            val expected = entity(table).getString("createSql").replace("\${TABLE_NAME}", table)
            assertTrue("$table: expected $expected", expected in created)
        }
        assertEquals(3, created.size)
    }

    @Test
    fun missedBeforeColumnMatchesTheEntity() {
        assumeTrue(schema != null)
        val alter = AppDatabase.MIGRATION_12_13_SQL.single { it.startsWith("ALTER TABLE") }
        assertEquals("ALTER TABLE fuel_ups ADD COLUMN missedBefore INTEGER NOT NULL DEFAULT 0", alter)
        val fields = entity("fuel_ups").getJSONArray("fields")
        val f = (0 until fields.length()).map { fields.getJSONObject(it) }.single { it.getString("columnName") == "missedBefore" }
        assertEquals("INTEGER", f.getString("affinity"))
        assertTrue(f.getBoolean("notNull"))
        assertEquals("0", f.getString("defaultValue"))
    }
}
