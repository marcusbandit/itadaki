package mihon.feature.migration.list.models

import tachiyomi.domain.manga.model.Manga

/** The series being migrated right now, and how many of them all are done. */
data class MigrationProgress(
    val current: Manga,
    val currentSource: String,
    val target: Manga,
    val targetSource: String,
    val finished: Int,
    val total: Int,
)
