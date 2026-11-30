package com.lcdcode.moodcairns.questionnaire

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class CatalogEntry(
    val id: String,
    val title: String,
    val recall: Recall,
    val cadence: Int,
    val items: Int,
    val releaseStatus: ReleaseStatus,
    val source: String,
    val reason: String,
)

@Singleton
class InstrumentRegistry @Inject constructor(@ApplicationContext private val context: Context) {
    private val bundled by lazy {
        context.assets.open("questionnaires/iss-v2-en.json").bufferedReader().use {
            FrozenInstrument.read(it.readText())
        }
    }

    val available: List<FrozenInstrument> get() = listOf(bundled)

    fun isTrusted(instrument: FrozenInstrument): Boolean = available.any { it.hash == instrument.hash }

    val blocked = listOf(
        CatalogEntry(
            "mdmq-short", "Six-item momentary mood scale", Recall.MOMENTARY, 3, 6,
            ReleaseStatus.BLOCKED_RIGHTS, "https://doi.org/10.1027/1015-5759.23.4.258",
            "The exact English adaptation and redistribution rights require verification.",
        ),
        CatalogEntry(
            "digibp", "digiBP", Recall.UNKNOWN, 2, 6,
            ReleaseStatus.BLOCKED_RIGHTS, "https://pmc.ncbi.nlm.nih.gov/articles/PMC8364560/",
            "Redistribution rights for the response anchors and illustrations require verification.",
        ),
        CatalogEntry(
            "panas-moment", "PANAS (momentary)", Recall.MOMENTARY, 0, 20,
            ReleaseStatus.BLOCKED_RIGHTS, "https://pubmed.ncbi.nlm.nih.gov/3397865/",
            "Redistribution rights for the original form require verification.",
        ),
    )
}
