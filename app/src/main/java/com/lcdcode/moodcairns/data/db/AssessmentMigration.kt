package com.lcdcode.moodcairns.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val ASSESSMENT_7_TO_8 = listOf(
    """CREATE TABLE IF NOT EXISTS instrument_definition (
        hash TEXT NOT NULL PRIMARY KEY, instrumentId TEXT NOT NULL, definitionVersion TEXT NOT NULL,
        scoringVersion TEXT NOT NULL, locale TEXT NOT NULL, translationVersion TEXT NOT NULL, snapshot TEXT NOT NULL)""",
    """CREATE UNIQUE INDEX IF NOT EXISTS index_instrument_definition_instrumentId_definitionVersion_scoringVersion_locale_translationVersion
        ON instrument_definition (instrumentId, definitionVersion, scoringVersion, locale, translationVersion)""",
    """CREATE TABLE IF NOT EXISTS instrument_preference (
        instrumentId TEXT NOT NULL PRIMARY KEY, enabled INTEGER NOT NULL, showPattern INTEGER NOT NULL, reminders INTEGER NOT NULL, localDefinitionHash TEXT, quietStartMinute INTEGER, quietEndMinute INTEGER)""",
    """CREATE TABLE IF NOT EXISTS assessment_schedule (
        id TEXT NOT NULL PRIMARY KEY, instrumentId TEXT NOT NULL, revision INTEGER NOT NULL, enabled INTEGER NOT NULL,
        days INTEGER NOT NULL, startMinute INTEGER NOT NULL, endMinute INTEGER NOT NULL, randomize INTEGER NOT NULL)""",
    "CREATE INDEX IF NOT EXISTS index_assessment_schedule_instrumentId ON assessment_schedule (instrumentId)",
    """CREATE TABLE IF NOT EXISTS prompt_occurrence (
        id TEXT NOT NULL PRIMARY KEY, scheduleId TEXT NOT NULL, revision INTEGER NOT NULL, protocolDay TEXT NOT NULL,
        zone TEXT NOT NULL, windowStart INTEGER NOT NULL, windowEnd INTEGER NOT NULL, fireAt INTEGER NOT NULL,
        status TEXT NOT NULL, FOREIGN KEY (scheduleId) REFERENCES assessment_schedule (id) ON UPDATE NO ACTION ON DELETE NO ACTION)""",
    """CREATE UNIQUE INDEX IF NOT EXISTS index_prompt_occurrence_scheduleId_revision_protocolDay
        ON prompt_occurrence (scheduleId, revision, protocolDay)""",
    "CREATE INDEX IF NOT EXISTS index_prompt_occurrence_fireAt_status ON prompt_occurrence (fireAt, status)",
    """CREATE TABLE IF NOT EXISTS assessment_session (
        id TEXT NOT NULL PRIMARY KEY, definitionHash TEXT NOT NULL, createdAt INTEGER NOT NULL, referenceAt INTEGER NOT NULL,
        startedAt INTEGER NOT NULL, completedAt INTEGER, completionZone TEXT, completionOffsetSeconds INTEGER, completionLocalDate TEXT, zone TEXT NOT NULL, offsetSeconds INTEGER NOT NULL, localDate TEXT NOT NULL, recallStart INTEGER,
        recallEnd INTEGER, occurrenceId TEXT, source TEXT NOT NULL, originalSource TEXT, status TEXT NOT NULL,
        referenceConfirmed INTEGER NOT NULL, revision INTEGER NOT NULL, note TEXT, pattern TEXT, revisionTrail TEXT,
        FOREIGN KEY (definitionHash) REFERENCES instrument_definition (hash) ON UPDATE NO ACTION ON DELETE NO ACTION,
        FOREIGN KEY (occurrenceId) REFERENCES prompt_occurrence (id) ON UPDATE NO ACTION ON DELETE NO ACTION)""",
    "CREATE UNIQUE INDEX IF NOT EXISTS index_assessment_session_occurrenceId ON assessment_session (occurrenceId)",
    "CREATE INDEX IF NOT EXISTS index_assessment_session_definitionHash_referenceAt ON assessment_session (definitionHash, referenceAt)",
    "CREATE INDEX IF NOT EXISTS index_assessment_session_localDate ON assessment_session (localDate)",
    """CREATE TABLE IF NOT EXISTS assessment_answer (
        sessionId TEXT NOT NULL, itemId TEXT NOT NULL, value INTEGER, editedAt INTEGER NOT NULL,
        PRIMARY KEY (sessionId, itemId),
        FOREIGN KEY (sessionId) REFERENCES assessment_session (id) ON UPDATE NO ACTION ON DELETE CASCADE)""",
    """CREATE TABLE IF NOT EXISTS assessment_score (
        sessionId TEXT NOT NULL, scoringVersion TEXT NOT NULL, metricId TEXT NOT NULL, definitionHash TEXT NOT NULL,
        value REAL, min REAL NOT NULL, max REAL NOT NULL, PRIMARY KEY (sessionId, scoringVersion, metricId),
        FOREIGN KEY (sessionId) REFERENCES assessment_session (id) ON UPDATE NO ACTION ON DELETE CASCADE)""",
    """CREATE TABLE IF NOT EXISTS assessment_tag (
        sessionId TEXT NOT NULL, tagId INTEGER NOT NULL, PRIMARY KEY (sessionId, tagId),
        FOREIGN KEY (sessionId) REFERENCES assessment_session (id) ON UPDATE NO ACTION ON DELETE CASCADE,
        FOREIGN KEY (tagId) REFERENCES tag (id) ON UPDATE NO ACTION ON DELETE CASCADE)""",
    "CREATE INDEX IF NOT EXISTS index_assessment_tag_tagId ON assessment_tag (tagId)",
)

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) = ASSESSMENT_7_TO_8.forEach(db::execSQL)
}

internal const val ASSESSMENT_8_TO_9 =
    "ALTER TABLE assessment_schedule ADD COLUMN archived INTEGER NOT NULL DEFAULT 0"

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) = db.execSQL(ASSESSMENT_8_TO_9)
}
