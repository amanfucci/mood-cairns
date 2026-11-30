package com.lcdcode.moodcairns.backup

import android.net.Uri
import androidx.room.withTransaction
import com.lcdcode.moodcairns.data.db.MoodDatabaseHolder
import com.lcdcode.moodcairns.data.db.ScheduleDatabase
import com.lcdcode.moodcairns.data.db.SeedTags
import com.lcdcode.moodcairns.data.entity.EntryTag
import com.lcdcode.moodcairns.data.entity.EntryValue
import java.time.Clock
import kotlinx.coroutines.CancellationException
import com.lcdcode.moodcairns.work.PromptScheduler
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportService @Inject constructor(
    private val reader: BackupFileReader,
    private val scheduleDb: ScheduleDatabase,
    private val moodHolder: MoodDatabaseHolder,
    private val serializer: BackupSerializer,
    private val clock: Clock,
    private val scheduler: PromptScheduler,
) {
    /** Authenticates and validates before replacing the encrypted mood database. */
    suspend fun importReplace(uri: Uri, secret: CharArray): ImportResult {
        val raw = try {
            reader.readText(uri)
        } catch (e: BackupImportException) {
            return ImportResult.Failure(e.error)
        }

        val entities = try {
            val file = serializer.parse(raw, secret)
            serializer.toEntities(file)
        } catch (e: BackupImportException) {
            return ImportResult.Failure(e.error)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // toEntities rejects bad timestamps, slots, etc. in a decrypted file. Its message
            // quotes the rejected value, so it is neither shown nor logged.
            return ImportResult.Failure(ImportError.Malformed(MalformedReason.CONTENTS_INVALID))
        }

        return try {
            val moodDb = moodHolder.database()
            moodDb.withTransaction {
                val abcDao = moodDb.abcEntryDao()
                // Older backups have no ABC section and must preserve local reflections.
                val abcEntries = entities.abcEntries ?: abcDao.all()
                moodDb.clearAllTables()
                abcDao.insertAll(abcEntries)
                val scaleDao = moodDb.scaleDao()
                val entryDao = moodDb.entryDao()
                val tagDao = moodDb.tagDao()
                for (s in entities.scales) scaleDao.insert(s)
                // Older backups may predate Sleep. Current backups can have no mood scales.
                if (entities.schemaVersion < BackupFile.FIRST_VERSION_WITH_ABC) {
                    scaleDao.insertSleepScaleIfMissing()
                }
                // Tags keep their original ids (like scales) so entry_tag links
                // need no remapping. v1 backups predate tags entirely; seed the
                // defaults so those users are not left with an empty tag list.
                for (t in entities.tags) tagDao.insert(t)
                if (entities.schemaVersion < 2) tagDao.insertAllIgnore(SeedTags.tags)
                moodDb.tagCategoryDao().insertAllIgnore(entities.tagCategories)
                val knownTagIds = entities.tags.map { it.id }.toSet()
                for ((entry, values, tagIds) in entities.entries) {
                    val newId = entryDao.insertEntry(entry.copy(id = 0))
                    entryDao.insertValues(
                        values.map { EntryValue(entryId = newId, scaleId = it.scaleId, value = it.value) },
                    )
                    // Drop links to tags absent from the file (hand-edited or
                    // truncated backups) instead of aborting the whole import.
                    entryDao.insertEntryTags(
                        tagIds.filter { it in knownTagIds }.map { EntryTag(entryId = newId, tagId = it) },
                    )
                }
                entities.assessments?.let { moodDb.assessmentDao().restore(it, clock.millis()) }
                // A failed legacy schedule write must also roll back mood and assessment rows.
                scheduleDb.withTransaction {
                    scheduleDb.clearAllTables()
                    val windowDao = scheduleDb.promptWindowDao()
                    for (w in entities.windows) windowDao.insert(w)
                }
            }
            scheduler.scheduleNow()
            ImportResult.Success(
                scales = entities.scales.size,
                windows = entities.windows.size,
                entries = entities.entries.size,
                tags = entities.tags.size,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Exception) {
            ImportResult.Failure(ImportError.WriteFailed(Diagnostic.of(t)))
        }
    }
}

sealed interface ImportResult {
    data class Success(
        val scales: Int,
        val windows: Int,
        val entries: Int,
        val tags: Int = 0,
    ) : ImportResult
    data class Failure(val error: ImportError) : ImportResult
}
