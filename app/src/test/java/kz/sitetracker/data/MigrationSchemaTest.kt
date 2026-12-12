package kz.sitetracker.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kz.sitetracker.data.local.MIGRATION_1_2_SQL
import kz.sitetracker.data.local.MIGRATION_2_3_DROPS
import kz.sitetracker.data.local.MIGRATION_2_3_SQL
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards against the hand-written migration drifting from the schema Room exports for version 2. */
class MigrationSchemaTest {

    private fun entities(version: Int): Map<String, String> {
        val file = File("schemas/kz.sitetracker.data.local.AppDatabase/$version.json")
        val db = Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
        return db["entities"]!!.jsonArray.associate {
            val e = it.jsonObject
            val table = e["tableName"]!!.jsonPrimitive.content
            table to e["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)
        }
    }

    @Test
    fun migrationCreatesExactlyTheTablesAddedInVersion2() {
        val added = entities(2) - entities(1).keys
        assertEquals(setOf("weather_current", "forecast_days"), added.keys)
        assertEquals(added.values.toSet(), MIGRATION_1_2_SQL.toSet())
    }

    @Test
    fun existingTablesAreUnchanged() {
        val v1 = entities(1)
        val v2 = entities(2)
        v1.forEach { (table, sql) -> assertEquals(sql, v2[table]) }
    }

    /** Table and index statements of a schema version, exactly as Room would create them. */
    private fun statements(version: Int): Set<String> {
        val file = File("schemas/kz.sitetracker.data.local.AppDatabase/$version.json")
        val db = Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
        return db["entities"]!!.jsonArray.flatMap {
            val e = it.jsonObject
            val table = e["tableName"]!!.jsonPrimitive.content
            val create = e["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)
            val indices = e["indices"]?.jsonArray.orEmpty().map { i ->
                i.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)
            }
            listOf(create) + indices
        }.toSet()
    }

    @Test
    fun migration2To3RecreatesExactlyTheVersion3Schema() {
        assertEquals(statements(3), MIGRATION_2_3_SQL.toSet())
    }

    @Test
    fun migration2To3DropsEveryTableThatChangedOrDependsOnOne() {
        val v2 = entities(2)
        val v3 = entities(3)
        val dropped = MIGRATION_2_3_DROPS.map { it.substringAfter("EXISTS ").trim('`') }.toSet()
        val changed = v2.filter { (table, sql) -> v3[table] != sql }.keys
        assertTrue("every changed or removed v2 table must be dropped: $changed vs $dropped", dropped.containsAll(changed))
        assertTrue("children are dropped before their parent", dropped.contains("sites"))
        val order = MIGRATION_2_3_DROPS.map { it.substringAfter("EXISTS ").trim('`') }
        assertTrue(order.indexOf("weather_current") < order.indexOf("sites"))
        assertTrue(order.indexOf("forecast_days") < order.indexOf("sites"))
    }
}
