package com.lcdcode.moodcairns.backup

import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.questionnaire.issFixture
import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AssessmentBackupTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val fixture = issFixture()
    private val id = "91872c69-49c3-4afa-a9cf-a8c0f30235d7"
    private val reference = Instant.parse("2026-03-29T13:00:00Z").toEpochMilli()
    private val entry = AssessmentSession(
        id = id, definitionHash = fixture.hash, createdAt = reference, referenceAt = reference,
        completedAt = reference + 1300, completionZone = "Europe/Rome", completionOffsetSeconds = 7200,
        completionLocalDate = "2026-03-29", zone = "Europe/Rome", offsetSeconds = 7200, localDate = "2026-03-29",
        recallStart = reference - 86_400_000L, recallEnd = reference, occurrenceId = null,
        source = SessionSource.MANUAL, status = SessionStatus.COMPLETE,
    )
    private val payload = AssessmentBackup(
        definitions = listOf(fixture.toRow()), sessions = listOf(entry),
        answers = (1..15).map { AssessmentAnswer(entry.id, "q$it", 100, reference) },
        scores = listOf(
            score("activation", 500.0), score("well_being", 300.0),
            score("perceived_conflict", 500.0), score("depression_index", 200.0),
        ),
    )
    private val full = BackupFile(4, "2026-03-29T13:00:00Z", "fixture", emptyList(), emptyList(),
        emptyList(), assessments = payload)

    @Test
    fun authenticatedRoundTripAndFailures() {
        val secret = "synthetic-passphrase".toCharArray()
        val envelopes = EnvelopeCodec(json)
        val raw = envelopes.encrypt(json.encodeToString(BackupFile.serializer(), full), secret, 1000)
        assertFalse(raw.contains(fixture.hash))
        val decrypted = envelopes.decrypt(raw, secret).decodeToString()
        val decoder = BackupContentsDecoder(json)
        val decoded = decoder.forFullRestore(decoder.parseObject(decrypted))
        assertEquals(full, decoded)
        assertNotNull(decoded.assessments?.also { it.validate(emptySet()) })
        val wrong = assertThrows(BackupImportException::class.java) {
            envelopes.decrypt(raw, "wrong passphrase".toCharArray())
        }
        assertEquals(ImportError.WrongSecretOrCorrupt, wrong.error)
        val envelope = json.decodeFromString(EncryptedBackup.serializer(), raw)
        val ciphertext = java.util.Base64.getDecoder().decode(envelope.ciphertext)
        ciphertext[0] = (ciphertext[0].toInt() xor 1).toByte()
        val corrupt = json.encodeToString(EncryptedBackup.serializer(),
            envelope.copy(ciphertext = java.util.Base64.getEncoder().encodeToString(ciphertext)))
        assertEquals(ImportError.WrongSecretOrCorrupt, assertThrows(BackupImportException::class.java) {
            envelopes.decrypt(corrupt, secret)
        }.error)
    }

    @Test
    fun rejectsInvalidScoresDefinitionsAndMissingV4Payload() {
        assertThrows(IllegalArgumentException::class.java) {
            payload.copy(scores = payload.scores.map { it.copy(value = 0.0) }).validate(emptySet())
        }
        assertThrows(IllegalArgumentException::class.java) {
            payload.copy(definitions = listOf(fixture.toRow().copy(snapshot = "{}"))).validate(emptySet())
        }
        val decoder = BackupContentsDecoder(json)
        assertThrows(BackupImportException::class.java) {
            val raw = json.encodeToString(BackupFile.serializer(), full.copy(assessments = null))
            decoder.forFullRestore(decoder.parseObject(raw))
        }
    }

    @Test
    fun scheduleDeletionDefaultsOffInV4AndRoundTripsInV5() {
        val schedule = AssessmentSchedule(id, "iss", 1, false, 127, 60, 120, false)
        val decoder = BackupContentsDecoder(json)
        fun roundTrip(file: BackupFile): BackupFile {
            val encoded = json.encodeToString(BackupFile.serializer(), file)
            return decoder.forFullRestore(decoder.parseObject(encoded))
        }

        val old = full.copy(assessments = payload.copy(schedules = listOf(schedule)))
        assertFalse(roundTrip(old).assessments!!.schedules.single().archived)
        val deleted = schedule.copy(archived = true)
        val current = old.copy(schemaVersion = BackupFile.CURRENT_VERSION,
            assessments = payload.copy(schedules = listOf(deleted)), abcEntries = emptyList())
        assertEquals(deleted, roundTrip(current).assessments!!.schedules.single())
    }

    @Test
    fun mergeDeduplicatesAndRequiresExplicitConflictChoice() {
        val provenance = entry.copy(source = SessionSource.IMPORT, originalSource = SessionSource.MANUAL)
        assertEquals(SessionMerge(emptySet(), emptyList()), mergeSessions(payload, payload.copy(sessions = listOf(provenance)),
            MergeChoice.Ask))
        val edited = payload.copy(sessions = listOf(entry.copy(note = "Synthetic changed context")))
        assertThrows(Exception::class.java) { mergeSessions(payload, edited, MergeChoice.Ask) }
        assertEquals(SessionMerge(emptySet(), emptyList()), mergeSessions(payload, edited, MergeChoice.KeepLocal))
        assertEquals(SessionMerge(setOf(id), edited.sessions), mergeSessions(payload, edited, MergeChoice.UseBackup))
    }

    @Test
    fun researchCsvEscapesQuotingAndFormulaInputs() {
        assertEquals("\"' =SUM(1,2)\"", assessmentCsvCell(" =SUM(1,2)"))
        assertEquals("\"'-2\"", assessmentCsvCell("-2"))
        assertEquals("\"-2\"", assessmentCsvCell("-2", numeric = true))
        assertEquals("\"A \"\"quoted\"\" note\"", assessmentCsvCell("A \"quoted\" note"))
    }

    private fun score(metric: String, max: Double) = AssessmentScore(
        id, fixture.instrument.scoringVersion, metric, fixture.hash, max, 0.0, max,
    )
}
