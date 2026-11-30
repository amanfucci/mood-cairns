package com.lcdcode.moodcairns.data.abc

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class AbcEntryTest {
    private val draft = AbcEntry("c0ef5052-6277-4e31-b22f-20a9c8b3cb2e", 1_767_225_600_000)

    @Test
    fun emotionChoicesAreStableAndCanBeToggledIndependently() {
        val selected = draft.toggle(AbcEmotion.FEAR).toggle(AbcEmotion.JOY)
        assertEquals("JOY,FEAR", selected.emotionKeys)
        assertEquals(setOf(AbcEmotion.JOY, AbcEmotion.FEAR), selected.emotions)
        assertEquals(setOf(AbcEmotion.FEAR), selected.toggle(AbcEmotion.JOY).emotions)
        selected.validate()
    }

    @Test
    fun checkedEmotionsAndReflectionRoundTripThroughBackupSerialization() {
        val entry = draft.copy(
            activation = "Meeting started late",
            thought = "They forgot about me",
            otherEmotion = "Uneasy",
            consequence = "Stayed quiet",
            thoughtEmotionLink = "I thought I had been left out",
            supportingEvidence = "I missed the start",
            conflictingEvidence = "I was still invited",
            balancedResponse = "The change in time may explain it",
        ).toggle(AbcEmotion.SADNESS)
        val decoded = Json.decodeFromString<AbcEntry>(Json.encodeToString(AbcEntry.serializer(), entry))
        assertEquals(entry, decoded)
        decoded.validate()
    }

    @Test
    fun rejectsBlankEntriesAndInvalidBackupValues() {
        assertFalse(draft.copy(activation = "  ").hasContent())
        assertThrows(IllegalArgumentException::class.java) { draft.validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(emotionKeys = "JOY,JOY").validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(emotionKeys = "UNRECOGNIZED").validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(thought = "a".repeat(2_001)).validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(otherEmotion = "a".repeat(121)).validate() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(id = "invalid", thought = "A thought").validate() }
    }
}
