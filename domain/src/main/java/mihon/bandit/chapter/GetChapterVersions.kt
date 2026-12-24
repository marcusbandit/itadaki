package mihon.bandit.chapter

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

@Inject
class GetChapterVersions(
    private val repository: ChapterVersionRepository,
) {

    /** Every version of the chapters that Updates lists as uploaded after [after], again whenever a chapter changes. */
    fun subscribeForUpdates(after: Instant): Flow<VersionCandidates> {
        return repository.subscribeVersionsOfUpdates(after)
    }
}
