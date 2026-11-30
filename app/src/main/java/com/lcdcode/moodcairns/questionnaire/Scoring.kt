package com.lcdcode.moodcairns.questionnaire

data class CalculatedScore(val metric: Metric, val value: Double?)

object Scoring {
    /** Null denotes an explicit skip; an absent key denotes an unanswered item. */
    fun calculate(instrument: Instrument, answers: Map<String, Int?>): List<CalculatedScore> {
        val items = instrument.items.associateBy(Item::id)
        for ((id, value) in answers) {
            val item = requireNotNull(items[id])
            require(value == null || instrument.format(item).accepts(value))
        }
        return instrument.scores.map { metric ->
            val values = metric.terms.mapNotNull { term ->
                val value = answers[term.itemId] ?: return@mapNotNull null
                val format = instrument.format(items.getValue(term.itemId))
                val oriented = if (term.reverse) format.reverse(value) else value
                (oriented * term.weight).toDouble()
            }
            CalculatedScore(metric, metric.aggregate(values).takeIf { values.size == metric.terms.size })
        }
    }

    /** Equality follows the product specification; the discrete ISS cannot reach either cutoff. */
    fun issPattern(activation: Double, wellBeing: Double): Pattern = when {
        activation < 155 && wellBeing < 125 -> Pattern.DEPRESSIVE
        activation < 155 -> Pattern.EUTHYMIC
        wellBeing < 125 -> Pattern.MIXED
        else -> Pattern.MANIC_HYPOMANIC
    }

    fun classify(instrument: Instrument, scores: List<CalculatedScore>): Pattern? {
        return when (instrument.classifier) {
            null -> null
            Classifier.ISS_BAUER_2000 -> {
                val activation = scores.first { it.metric.id == "activation" }.value
                val wellBeing = scores.first { it.metric.id == "well_being" }.value
                if (activation == null || wellBeing == null) null else issPattern(activation, wellBeing)
            }
        }
    }
}
