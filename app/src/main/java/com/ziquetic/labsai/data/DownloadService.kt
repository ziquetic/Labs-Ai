package com.ziquetic.labsai.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ziquetic.labsai.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** Foreground service that keeps the model download alive while the app is in the background. */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var downloadJob: Job? = null
    private var watchJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val spec = ModelStore.byId(intent?.getStringExtra(EXTRA_MODEL))
        if (spec == null) {
            stopSelfSafely()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_PAUSE -> {
                pause(spec)
            }
            ACTION_CANCEL -> {
                val job = downloadJob
                downloadJob = null
                watchJob?.cancel()
                scope.launch {
                    job?.cancelAndJoin()
                    ModelStore.cancelAndDelete(spec)
                    releaseWakeLock()
                    stopSelfSafely()
                }
            }
            else -> start(spec)
        }
        return START_NOT_STICKY
    }

    private fun start(spec: ModelSpec) {
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(spec, ModelStore.stateOf(spec)),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
        if (downloadJob?.isActive == true) return

        acquireWakeLock()
        watchJob?.cancel()
        watchJob = scope.launch {
            ModelStore.states.collectLatest { map ->
                val st = map[spec.id] ?: return@collectLatest
                if (st is DlState.Downloading || st is DlState.Failed) {
                    notify(NOTIF_ID, buildNotification(spec, st))
                }
            }
        }
        downloadJob = scope.launch {
            try {
                ModelStore.download(spec)
            } finally {
                releaseWakeLock()
            }
            val st = ModelStore.stateOf(spec)
            watchJob?.cancel()
            ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            if (st is DlState.Ready) {
                notify(DONE_ID, doneNotification(spec, true))
            } else if (st is DlState.Failed) {
                notify(DONE_ID, doneNotification(spec, false, st.message))
            }
            stopSelf()
        }
    }

    private fun pause(spec: ModelSpec) {
        val job = downloadJob
        downloadJob = null
        watchJob?.cancel()
        scope.launch {
            job?.cancelAndJoin()
            ModelStore.markPaused(spec)
            releaseWakeLock()
            stopSelfSafely()
        }
    }

    private fun stopSelfSafely() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "labsai:download").apply {
            setReferenceCounted(false)
            acquire(3 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Model downloads", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun notify(id: Int, n: Notification) {
        runCatching { getSystemService(NotificationManager::class.java).notify(id, n) }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun actionIntent(spec: ModelSpec, action: String, code: Int): PendingIntent = PendingIntent.getService(
        this, code, Intent(this, DownloadService::class.java).setAction(action).putExtra(EXTRA_MODEL, spec.id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun buildNotification(spec: ModelSpec, st: DlState): Notification {
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Lab Mini download ho raha hai")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Pause", actionIntent(spec, ACTION_PAUSE, 1))
            .addAction(0, "Cancel", actionIntent(spec, ACTION_CANCEL, 2))
        when (st) {
            is DlState.Downloading -> {
                val pct = if (st.total > 0) (st.downloaded * 100 / st.total).toInt() else 0
                b.setProgress(100, pct, st.total <= 0)
                b.setContentText(
                    "$pct% · ${ModelStore.fmtBytes(st.downloaded)} / ${ModelStore.fmtBytes(st.total)}" +
                        if (st.bytesPerSec > 0) " · ${ModelStore.fmtBytes(st.bytesPerSec)}/s" else ""
                )
            }
            is DlState.Failed -> b.setContentText(st.message).setProgress(0, 0, true)
            else -> b.setProgress(0, 0, true).setContentText("Shuru ho raha hai…")
        }
        return b.build()
    }

    private fun doneNotification(spec: ModelSpec, ok: Boolean, error: String? = null): Notification =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(if (ok) "Lab Mini taiyaar hai" else "Download fail ho gaya")
            .setContentText(if (ok) "Ab ${spec.title} offline chalega." else (error ?: "Dobara try karo."))
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.ziquetic.labsai.DOWNLOAD_START"
        const val ACTION_PAUSE = "com.ziquetic.labsai.DOWNLOAD_PAUSE"
        const val ACTION_CANCEL = "com.ziquetic.labsai.DOWNLOAD_CANCEL"
        const val EXTRA_MODEL = "model"
        private const val CHANNEL = "downloads"
        private const val NOTIF_ID = 1001
        private const val DONE_ID = 1002

        fun start(context: Context, spec: ModelSpec) {
            val i = Intent(context, DownloadService::class.java).setAction(ACTION_START).putExtra(EXTRA_MODEL, spec.id)
            androidx.core.content.ContextCompat.startForegroundService(context, i)
        }

        fun pause(context: Context, spec: ModelSpec) {
            context.startService(
                Intent(context, DownloadService::class.java).setAction(ACTION_PAUSE).putExtra(EXTRA_MODEL, spec.id)
            )
        }

        fun cancel(context: Context, spec: ModelSpec) {
            context.startService(
                Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_MODEL, spec.id)
            )
        }
    }
}
