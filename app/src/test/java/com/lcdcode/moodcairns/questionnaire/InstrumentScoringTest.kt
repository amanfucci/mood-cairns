package com.lcdcode.moodcairns.questionnaire

import java.io.File
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

internal fun issFixture(): FrozenInstrument {
    val name = "src/main/assets/questionnaires/iss-v2-en.json"
    val asset = listOf(File(name), File("app/$name")).first(File::isFile)
    return FrozenInstrument.read(asset.readText())
}

class InstrumentScoringTest {
    private val iss = issFixture().instrument

    @Test
    fun issEndpointsAndOneHotMembership() {
        assertEquals(listOf(0.0, 0.0, 0.0, 0.0), calculate(iss, iss.items.associate { it.id to 0 }))
        assertEquals(listOf(500.0, 300.0, 500.0, 200.0), calculate(iss, iss.items.associate { it.id to 100 }))
        assertEquals(Pattern.DEPRESSIVE, Scoring.classify(iss, Scoring.calculate(iss, iss.items.associate { it.id to 0 })))
        val expectedMetrics = listOf(2, 2, 1, 2, 1, 0, 3, 0, 3, 0, 2, 0, 0, 2, 1)
        for (i in 1..15) {
            val vector = iss.items.associate { it.id to if (it.id == "q$i") 100 else 0 }
            assertEquals(List(4) { if (it == expectedMetrics[i - 1]) 100.0 else 0.0 }, calculate(iss, vector))
        }
        assertEquals((0..100 step 10).toList(), iss.format(iss.items.first()).choices.toList())
        assertEquals(15, iss.items.size)
    }

    @Test
    fun issThresholdAndRealizableBoundaries() {
        val belowBoth = Pattern.DEPRESSIVE
        val aboveBoth = Pattern.MANIC_HYPOMANIC
        assertEquals(belowBoth, Scoring.issPattern(154.0, 124.0))
        assertEquals(Pattern.EUTHYMIC, Scoring.issPattern(154.0, 125.0))
        assertEquals(Pattern.MIXED, Scoring.issPattern(155.0, 124.0))
        assertEquals(aboveBoth, Scoring.issPattern(155.0, 125.0))
        for ((activation, wellBeing, expected) in listOf(
            Triple(150, 120, belowBoth), Triple(150, 130, Pattern.EUTHYMIC),
            Triple(160, 120, Pattern.MIXED), Triple(160, 130, aboveBoth),
        )) {
            val vector = iss.items.associate { it.id to 0 } +
                mapOf("q6" to 100, "q8" to activation - 100, "q3" to 100, "q5" to wellBeing - 100)
            assertEquals(expected, Scoring.classify(iss, Scoring.calculate(iss, vector)))
        }
    }

    @Test
    fun digibpScoresAndMissingInputs() {
        val ids = listOf("depressed_mood", "fidgeting", "fatigue", "irritability", "increased_energy", "rapid_speech")
        val plan = fixture(ids, 0, 3, ResearchScoringPlans.digiBp)
        assertEquals(listOf(0.0, 0.0), calculate(plan, ids.associateWith { 0 }))
        assertEquals(listOf(21.0, 15.0), calculate(plan, ids.associateWith { 3 }))
        assertEquals(listOf(3.0, 3.0), calculate(plan, ids.associateWith { if (it == "irritability") 3 else 0 }))
        val mixed = ids.zip(listOf(1, 2, 3, 1, 2, 0)).toMap()
        assertEquals(listOf(13.0, 5.0), calculate(plan, mixed))
        assertEquals(listOf(null, 5.0), calculate(plan, mixed - "fatigue"))
        assertEquals(listOf(null, 5.0), calculate(plan, mixed + ("fatigue" to null)))
    }

    @Test
    fun panasEndPointsAndItemMembership() {
        val ids = (1..20).map { "q$it" }
        val plan = fixture(ids, 1, 5, ResearchScoringPlans.panas)
        assertEquals(listOf(10.0, 10.0), calculate(plan, ids.associateWith { 1 }))
        assertEquals(listOf(50.0, 50.0), calculate(plan, ids.associateWith { 5 }))
        val negative = setOf(2, 4, 6, 7, 8, 11, 13, 15, 18, 20)
        for (i in 1..20) {
            val oneHot = ids.associateWith { if (it == "q$i") 5 else 1 }
            val expected = if (i in negative) listOf(10.0, 14.0) else listOf(14.0, 10.0)
            assertEquals(expected, calculate(plan, oneHot))
        }
    }

    @Test
    fun wilhelmSchoebiAdaptationAndPerItemPolarity() {
        val ids = listOf("valence1", "valence2", "energy1", "energy2", "calm1", "calm2")
        val plan = fixture(ids, 0, 5, ResearchScoringPlans.momentaryMood05)
        val favorable = mapOf("valence1" to 5, "valence2" to 5, "energy1" to 5, "energy2" to 5, "calm1" to 0, "calm2" to 0)
        val unfavorable = favorable.mapValues { 5 - it.value }
        assertEquals(listOf(5.0, 5.0, 5.0), calculate(plan, favorable))
        assertEquals(listOf(0.0, 0.0, 0.0), calculate(plan, unfavorable))
        for ((i, id) in ids.withIndex()) {
            val oriented = unfavorable + (id to favorable.getValue(id))
            assertEquals(List(3) { if (it == i / 2) 2.5 else 0.0 }, calculate(plan, oriented))
        }
        assertEquals(listOf(5.0, 5.0, null), calculate(plan, favorable - "calm1"))
        val reverse = fixture(listOf("a", "b"), 0, 5,
            listOf(Metric("synthetic", "Fixture", Operation.MEAN, 0.0, 5.0, listOf(Term("a"), Term("b", reverse = true)))))
        assertEquals(listOf(1.0), calculate(reverse, mapOf("a" to 1, "b" to 4)))
        assertEquals(5, reverse.format(reverse.items.first()).reverse(0))
        assertEquals(0, reverse.format(reverse.items.first()).reverse(5))
    }

    @Test
    fun malformedDefinitionsAndClinicalClaimsFailClosed() {
        assertThrows(IllegalArgumentException::class.java) {
            iss.copy(items = iss.items + iss.items.first()).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            iss.copy(scores = listOf(iss.scores.first().copy(max = 499.0))).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            val metric = iss.scores.first().copy(terms = listOf(Term("unknown")))
            iss.copy(scores = listOf(metric)).validate()
        }
        assertThrows(IllegalArgumentException::class.java) {
            Scoring.calculate(iss, mapOf("q1" to 5))
        }
        assertThrows(SerializationException::class.java) {
            FrozenInstrument.read(issFixture().snapshot.replaceFirst("{", """{"script":"anything","""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            iss.copy(instrumentId = "local.impostor", releaseStatus = ReleaseStatus.EXPERIMENTAL).validate()
        }
        assertFalse(com.lcdcode.moodcairns.data.assessment.isLocalPack(issFixture()))
    }

    @Test
    fun oldSnapshotHashAndScoresSurviveANewVersion() {
        val previous = issFixture()
        val syntheticUpdate = iss.copy(definitionVersion = "fixture-next",
            items = iss.items.map { if (it.order == 1) it.copy(text = "Synthetic replacement") else it })
        val new = FrozenInstrument.read(Json.encodeToString(Instrument.serializer(), syntheticUpdate))
        assertNotEquals(previous.hash, new.hash)
        assertEquals(previous, FrozenInstrument.read(previous.snapshot))
        assertEquals(listOf(0.0, 0.0, 500.0, 0.0),
            calculate(FrozenInstrument.read(previous.snapshot).instrument,
                previous.instrument.items.associate { it.id to if (it.id in listOf("q1", "q2", "q4", "q11", "q14")) 100 else 0 }))
    }

    private fun calculate(instrument: Instrument, answers: Map<String, Int?>) =
        Scoring.calculate(instrument, answers).map { it.value }

    private fun fixture(ids: List<String>, min: Int, max: Int, metrics: List<Metric>): Instrument =
        iss.copy(
            instrumentId = "fixture", definitionVersion = "1", scoringVersion = "1", classifier = null,
            releaseStatus = ReleaseStatus.TEST_ONLY,
            responseFormats = mapOf("main" to ResponseFormat(ResponseType.DISCRETE, min, max, 1)),
            items = ids.mapIndexed { i, id -> Item(id, i + 1, "Synthetic item ${i + 1}", "main") },
            scores = metrics,
        ).also(Instrument::validate)
}
