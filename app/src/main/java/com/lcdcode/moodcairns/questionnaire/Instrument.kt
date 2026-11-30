package com.lcdcode.moodcairns.questionnaire

import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class ReleaseStatus { READY, BLOCKED_RIGHTS, BLOCKED_SOURCE, EXPERIMENTAL, RETIRED, TEST_ONLY }

@Serializable
enum class Recall { PAST_24_HOURS, MOMENTARY, UNKNOWN }

@Serializable
enum class ResponseType { DISCRETE, ORDINAL, BIPOLAR }

@Serializable
enum class Operation { SUM, WEIGHTED_SUM, MEAN }

@Serializable
enum class Classifier { ISS_BAUER_2000 }

@Serializable
enum class Pattern { EUTHYMIC, DEPRESSIVE, MANIC_HYPOMANIC, MIXED }

@Serializable
data class Rights(val status: String, val source: String)

@Serializable
data class ResponseFormat(
    val type: ResponseType,
    val min: Int,
    val max: Int,
    val step: Int,
    val anchors: Map<Int, String> = emptyMap(),
) {
    val choices get() = min..max step step
    fun accepts(value: Int) = value in choices
    fun reverse(value: Int) = min + max - value
}

@Serializable
data class Item(
    val id: String,
    val order: Int,
    val text: String,
    val response: String,
    val required: Boolean = true,
)

@Serializable
data class Term(val itemId: String, val weight: Int = 1, val reverse: Boolean = false)

@Serializable
data class Metric(
    val id: String,
    val title: String,
    val method: Operation,
    val min: Double,
    val max: Double,
    val terms: List<Term>,
    val interpretation: String? = null,
) {
    fun aggregate(weighted: List<Double>): Double =
        if (method == Operation.MEAN) weighted.average() else weighted.sum()
}

@Serializable
data class Instrument(
    val schemaVersion: Int,
    val instrumentId: String,
    val definitionVersion: String,
    val scoringVersion: String,
    val locale: String,
    val translationVersion: String,
    val title: String,
    val recall: Recall,
    val instructions: String,
    val citations: List<String>,
    val population: String,
    val limitations: String,
    val cadence: Int,
    val releaseStatus: ReleaseStatus,
    val rights: Rights,
    val responseFormats: Map<String, ResponseFormat>,
    val items: List<Item>,
    val scores: List<Metric>,
    val classifier: Classifier? = null,
) {
    fun format(item: Item): ResponseFormat = responseFormats.getValue(item.response)

    fun validate() {
        require(schemaVersion == 1)
        require(listOf(instrumentId, definitionVersion, scoringVersion, locale, translationVersion)
            .all { it.matches(Regex("[a-zA-Z0-9._-]{1,80}")) })
        require(listOf(title, instructions, population, limitations, rights.status, rights.source).none(String::isBlank))
        require(cadence in 0..24 && citations.isNotEmpty() && citations.all { it.startsWith("https://") })
        require(responseFormats.isNotEmpty() && items.size in 1..100 && scores.size in 1..40)
        responseFormats.values.forEach { format ->
            require(format.min in -1000..999 && format.max in (format.min + 1)..1000)
            require(format.step > 0 && (format.max - format.min) % format.step == 0 && format.choices.count() <= 101)
            require(format.anchors.all { (value, label) -> format.accepts(value) && label.isNotBlank() })
            if (format.type == ResponseType.BIPOLAR) {
                require(format.anchors.keys == setOf(format.min, format.max))
                require(format.anchors[format.min] != format.anchors[format.max])
            }
            if (format.type == ResponseType.ORDINAL) require(format.anchors.keys == format.choices.toSet())
        }
        val byId = items.associateBy(Item::id)
        require(byId.size == items.size && items.map(Item::order) == (1..items.size).toList())
        require(items.all { it.id.isNotBlank() && it.text.isNotBlank() && it.response in responseFormats })
        require(scores.map(Metric::id).distinct().size == scores.size)
        scores.forEach { metric ->
            require(metric.id.isNotBlank() && metric.title.isNotBlank() && metric.terms.isNotEmpty())
            require(metric.terms.map(Term::itemId).distinct().size == metric.terms.size)
            val bounds = metric.terms.map { term ->
                require(term.weight in 1..100 && (metric.method == Operation.WEIGHTED_SUM || term.weight == 1))
                val format = format(requireNotNull(byId[term.itemId]))
                (format.min * term.weight).toDouble() to (format.max * term.weight).toDouble()
            }
            require(metric.min == metric.aggregate(bounds.map { it.first }))
            require(metric.max == metric.aggregate(bounds.map { it.second }))
        }
        if (classifier != null) {
            require(instrumentId == "iss" && scoringVersion == "bauer-2000-discrete-1")
            require(scores.map(Metric::id).containsAll(listOf("activation", "well_being")))
        }
    }
}

data class FrozenInstrument(val hash: String, val snapshot: String, val instrument: Instrument) {
    companion object {
        const val MAX_BYTES = 64 * 1024
        private val json = Json { encodeDefaults = true }

        fun read(raw: String): FrozenInstrument {
            require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BYTES)
            val instrument = json.decodeFromString<Instrument>(raw)
            instrument.validate()
            val canonicalInstrument = instrument.copy(
                responseFormats = instrument.responseFormats.toSortedMap().mapValues { (_, format) ->
                    format.copy(anchors = format.anchors.toSortedMap())
                },
            )
            val snapshot = json.encodeToString(Instrument.serializer(), canonicalInstrument)
            val snapshotBytes = snapshot.toByteArray(Charsets.UTF_8)
            require(snapshotBytes.size <= MAX_BYTES)
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(snapshotBytes).joinToString("") { "%02x".format(it) }
            return FrozenInstrument(hash, snapshot, canonicalInstrument)
        }
    }
}
