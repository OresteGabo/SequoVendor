package dev.orestegabo.sequovendor

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dev.orestegabo.sequovendor.core.notifications.VendorPushBridge
import dev.orestegabo.sequovendor.core.notifications.VendorPushPermission

private const val MerchantPushFamily = "SEQUO_MERCHANT"
private const val ChannelId = "sequo_merchant_updates"
private const val OpenNotificationAction = "dev.orestegabo.sequovendor.OPEN_NOTIFICATION"
private const val RouteScheme = "sequo-vendor-notification"
private const val AppFamilyExtra = "appFamily"
private const val NotificationIdExtra = "notificationId"
private const val PreferencesFile = "sequo_vendor_native_push"
private const val AuthorizedKey = "eligible"
private const val PermissionAskedKey = "permission_asked"
private const val PostedIdsKey = "posted_notification_ids"
private const val MaxPostedIds = 64
private const val VisibleDurationMillis = 5 * 60 * 1_000L
private val NotificationId = Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,127}")

internal class AndroidVendorPush(private val activity: ComponentActivity) {
    private val context = activity.applicationContext
    private var tokenRequest = 0
    private val permissionLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh()
    }

    fun requestPermission() {
        when (context.pushPermission()) {
            VendorPushPermission.UNCONFIGURED, VendorPushPermission.GRANTED -> refresh()
            VendorPushPermission.NOT_DETERMINED -> requestRuntimePermission()
            VendorPushPermission.DENIED -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                ) {
                    requestRuntimePermission()
                } else {
                    val settings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    } else {
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    }
                    runCatching { activity.startActivity(settings) }
                }
            }
        }
    }

    private fun requestRuntimePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.pushPreferences().edit().putBoolean(PermissionAskedKey, true).apply()
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun onResume() {
        NativeMerchantNotifications.foreground = true
        refresh()
    }

    fun onPause() {
        NativeMerchantNotifications.foreground = false
    }

    fun onDestroy() {
        tokenRequest++
    }

    fun updateSession(eligible: Boolean) {
        val wasEligible = context.isAuthorizedForPush()
        NativeMerchantNotifications.setAuthorized(context, eligible)
        if (wasEligible && !eligible) context.configuredMessaging()?.let(InstallationToken::delete)
        refresh()
    }

    @Suppress("DEPRECATION") // The existing device API and FCM HTTP v1 send to registration tokens.
    private fun refresh() {
        val request = ++tokenRequest
        val permission = context.pushPermission()
        VendorPushBridge.updatePermission(permission)
        val firebase = context.configuredMessaging()
        val eligible = permission == VendorPushPermission.GRANTED && context.isAuthorizedForPush()
        val deletion = InstallationToken.deletion
        val canRegister = eligible && deletion == null
        if (firebase != null && firebase.isAutoInitEnabled != canRegister) firebase.isAutoInitEnabled = canRegister
        if (firebase == null || !canRegister) {
            VendorPushBridge.updateToken(null)
            if (eligible) deletion?.addOnCompleteListener { if (request == tokenRequest) refresh() }
            return
        }
        NativeMerchantNotifications.createChannel(context)
        firebase.token.addOnCompleteListener { task ->
            if (request == tokenRequest && task.isSuccessful && context.isAuthorizedForPush() && context.canPost()) {
                VendorPushBridge.updateToken(task.result)
            }
        }
    }

    fun captureTap(intent: Intent?) {
        if (intent?.action != OpenNotificationAction) return
        val family = runCatching { intent.getStringExtra(AppFamilyExtra) }.getOrNull()
        val id = runCatching { intent.getStringExtra(NotificationIdExtra) }.getOrNull()
        // The launcher is exported. Treat an incoming intent only as a request to look up that inbox row.
        if (family == MerchantPushFamily && id.isNotificationId() && intent.data == notificationRoute(requireNotNull(id))) {
            VendorPushBridge.receiveTap(family, id)
        }
        runCatching {
            intent.removeExtra(AppFamilyExtra)
            intent.removeExtra(NotificationIdExtra)
            intent.data = null
        }
    }
}

class MerchantFirebaseMessagingService : FirebaseMessagingService() {
    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        if (InstallationToken.deletion == null && isAuthorizedForPush() && canPost()) VendorPushBridge.updateToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val family = message.data[AppFamilyExtra]
        val id = message.data[NotificationIdExtra]
        if (family != MerchantPushFamily || !id.isNotificationId() || !isAuthorizedForPush() || !canPost()) return
        if (NativeMerchantNotifications.foreground) {
            VendorPushBridge.receiveDelivery(family, id)
            return
        }
        NativeMerchantNotifications.post(this, requireNotNull(id))
    }
}

private object InstallationToken {
    @Volatile var deletion: Task<Void>? = null
        private set

    @Suppress("DEPRECATION") // The existing FCM sender addresses installations by registration token.
    fun delete(firebase: FirebaseMessaging) {
        if (deletion != null) return
        firebase.isAutoInitEnabled = false
        val task = firebase.deleteToken()
        deletion = task
        task.addOnCompleteListener { if (deletion === task) deletion = null }
    }
}

internal object NativeMerchantNotifications {
    @Volatile var foreground = false

    @Synchronized
    fun setAuthorized(context: Context, authorized: Boolean) {
        val preferences = context.pushPreferences()
        if (preferences.getBoolean(AuthorizedKey, false) != authorized) {
            preferences.edit().putBoolean(AuthorizedKey, authorized).commit()
        }
        if (!authorized) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.activeNotifications.filter { it.tag?.startsWith("$ChannelId:") == true }
                .forEach { manager.cancel(it.tag, it.id) }
        }
    }

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(ChannelId, context.getString(R.string.vendor_push_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.vendor_push_channel_description)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
        )
    }

    @Synchronized
    fun post(context: Context, notificationId: String) {
        if (!notificationId.isNotificationId() || !context.isAuthorizedForPush() || !context.canPost()) return
        val preferences = context.pushPreferences()
        val posted = preferences.getString(PostedIdsKey, null).orEmpty().split('\n').filter(String::isNotEmpty)
        if (notificationId in posted) return
        val updated = (posted.takeLast(MaxPostedIds - 1) + notificationId).joinToString("\n")
        if (!preferences.edit().putString(PostedIdsKey, updated).commit()) return

        createChannel(context)
        val tap = Intent(context, MainActivity::class.java).apply {
            action = OpenNotificationAction
            data = notificationRoute(notificationId)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AppFamilyExtra, MerchantPushFamily)
            putExtra(NotificationIdExtra, notificationId)
        }
        val pending = PendingIntent.getActivity(context, 0, tap, PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, ChannelId)
            else Notification.Builder(context)
        val notice = builder.setSmallIcon(R.drawable.ic_stat_sequo)
            .setContentTitle(context.getString(R.string.vendor_push_title))
            .setContentText(context.getString(R.string.vendor_push_text))
            .setContentIntent(pending)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) notice.setTimeoutAfter(VisibleDurationMillis)
        try {
            context.getSystemService(NotificationManager::class.java).notify("$ChannelId:$notificationId", 1, notice.build())
        } catch (_: SecurityException) {
            // Permission may have changed between the OS check and posting. Polling still reconciles the inbox.
        }
    }
}

private fun Context.configuredMessaging(): FirebaseMessaging? {
    if (FirebaseApp.getApps(this).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) return null
    if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this) != ConnectionResult.SUCCESS) return null
    return FirebaseMessaging.getInstance()
}

private fun Context.pushPermission(): VendorPushPermission = when {
    configuredMessaging() == null -> VendorPushPermission.UNCONFIGURED
    canPost() -> VendorPushPermission.GRANTED
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        !pushPreferences().getBoolean(PermissionAskedKey, false) -> VendorPushPermission.NOT_DETERMINED
    else -> VendorPushPermission.DENIED
}

private fun Context.canPost(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    val manager = getSystemService(NotificationManager::class.java)
    if (!manager.areNotificationsEnabled()) return false
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        manager.getNotificationChannel(ChannelId)?.importance != NotificationManager.IMPORTANCE_NONE
}

private fun Context.pushPreferences() = getSharedPreferences(PreferencesFile, Context.MODE_PRIVATE)

private fun Context.isAuthorizedForPush() = pushPreferences().getBoolean(AuthorizedKey, false)

private fun String?.isNotificationId() = this != null && NotificationId.matches(this)

private fun notificationRoute(id: String): Uri = Uri.Builder().scheme(RouteScheme).authority("inbox").appendPath(id).build()
