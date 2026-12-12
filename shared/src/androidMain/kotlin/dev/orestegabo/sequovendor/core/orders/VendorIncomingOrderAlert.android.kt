package dev.orestegabo.sequovendor.core.orders

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberVendorIncomingOrderAlert(): VendorIncomingOrderAlert {
    val context = LocalContext.current.applicationContext
    val playback = remember(context) { AndroidVendorIncomingOrderPlayback(context) }
    return rememberFiniteVendorIncomingOrderAlert(playback)
}

/** Notification audio, never telephony, volume changes, DND bypass, or a background service. */
@Suppress("DEPRECATION")
private class AndroidVendorIncomingOrderPlayback(private val context: Context) : VendorIncomingOrderPlayback {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private var player: MediaPlayer? = null

    override fun start() {
        stop()
        val manager = audio ?: return
        if (!notificationsAllowed() || manager.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        if (toneAllowed(manager)) {
            val tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (tone != null) {
                val candidate = MediaPlayer()
                player = candidate
                try {
                    // Preparing a system ringtone must leave the order UI and expiry timer responsive.
                    candidate.setOnPreparedListener { prepared ->
                        if (player === prepared) {
                            if (toneAllowed(manager)) runCatching { prepared.start() }.onFailure { releasePlayer() }
                            else stop()
                        }
                    }
                    candidate.setOnErrorListener { failed, _, _ ->
                        if (player === failed) releasePlayer()
                        true
                    }
                    candidate.setAudioAttributes(attributes)
                    candidate.setDataSource(context, tone)
                    candidate.isLooping = true
                    candidate.prepareAsync()
                } catch (_: Exception) { releasePlayer() }
            }
        }
        if (vibrator?.hasVibrator() == true && manager.shouldVibrate(AudioManager.VIBRATE_TYPE_NOTIFICATION)) {
            val pattern = longArrayOf(0, 300, 250, 300, 1_150)
            try {
                if (Build.VERSION.SDK_INT >= 26)
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0), attributes)
                else vibrator.vibrate(pattern, 0, attributes)
            } catch (_: SecurityException) { /* Optional hardware/permission; the order UI remains usable. */ }
        }
    }

    override fun stop() {
        releasePlayer()
        try { vibrator?.cancel() } catch (_: SecurityException) { }
    }

    private fun notificationsAllowed(): Boolean =
        notifications?.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

    private fun toneAllowed(manager: AudioManager): Boolean = runCatching {
        notificationsAllowed() && manager.ringerMode == AudioManager.RINGER_MODE_NORMAL &&
            manager.getStreamVolume(AudioManager.STREAM_NOTIFICATION) > 0
    }.getOrDefault(false)

    private fun releasePlayer() {
        val current = player ?: return
        player = null
        runCatching { current.release() }
    }
}
