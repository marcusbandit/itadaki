package mihon.bandit.history

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SeriesReadsRepositoryImpl(
    private val database: Database,
) : SeriesReadsRepository {

    override fun subscribe(before: Instant): Flow<Map<String, SeriesReads>> {
        return database.seriesReadsQueries
            .seriesReads(before) { title, chapters, lastRead ->
                val lastReadAt = lastRead?.takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds)
                title to SeriesReads(chapters, lastReadAt)
            }
            .subscribeToList()
            .map { it.toMap() }
    }
}
