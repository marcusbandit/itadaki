package mihon.bandit.export

// Process.ROOT_UID and Process.SHELL_UID, public only from API 29
private const val ROOT_UID = 0
private const val SHELL_UID = 2000

/** Whether [uid] is adb's shell, or root, rather than an app. */
internal fun isAdbCaller(uid: Int): Boolean = uid == SHELL_UID || uid == ROOT_UID
