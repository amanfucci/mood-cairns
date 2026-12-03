package com.lcdcode.moodcairns.backup

import android.net.Uri
import androidx.room.withTransaction
import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import com.lcdcode.moodcairns.work.PromptScheduler
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

enum class MergeChoice { Ask, KeepLocal, UseBackup }
enum class AssessmentMergeResult { Merged, Conflict, MissingTags, Failure }

/** Merges assessment history only. Existing reminder and legacy configuration stays local. */
class AssessmentMerge @Inject constructor(
    private val reader: BackupFileReader,
    private val serializer: BackupSerializer,
    private val holder: MoodDatabaseHolder,
    private val clock: Clock,
    private val scheduler: PromptScheduler,
) {
    suspend fun import(uri: Uri, secret: CharArray, choice: MergeChoice): AssessmentMergeResult {
        return try {
            val file = serializer.toEntities(serializer.parse(reader.readText(uri), secret))
            val payload = file.assessments ?: return AssessmentMergeResult.Failure
            val db = holder.database()
            db.withTransaction {
                val dao = db.assessmentDao()
                val local = dao.backup()
                val localTags = db.tagDao().observeAll().first()
                val destinationTags = localTags.associateBy { it.categoryId to it.name }
                val sourceTags = file.tags.associateBy { it.id }
                val importedTags = payload.tags.map { link ->
                    val source = sourceTags.getValue(link.tagId)
                    val target = destinationTags[source.categoryId to source.name]
                    if (target == null) throw UnmappedAssessmentTag()
                    link.copy(tagId = target.id)
                }.distinct()
                val incoming = payload.copy(tags = importedTags)
                val changes = mergeSessions(local, incoming, choice)
                for (id in changes.remove) dao.deleteSession(id)
                val requested = changes.insert.mapTo(HashSet()) { it.id }
                val usedDefinitions = changes.insert.mapTo(HashSet()) { it.definitionHash }
                val usedOccurrences = changes.insert.mapNotNullTo(HashSet()) { it.occurrenceId }
                val usedSchedules = incoming.occurrences.filter { it.id in usedOccurrences }.mapTo(HashSet()) { it.scheduleId }
                val localDefinitions = local.definitions.associateBy { it.hash }
                for (row in incoming.definitions.filter { it.hash in usedDefinitions }) {
                    if (localDefinitions[row.hash] == null) dao.insertDefinition(row)
                    require(dao.definition(row.hash) == row)
                }
                val localSchedules = local.schedules.associateBy { it.id }
                for (row in incoming.schedules.filter { it.id in usedSchedules }) {
                    val existing = localSchedules[row.id]
                    if (existing == null) {
                        dao.insertSchedule(row.copy(enabled = false))
                    } else {
                        require(existing.instrumentId == row.instrumentId)
                        if (row.revision > existing.revision) dao.updateSchedule(existing.copy(revision = row.revision))
                    }
                }
                val localOccurrences = local.occurrences.associateBy { it.id }
                for (row in incoming.occurrences.filter { it.id in usedOccurrences }) {
                    val other = localOccurrences[row.id]
                    val historical = if (row.status.active && row.fireAt <= clock.millis()) {
                        row.copy(status = OccurrenceStatus.EXPIRED)
                    } else if (row.status.active) {
                        row.copy(status = OccurrenceStatus.CANCELLED)
                    } else row
                    if (other == null) {
                        dao.insertOccurrence(historical)
                    } else {
                        require(other.scheduleId == row.scheduleId && other.revision == row.revision &&
                            other.protocolDay == row.protocolDay)
                        if (choice == MergeChoice.UseBackup) dao.updateOccurrence(historical)
                    }
                }
                changes.insert.forEach {
                    dao.insertSession(it.copy(source = SessionSource.IMPORT, originalSource = it.originalSource ?: it.source))
                }
                incoming.answers.filter { it.sessionId in requested }.forEach { dao.saveAnswer(it) }
                dao.insertScores(incoming.scores.filter { it.sessionId in requested })
                dao.insertTags(incoming.tags.filter { it.sessionId in requested })
            }
            scheduler.scheduleNow()
            AssessmentMergeResult.Merged
        } catch (e: CancellationException) {
            throw e
        } catch (_: AssessmentConflict) {
            AssessmentMergeResult.Conflict
        } catch (_: UnmappedAssessmentTag) {
            AssessmentMergeResult.MissingTags
        } catch (_: Exception) {
            AssessmentMergeResult.Failure
        }
    }
}

private class AssessmentConflict : Exception()
private class UnmappedAssessmentTag : Exception()
internal data class SessionMerge(val remove: Set<String>, val insert: List<AssessmentSession>)

internal fun mergeSessions(local: AssessmentBackup, incoming: AssessmentBackup, choice: MergeChoice): SessionMerge {
    val remove = mutableSetOf<String>()
    val insert = mutableListOf<AssessmentSession>()
    val byId = local.sessions.associateBy { it.id }
    val byOccurrence = local.sessions.filter { it.occurrenceId != null }.associateBy { it.occurrenceId }
    val localContent = local.contentsBySession()
    val incomingContent = incoming.contentsBySession()
    for (row in incoming.sessions) {
        val existing = byId[row.id]
        val competing = byOccurrence[row.occurrenceId]
        val conflictingOccurrence = competing != null && competing.id != row.id
        val conflictingId = existing != null && localContent[row.id] != incomingContent[row.id]
        if (conflictingId || conflictingOccurrence) {
            when (choice) {
                MergeChoice.Ask -> throw AssessmentConflict()
                MergeChoice.KeepLocal -> continue
                MergeChoice.UseBackup -> {
                    if (existing != null) remove.add(existing.id)
                    if (competing != null) remove.add(competing.id)
                }
            }
        }
        if (existing == null || conflictingId || conflictingOccurrence) insert.add(row)
    }
    return SessionMerge(remove, insert)
}

private data class SessionContent(
    val session: AssessmentSession,
    val answers: Set<AssessmentAnswer>,
    val scores: Set<AssessmentScore>,
    val tags: Set<AssessmentTag>,
)

private fun AssessmentBackup.contentsBySession(): Map<String, SessionContent> {
    val answersBySession = answers.groupBy { it.sessionId }
    val scoresBySession = scores.groupBy { it.sessionId }
    val tagsBySession = tags.groupBy { it.sessionId }
    return sessions.associate {
        val canonical = it.copy(source = it.originalSource ?: it.source, originalSource = null)
        it.id to SessionContent(canonical, answersBySession[it.id].orEmpty().toSet(),
            scoresBySession[it.id].orEmpty().toSet(), tagsBySession[it.id].orEmpty().toSet())
    }
}
