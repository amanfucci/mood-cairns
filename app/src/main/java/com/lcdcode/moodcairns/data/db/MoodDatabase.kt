package com.lcdcode.moodcairns.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.lcdcode.moodcairns.data.abc.AbcEntry
import com.lcdcode.moodcairns.data.abc.AbcEntryDao
import com.lcdcode.moodcairns.data.assessment.AssessmentDao
import com.lcdcode.moodcairns.data.assessment.DefinitionRow
import com.lcdcode.moodcairns.data.assessment.InstrumentPreference
import com.lcdcode.moodcairns.data.assessment.AssessmentSchedule
import com.lcdcode.moodcairns.data.assessment.PromptOccurrence
import com.lcdcode.moodcairns.data.assessment.AssessmentSession
import com.lcdcode.moodcairns.data.assessment.AssessmentAnswer
import com.lcdcode.moodcairns.data.assessment.AssessmentScore
import com.lcdcode.moodcairns.data.assessment.AssessmentTag
import com.lcdcode.moodcairns.data.dao.EntryDao
import com.lcdcode.moodcairns.data.dao.ScaleDao
import com.lcdcode.moodcairns.data.dao.TagCategoryDao
import com.lcdcode.moodcairns.data.dao.TagDao
import com.lcdcode.moodcairns.data.entity.Entry
import com.lcdcode.moodcairns.data.entity.EntryTag
import com.lcdcode.moodcairns.data.entity.EntryValue
import com.lcdcode.moodcairns.data.entity.Scale
import com.lcdcode.moodcairns.data.entity.Tag
import com.lcdcode.moodcairns.data.entity.TagCategory

/**
 * SQLCipher-encrypted Room database for personal mood data: rating scales and
 * the recorded entries that reference them. Opened only after PIN/biometric
 * unlock, when [com.lcdcode.moodcairns.security.LockManager] has the DB key in
 * memory; closed on lock so the page cache is dropped.
 */
@Database(
    entities = [
        Scale::class, Entry::class, EntryValue::class, Tag::class, EntryTag::class,
        TagCategory::class,
        DefinitionRow::class, InstrumentPreference::class, AssessmentSchedule::class, PromptOccurrence::class,
        AssessmentSession::class, AssessmentAnswer::class, AssessmentScore::class, AssessmentTag::class,
        AbcEntry::class,
    ],
    version = 10,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MoodDatabase : RoomDatabase() {
    abstract fun abcEntryDao(): AbcEntryDao
    abstract fun assessmentDao(): AssessmentDao
    abstract fun scaleDao(): ScaleDao
    abstract fun entryDao(): EntryDao
    abstract fun tagDao(): TagDao
    abstract fun tagCategoryDao(): TagCategoryDao

    companion object {
        const val NAME = "mood.db"
    }
}
