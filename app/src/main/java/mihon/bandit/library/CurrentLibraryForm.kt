package mihon.bandit.library

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import mihon.bandit.ui.hasSideActions

/** Whether the library is on the big screen of a phone that unfolds. A tablet has only one form. */
@Composable
internal fun currentLibraryForm(): LibraryForm {
    val context = LocalContext.current
    val canUnfold = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)
    }
    return if (canUnfold && hasSideActions()) LibraryForm.Unfolded else LibraryForm.Folded
}

/** Whether [DisplayChoice.sidewaysColumns] apply. An unfolded phone is about square, so it has one count for both. */
@Composable
internal fun isSideways(form: LibraryForm): Boolean {
    return form == LibraryForm.Folded &&
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
}
