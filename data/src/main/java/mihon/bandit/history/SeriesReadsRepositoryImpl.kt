package mihon.bandit.history

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SeriesReadsRepositoryImpl(
    private val database: Database,
) : SeriesReadsRepository {

    override fun subscribe(): Flow<List<ChapterRead>> {
        return database.seriesReadsQueries.chapterReads(::ChapterRead).subscribeToList()
    }
}
