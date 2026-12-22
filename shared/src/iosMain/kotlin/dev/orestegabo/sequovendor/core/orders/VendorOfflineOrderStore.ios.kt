package dev.orestegabo.sequovendor.core.orders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDataWritingAtomic
import platform.Foundation.NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile

@Composable
internal actual fun rememberVendorOfflineOrderStore(): VendorOfflineOrderStore =
    remember { VendorOfflineOrderStore(IosOfflineOrderStorage()) }

/** The app's cache directory is device-local and excluded from iCloud backup. */
@OptIn(BetaInteropApi::class, ExperimentalForeignApi::class)
private class IosOfflineOrderStorage : VendorOfflineOrderStorage {
    private fun cachePath(): String {
        val cacheDirectory = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
            .firstOrNull() as? String
        return "${checkNotNull(cacheDirectory)}/sequo-offline-orders-v1.json"
    }

    override suspend fun read(): String? = withContext(Dispatchers.Default) {
        val data = NSData.dataWithContentsOfFile(cachePath()) ?: return@withContext null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    override suspend fun write(payload: String?) {
        withContext(Dispatchers.Default) {
            val path = cachePath()
            val files = NSFileManager.defaultManager
            if (payload == null) {
                if (files.fileExistsAtPath(path)) check(files.removeItemAtPath(path, error = null))
            } else {
                val data = checkNotNull(NSString.create(string = payload).dataUsingEncoding(NSUTF8StringEncoding))
                val options = NSDataWritingAtomic or NSDataWritingFileProtectionCompleteUntilFirstUserAuthentication
                check(data.writeToFile(path, options = options, error = null))
            }
        }
    }
}
