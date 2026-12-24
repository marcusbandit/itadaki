package mihon.bandit.chapter

import dev.zacsweers.metro.Inject
import kotlin.time.Instant

@Inject
class GetChapterVersions(
    private val repository: ChapterVersionRepository,
) {

    /** Every version of the chapters that Updates lists as uploaded after [after]. */
    suspend fun awaitForUpdates(after: Instant): List<ChapterVersion> {
        return repository.getVersionsOfUpdates(after)
    }
}
