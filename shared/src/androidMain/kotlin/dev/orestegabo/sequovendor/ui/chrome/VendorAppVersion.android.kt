package dev.orestegabo.sequovendor.ui.chrome

import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
@Suppress("DEPRECATION")
internal actual fun rememberVendorAppVersion(): String? {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
