package mihon.bandit.export

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.appGraph
import okio.sink
import tachiyomi.core.common.util.system.logcat
import java.io.FileNotFoundException
import java.io.IOException

/**
 * Streams a [LibraryExport] through a pipe to adb when it opens one of [Export]'s files, so it can read the library
 * with the app closed and nothing is written to the device. The manifest lets only callers holding DUMP in, and since
 * DUMP can be granted to apps over adb and privileged apps hold it, only adb's shell or root are let through here.
 */
class ExportProvider : ContentProvider() {

    // Main runs an export only after App.onCreate has set up the app, which an incoming call can otherwise beat
    private val scope = MainScope()

    private enum class Export(val fileName: String, val mimeType: String) {
        Backup("library.tachibk", "application/octet-stream"),
        Json("library.json", "application/json"),
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!isAdbCaller(Binder.getCallingUid())) throw SecurityException("Only adb can read $uri")
        if (mode != "r") throw FileNotFoundException("$uri can only be read")
        val export = exportOf(uri) ?: throw FileNotFoundException("$uri doesn't exist")
        val (readSide, writeSide) = ParcelFileDescriptor.createPipe()
        scope.launch {
            try {
                val libraryExport = context!!.appGraph.libraryExport
                withContext(Dispatchers.IO) {
                    val sink = ParcelFileDescriptor.AutoCloseOutputStream(writeSide).sink()
                    when (export) {
                        Export.Backup -> libraryExport.writeBackup(sink)
                        Export.Json -> libraryExport.writeJson(sink)
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // The reader went away early, or the export failed and the reader gets a cut-off file
                val priority = if (e is IOException) LogPriority.WARN else LogPriority.ERROR
                logcat(priority, e) { "Export of ${export.fileName} stopped" }
                writeSide.close()
            }
        }
        return readSide
    }

    override fun getType(uri: Uri): String? = exportOf(uri)?.mimeType

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    private fun exportOf(uri: Uri): Export? = Export.entries.find { listOf(it.fileName) == uri.pathSegments }
}
