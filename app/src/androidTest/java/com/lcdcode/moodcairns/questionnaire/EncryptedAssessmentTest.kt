package com.lcdcode.moodcairns.questionnaire

import android.content.ContextWrapper
import android.content.SharedPreferences
import android.net.Uri
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lcdcode.moodcairns.backup.*
import com.lcdcode.moodcairns.data.abc.AbcEntry
import com.lcdcode.moodcairns.data.abc.AbcEmotion
import com.lcdcode.moodcairns.data.assessment.*
import com.lcdcode.moodcairns.data.db.*
import com.lcdcode.moodcairns.work.AssessmentAlarmCache
import com.lcdcode.moodcairns.work.PromptScheduler
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedAssessmentTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val target = instrumentation.targetContext
    private val registry = InstrumentRegistry(target)
    private lateinit var fixtures: File
    private lateinit var context: ContextWrapper
    private lateinit var holder: MoodDatabaseHolder
    private val fixturePreferences = mutableSetOf<String>()
    private val clock = Clock.fixed(
        java.time.LocalDate.of(2026, 11, 30).atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant(),
        ZoneId.systemDefault(),
    )
    private val key = ByteArray(32) { (it + 1).toByte() }

    @Before
    fun createIsolatedDatabaseDirectory() {
        fixtures = File(target.cacheDir, "assessment-tests-${UUID.randomUUID()}")
        check(fixtures.mkdirs())
        context = object : ContextWrapper(target) {
            override fun getApplicationContext(): android.content.Context = this
            override fun getDatabasePath(name: String): File = File(fixtures, name)

            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val isolatedName = "${fixtures.name}-$name"
                fixturePreferences.add(isolatedName)
                return target.getSharedPreferences(isolatedName, mode)
            }
        }
        holder = MoodDatabaseHolder(context)
    }

    @After
    fun closeDatabase() {
        if (::holder.isInitialized) holder.close()
        fixturePreferences.forEach(target::deleteSharedPreferences)
        if (::fixtures.isInitialized) fixtures.deleteRecursively()
    }

    @Test
    fun upgradesActualUpstreamRoomSchemaInSqlCipher() = runBlocking<Unit> {
        SqlCipherLibs.load()
        val path = "${MoodDatabase::class.java.name}/7.json"
        val schema = instrumentation.context.assets.open(path).bufferedReader().use { Json.parseToJsonElement(it.readText()) }
            .jsonObject.getValue("database").jsonObject
        val factory = SupportOpenHelperFactory(rawKeyPassphrase(key))
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(MoodDatabase.NAME)
            .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    for (value in schema.getValue("entities").jsonArray) {
                        val row = value.jsonObject
                        val table = row.getValue("tableName").jsonPrimitive.content
                        db.execSQL(row.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                        for (index in row.getValue("indices").jsonArray) {
                            db.execSQL(index.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                        }
                    }
                    for (query in schema.getValue("setupQueries").jsonArray) db.execSQL(query.jsonPrimitive.content)
                    db.execSQL("INSERT INTO entry(recordedAt, slot, note) VALUES (10,'MANUAL','Synthetic legacy fixture')")
                    db.execSQL("INSERT INTO tag_category(id,label,sortOrder) VALUES ('TEST','Test',42)")
                    db.execSQL("INSERT INTO tag(name,category,sortOrder) VALUES ('Fixture','TEST',0)")
                    db.execSQL("INSERT INTO entry_tag(entryId,tagId) VALUES (1,1)")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = error("Unexpected schema")
            }).build()
        factory.create(config).use { it.writableDatabase }
        holder.open(key)
        val db = holder.database()
        assertTrue(db.assessmentDao().sessions().isEmpty())
        assertTrue(db.abcEntryDao().all().isEmpty())
        db.openHelper.readableDatabase.query("SELECT note FROM entry WHERE id=1").use {
            assertTrue(it.moveToFirst())
            assertEquals("Synthetic legacy fixture", it.getString(0))
        }
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM entry_tag").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun repeatAndConcurrentSubmissionsKeepEncryptedDataAndVersionedScores() = runBlocking<Unit> {
        holder.open(key)
        val repository = AssessmentRepository(holder, registry, clock)
        repository.setPreference("iss") { it.copy(enabled = true, showPattern = true, reminders = true) }
        val schedule = holder.database().assessmentDao().schedules().single()
        val window = repository.reconcile(emptyMap())!!.first { it.protocolDay == "2026-11-30" }
        assertEquals(schedule.id, window.scheduleId)
        val scheduled = coroutineScope {
            List(2) { async { repository.openOccurrence(window.id) } }.map { it.await() }.distinct().single()!!
        }
        repository.answer(scheduled, "q1", 10)
        holder.close()
        assertFalse(holder.isOpen())
        holder.open(key)
        assertEquals(10, holder.database().assessmentDao().answers(scheduled).single().value)
        val ids = (1..3).map {
            val id = repository.start("iss")!!
            fill(repository, id, it * 10)
            assertEquals(SubmitResult.Saved, repository.submit(id, false, false))
            id
        }
        assertEquals(3, ids.distinct().size)
        assertEquals(1, ids.map { holder.database().assessmentDao().session(it)?.localDate }.distinct().size)
        fill(repository, scheduled, 0)
        coroutineScope {
            List(2) { async { repository.submit(scheduled, false, false) } }.forEach {
                assertEquals(SubmitResult.Saved, it.await())
            }
        }
        val dao = holder.database().assessmentDao()
        assertEquals(4, dao.sessions().size)
        assertEquals(4, dao.scores(scheduled).size)
        assertEquals(Pattern.DEPRESSIVE, dao.session(scheduled)?.pattern)
        assertEquals(scheduled, repository.openOccurrence(window.id))
        val changes = registry.available.single().instrument.items.associate { it.id to 0 } + ("q1" to 10)
        assertEquals(SubmitResult.Saved, repository.revise(scheduled, changes, false))
        assertEquals(2, dao.session(scheduled)?.revision)
        assertEquals(10.0, dao.scores(scheduled).first { it.metricId == "perceived_conflict" }.value)
        assertEquals(OccurrenceStatus.COMPLETED, dao.occurrence(window.id)?.status)

        // Same engine, independent local definition and schedule, no clinical classifier.
        val synthetic = registry.available.single().instrument.copy(
            instrumentId = "local.synthetic", title = "Synthetic questionnaire",
            releaseStatus = ReleaseStatus.EXPERIMENTAL, classifier = null, recall = Recall.MOMENTARY,
            items = listOf(Item("s1", 1, "Synthetic fixture", "main")),
            scores = listOf(Metric("fixture", "Fixture", Operation.SUM, 0.0, 100.0, listOf(Term("s1")))),
        )
        repository.installLocal(FrozenInstrument.read(Json.encodeToString(Instrument.serializer(), synthetic)))
        repository.setPreference("local.synthetic") { it.copy(enabled = true, reminders = true) }
        val secondWindow = repository.reconcile(emptyMap())!!.first { it.protocolDay == "2026-11-30" }
        assertNotEquals(window.id, secondWindow.id)
        val second = repository.openOccurrence(secondWindow.id)!!
        repository.answer(second, "s1", 100)
        assertEquals(SubmitResult.Saved, repository.submit(second, false, false))
        assertNull(dao.session(second)?.pattern)
        assertEquals(listOf("fixture"), dao.scores(second).map { it.metricId })
        assertEquals(5, dao.sessions().size)

        val diskHeader = context.getDatabasePath(MoodDatabase.NAME).inputStream().use { stream ->
            ByteArray(16).also { stream.read(it) }
        }
        assertFalse(diskHeader.decodeToString().startsWith("SQLite format"))
    }

    @Test
    fun authenticatedLegacyAndNewBackupRestoreIsTransactional() = runBlocking<Unit> {
        holder.open(key)
        val repository = AssessmentRepository(holder, registry, clock)
        val scheduleDb = Room.inMemoryDatabaseBuilder(context, ScheduleDatabase::class.java).build()
        try {
            val windowDao = scheduleDb.promptWindowDao()
            val serializer = BackupSerializer(holder, windowDao)
            val scheduler = PromptScheduler(context, repository, AssessmentAlarmCache(context))
            val importer = ImportService(BackupFileReader(context), scheduleDb, holder, serializer, clock, scheduler)
            val legacyJson = """{"schemaVersion":1,"exportedAt":"2026-11-30T00:00:00Z","appVersion":"fixture","scales":[{"id":1,"name":"Fixture","minValue":0,"maxValue":9,"step":1,"colorArgb":0,"isBuiltIn":false,"archived":false,"sortOrder":0}],"promptWindows":[],"entries":[{"id":1,"recordedAt":"2026-11-30T19:00:00Z","slot":"MANUAL","promptWindowId":null,"note":"Synthetic old entry","values":[{"scaleId":1,"value":6.0}]}]}"""
            val file = File(fixtures, "backup-fixture.enc")
            val uri = Uri.fromFile(file)
            val envelopes = EnvelopeCodec(Json)
            val abc = holder.database().abcEntryDao()
            val reflection = AbcEntry(UUID.randomUUID().toString(), clock.millis(),
                activation = "Synthetic ABC situation", thought = "Synthetic ABC thought",
                thoughtEmotionLink = "Synthetic link", balancedResponse = "Synthetic response",
            ).toggle(AbcEmotion.FEAR).toggle(AbcEmotion.RELIEF)
            abc.insert(reflection)
            file.writeText(envelopes.encrypt(legacyJson, "1234".toCharArray(), 1000))
            assertTrue(importer.importReplace(uri, "1234".toCharArray()) is ImportResult.Success)
            assertEquals(listOf(reflection), abc.all())
            val dao = holder.database().assessmentDao()
            assertTrue(dao.sessions().isEmpty())
            repository.setPreference("iss") { it.copy(enabled = true) }
            val schedule = dao.schedules().single()
            repository.deleteSchedule(schedule.id)
            scheduler.reconcileAssessments()
            val id = repository.start("iss")!!
            fill(repository, id, 100)
            assertEquals(SubmitResult.Saved, repository.submit(id, false, false))
            val secret = "fixture-secret".toCharArray()
            val encrypted = serializer.exportJson(secret)
            assertFalse(encrypted.contains(reflection.activation))
            assertEquals(listOf(reflection), serializer.parse(encrypted, secret).abcEntries)
            val edited = reflection.copy(consequence = "Synthetic edit")
            assertEquals(1, abc.update(edited))
            file.writeText(encrypted)
            val before = dao.backup()
            assertTrue(importer.importReplace(uri, "bad secret".toCharArray()) is ImportResult.Failure)
            assertEquals(before, dao.backup())
            assertEquals(listOf(edited), abc.all())
            abc.delete(reflection.id)
            assertTrue(abc.all().isEmpty())
            assertTrue(importer.importReplace(uri, secret) is ImportResult.Success)
            assertEquals(reflection, abc.find(reflection.id))
            val after = dao.backup()
            assertTrue(after.schedules.single().archived)
            val restored = before.sessions.single().copy(source = SessionSource.IMPORT, originalSource = SessionSource.MANUAL)
            assertEquals(before.copy(
                sessions = listOf(restored),
                occurrences = before.occurrences.map {
                    if (it.status.active && it.fireAt <= clock.millis()) it.copy(status = OccurrenceStatus.EXPIRED) else it
                },
            ), after)
            assertEquals(1, serializer.parse(encrypted, secret).entries.size)
            assertTrue(importer.importReplace(uri, secret) is ImportResult.Success)
            assertEquals(1, dao.sessions().size)
            file.delete()
        } finally {
            scheduleDb.close()
        }
    }

    @Test
    fun scheduleRemovalCancelsOpenPromptsAndPreservesCompletedHistory() = runBlocking<Unit> {
        holder.open(key)
        val dao = holder.database().assessmentDao()
        val repository = AssessmentRepository(holder, registry, clock)
        repository.setPreference("iss") { it.copy(enabled = true, reminders = true) }
        val original = dao.schedules().single()
        val day = clock.instant().atZone(clock.zone).toLocalDate().toString()
        val first = repository.reconcile(emptyMap())!!.first { it.protocolDay == day }
        val completed = repository.openOccurrence(first.id)!!
        fill(repository, completed, 0)
        assertEquals(SubmitResult.Saved, repository.submit(completed, false, false))

        val second = original.copy(id = UUID.randomUUID().toString())
        repository.saveSchedule(second)
        val open = repository.reconcile(emptyMap())!!.first { it.scheduleId == second.id && it.protocolDay == day }
        repository.saveSchedule(second.copy(enabled = false))
        assertEquals(OccurrenceStatus.CANCELLED, dao.occurrence(open.id)?.status)
        assertNull(repository.openOccurrence(open.id))
        assertFalse(dao.schedule(second.id)!!.archived)
        assertTrue(repository.reconcile(emptyMap())!!.none { it.scheduleId == second.id })

        repository.saveSchedule(dao.schedule(second.id)!!.copy(enabled = true))
        val reopened = repository.reconcile(emptyMap())!!.first { it.scheduleId == second.id && it.protocolDay == day }
        val draft = repository.openOccurrence(reopened.id)!!
        repository.answer(draft, "q1", 10)
        repository.deleteSchedule(second.id)
        repository.deleteSchedule(original.id)

        assertTrue(dao.schedules().all { it.archived && !it.enabled })
        assertEquals(OccurrenceStatus.CANCELLED, dao.occurrence(reopened.id)?.status)
        assertEquals(OccurrenceStatus.COMPLETED, dao.occurrence(first.id)?.status)
        assertEquals(completed, repository.openOccurrence(first.id))
        assertEquals(10, dao.answers(draft).single().value)
        assertTrue(repository.reconcile(emptyMap())!!.isEmpty())
    }

    private suspend fun fill(repository: AssessmentRepository, id: String, value: Int) {
        for (i in 1..15) repository.answer(id, "q$i", value)
    }
}
