package com.lcdcode.moodcairns.work

import android.content.Context
import com.lcdcode.moodcairns.data.assessment.PromptOccurrence
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Device-local alarm handles only. Instrument, protocol day and all answers stay in SQLCipher. */
@Singleton
class AssessmentAlarmCache @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("assessment_alarm_handles", Context.MODE_PRIVATE)

    @Synchronized
    fun current(): List<AlarmHandle> = preferences.getString(KEY, null)?.let {
        runCatching { Json.decodeFromString<List<AlarmHandle>>(it) }.getOrNull()
    }.orEmpty()

    @Synchronized
    fun replace(occurrences: List<PromptOccurrence>, now: Long): Pair<List<AlarmHandle>, List<AlarmHandle>> {
        val old = current()
        val byId = old.associateBy { it.id }
        val projected = occurrences.mapNotNull {
            if (now >= it.windowEnd) return@mapNotNull null
            val previous = byId[it.id]?.takeIf { oldHandle -> oldHandle.planned == it.fireAt }
            if (it.fireAt < now && previous == null) return@mapNotNull null
            AlarmHandle(it.id, it.fireAt, it.windowEnd, previous?.fired == true)
        }
        check(write(projected))
        return old to projected
    }

    /** Reject alarms that were cancelled, delayed past their window, stale or already delivered. */
    @Synchronized
    fun claim(id: String, planned: Long, now: Long): Boolean {
        val rows = current()
        val row = rows.firstOrNull { it.id == id } ?: return false
        if (row.fired || row.planned != planned || now !in row.planned until row.deadline) return false
        return write(rows.map { if (it.id == id) it.copy(fired = true) else it })
    }

    private fun write(rows: List<AlarmHandle>): Boolean = preferences.edit()
        .putString(KEY, Json.encodeToString(kotlinx.serialization.builtins.ListSerializer(AlarmHandle.serializer()), rows))
        .commit()

    private companion object {
        const val KEY = "handles"
    }
}

@Serializable
data class AlarmHandle(val id: String, val planned: Long, val deadline: Long, val fired: Boolean)
