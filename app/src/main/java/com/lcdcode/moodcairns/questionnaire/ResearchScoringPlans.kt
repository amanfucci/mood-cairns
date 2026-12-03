package com.lcdcode.moodcairns.questionnaire

/** Published calculations for content-gated instruments. These are scoring plans only. */
object ResearchScoringPlans {
    val digiBp = listOf(
        Metric("depression", "Depression", Operation.WEIGHTED_SUM, 0.0, 21.0,
            listOf(Term("depressed_mood", 2), Term("fidgeting", 2), Term("fatigue", 2), Term("irritability"))),
        Metric("mania", "Mania", Operation.WEIGHTED_SUM, 0.0, 15.0,
            listOf(Term("increased_energy", 2), Term("rapid_speech", 2), Term("irritability"))),
    )

    // Appendix item order in Watson, Clark & Tellegen (1988).
    val panas = listOf(
        panasMetric("positive_affect", "Positive affect", listOf(1, 3, 5, 9, 10, 12, 14, 16, 17, 19)),
        panasMetric("negative_affect", "Negative affect", listOf(2, 4, 6, 7, 8, 11, 13, 15, 18, 20)),
    )

    // Endpoint orientation of the 0–5 adaptation described by Kanning & Schoebi (2016).
    val momentaryMood05 = listOf(
        Metric("valence", "Valence", Operation.MEAN, 0.0, 5.0,
            listOf(Term("valence1"), Term("valence2"))),
        Metric("energetic_arousal", "Energetic arousal", Operation.MEAN, 0.0, 5.0,
            listOf(Term("energy1"), Term("energy2"))),
        Metric("calmness", "Calmness", Operation.MEAN, 0.0, 5.0,
            listOf(Term("calm1", reverse = true), Term("calm2", reverse = true))),
    )

    private fun panasMetric(id: String, title: String, positions: List<Int>) =
        Metric(id, title, Operation.SUM, 10.0, 50.0, positions.map { Term("q$it") })
}
