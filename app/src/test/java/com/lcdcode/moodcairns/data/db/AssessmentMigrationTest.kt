package com.lcdcode.moodcairns.data.db

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class AssessmentMigrationTest {
    @Test
    fun migrationMatchesExportedSchemaAndPreservesLegacyRows() {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { migrated ->
            DriverManager.getConnection("jdbc:sqlite::memory:").use { fresh ->
                exec(migrated, "PRAGMA foreign_keys=ON")
                exec(fresh, "PRAGMA foreign_keys=ON")
                val legacy = schema(7)
                val latest = schema(9)
                install(migrated, legacy)
                install(fresh, latest)
                exec(migrated, MoodDbMigrationSql.seedScaleInsert(Seed.sleepScale))
                exec(migrated, "INSERT INTO entry(recordedAt, slot, note) VALUES (10, 'MANUAL', 'Synthetic legacy note')")
                exec(migrated, "INSERT INTO entry_value(entryId,scaleId,value) VALUES (1,1,6)")
                exec(migrated, "INSERT INTO tag_category(id,label,sortOrder) VALUES ('TEST','Test',42)")
                exec(migrated, "INSERT INTO tag(id,name,category,sortOrder,columnIndex) VALUES (100,'Fixture','TEST',0,0)")
                exec(migrated, "INSERT INTO entry_tag(entryId,tagId) VALUES (1,100)")
                for (statement in ASSESSMENT_7_TO_8) exec(migrated, statement)
                exec(migrated, ASSESSMENT_8_TO_9)
                assertEquals(1, count(migrated, "SELECT COUNT(*) FROM entry WHERE note='Synthetic legacy note'"))
                assertEquals(1, count(migrated, "SELECT COUNT(*) FROM entry_value WHERE value=6"))
                assertEquals(1, count(migrated, "SELECT COUNT(*) FROM entry_tag WHERE tagId=100"))
                assertEquals(1, count(migrated, "SELECT COUNT(*) FROM tag_category WHERE id='TEST'"))
                assertEquals(0, count(migrated, "SELECT COUNT(*) FROM assessment_session"))
                for (table in latest.map { it.getValue("tableName").jsonPrimitive.content }) {
                    for (pragma in listOf("table_info", "foreign_key_list", "index_list")) {
                        val expected = metadata(fresh, "PRAGMA $pragma('$table')")
                        val actual = metadata(migrated, "PRAGMA $pragma('$table')")
                        assertEquals("$pragma for $table", expected, actual)
                    }
                }
                val scheduledIndex = metadata(migrated, "PRAGMA index_info('index_assessment_session_occurrenceId')")
                assertFalse(scheduledIndex.isEmpty())
                assertThrows(SQLException::class.java) {
                    exec(migrated, "INSERT INTO assessment_answer VALUES ('missing','q1',0,0)")
                }
            }
        }
    }

    @Test
    fun migrationKeepsExistingScheduleVisibilityAndPromptHistory() {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
            exec(db, "PRAGMA foreign_keys=ON")
            install(db, schema(8))
            exec(db, "INSERT INTO assessment_schedule VALUES ('active','iss',1,1,127,60,120,0)")
            exec(db, "INSERT INTO assessment_schedule VALUES ('paused','iss',2,0,127,60,120,0)")
            exec(db, "INSERT INTO prompt_occurrence VALUES ('done','paused',1,'2026-11-30','UTC',100,200,100,'COMPLETED')")
            exec(db, ASSESSMENT_8_TO_9)

            assertEquals(1, count(db, "SELECT COUNT(*) FROM assessment_schedule WHERE enabled=1 AND archived=0"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM assessment_schedule WHERE enabled=0 AND archived=0"))
            assertEquals(1, count(db, "SELECT COUNT(*) FROM prompt_occurrence WHERE status='COMPLETED'"))
        }
    }

    private fun schema(version: Int): List<JsonObject> {
        val path = "schemas/com.lcdcode.moodcairns.data.db.MoodDatabase/$version.json"
        val file = listOf(File(path), File("app/$path")).first(File::isFile)
        return Json.parseToJsonElement(file.readText()).jsonObject.getValue("database").jsonObject
            .getValue("entities").jsonArray.map { it.jsonObject }
    }

    private fun install(connection: Connection, entities: List<JsonObject>) {
        for (entity in entities) {
            val table = entity.getValue("tableName").jsonPrimitive.content
            exec(connection, entity.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            for (index in entity.getValue("indices").jsonArray) {
                exec(connection, index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
        }
    }

    private fun exec(connection: Connection, sql: String) {
        connection.createStatement().use { it.execute(sql) }
    }

    private fun count(connection: Connection, sql: String): Int =
        connection.createStatement().use { statement -> statement.executeQuery(sql).use { it.next(); it.getInt(1) } }

    private fun metadata(connection: Connection, sql: String): Set<List<String?>> =
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { rows ->
                val isIndexList = sql.startsWith("PRAGMA index_list")
                buildSet {
                    while (rows.next()) add(((if (isIndexList) 2 else 1)..rows.metaData.columnCount).map(rows::getString))
                }
            }
        }
}
