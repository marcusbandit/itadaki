package mihon.bandit.library

import tachiyomi.domain.manga.model.Manga

/** Names a series by source and url, which a restore keeps, unlike its id. */
fun seriesKey(manga: Manga): String = seriesKey(manga.source, manga.url)

fun seriesKey(sourceId: Long, url: String): String = "$sourceId $url"
