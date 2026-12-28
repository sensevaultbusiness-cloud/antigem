package ai.antigem.data.engineering.runner

import ai.antigem.MainActivity
import ai.antigem.R
import ai.antigem.data.engineering.model.EngineeringRun
import ai.antigem.data.engineering.model.RunStatus
import ai.antigem.data.engineering.store.EngineeringStore
import ai.antigem.i18n.L
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The Engineering run's foreground service (spec P13/§55, §14.2): while a run is live (non-terminal) it keeps a
 * low-importance notification showing the run's durable state, with a Stop action that cancels the run through the
 * run controller (a legal state-machine transition, never a silent kill). Everything it shows comes from the
 * durable store — the service never invents or remembers state of its own, so process death + sticky restart
 * reconcile for free (§52.2). The refresh loop is tied to the service's own lifetime (never a WorkManager loop);
 * WorkManager is used only as a bounded one-shot reconcile at app start (see [RunReconcileWorker]).
 */
class RunForegroundService : Service() {

    companion object {
        private const val TAG = "RunFgService"
        private const val CHANNEL_ID = "antigem_engineering_run_channel"
        private const val NOTIFICATION_ID = 0x454E47
        const val ACTION_SYNC = "ai.antigem.engineering.run_sync"
        const val ACTION_STOP_RUN = "ai.antigem.engineering.run_stop"
        private const val REFRESH_MS = 60_000L

        /** The live (non-terminal) engineering run, or null when none exists or the store is unavailable. */
        fun liveRunOrNull(): EngineeringRun? = runCatching {
            EngineeringStore.attached().listRuns().firstOrNull { it.status !in EngineeringStateMachine.TERMINAL }
        }.getOrNull()

        /**
         * The UI path (app foreground): unconditionally re-delivers the sync intent so a running service learns
         * about run changes — Start/Resume/Pause/Stop from the dashboard all call this. When no live run exists
         * the service takes the foreground briefly (to satisfy the startForegroundService contract) and leaves.
         */
        fun sync(context: Context) {
            val intent = Intent(context, RunForegroundService::class.java).setAction(ACTION_SYNC)
            try {
                context.startService(intent)
            } catch (e: RuntimeException) {
                runCatching { context.startForegroundService(intent) }
                    .onFailure { Log.w(TAG, "could not deliver the run sync: ${it.message}") }
            }
        }

        /**
         * The background path (the app-start reconcile worker): starts the notification only when a live run
         * actually exists, so a restored process without a run never flashes a notification.
         */
        fun ensure(context: Context) {
            if (liveRunOrNull() == null) return
            sync(context)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastTitle: String = ""
    private var lastText: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // A service-lifetime refresh (NOT a WorkManager loop): re-reads the durable state once a minute so the
        // notification clears itself when the run reaches a terminal state; it dies with the service.
        serviceScope.launch {
            while (isActive) {
                delay(REFRESH_MS)
                if (liveRunOrNull() == null) {
                    stopSelf()
                    break
                }
                syncState()
                updateNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_RUN) {
            // the user tapped Stop on the notification: cancel the live run through the controller —
            // a legal, persisted state-machine transition (§52.1), never a silent kill.
            runCatching {
                val store = EngineeringStore.attached()
                val controller = EngineeringRunController(store)
                store.listRuns().firstOrNull { it.status !in EngineeringStateMachine.TERMINAL }
                    ?.let { controller.transition(it.runId, RunStatus.CANCELLED) }
            }.onFailure { Log.w(TAG, "stop-run failed: ${it.message}") }
        }
        val live = syncState()
        // Always satisfy the foreground contract first (a startForegroundService start must reach startForeground),
        // then step back out when there is nothing to show.
        runCatching { runStartForeground() }
            .onFailure { Log.w(TAG, "could not enter the foreground: ${it.message}") }
        if (live == null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
            else @Suppress("DEPRECATION") stopForeground(true)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /** Re-reads the durable run state (the store is the only truth — §52.2 reconciliation); returns the live run. */
    private fun syncState(): EngineeringRun? {
        val run = liveRunOrNull()
        if (run == null) {
            lastTitle = L.engineering.run.notificationTitle
            lastText = L.engineering.run.channelDescription
            return null
        }
        val store = runCatching { EngineeringStore.attached() }.getOrNull()
        val project = store?.profile(run.projectId)?.title?.takeIf { it.isNotBlank() } ?: run.projectId
        lastTitle = L.engineering.run.notificationTitle
        lastText = L.engineering.run.notificationText(project, run.status)
        return run
    }

    private fun runStartForeground(): Boolean = try {
        setupNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        true
    } catch (e: RuntimeException) {
        Log.w(TAG, "could not enter the foreground", e)
        false
    }

    private fun setupNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, L.engineering.run.channelName, NotificationManager.IMPORTANCE_LOW).apply {
                description = L.engineering.run.channelDescription
                setShowBadge(false)
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        runCatching { getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun buildNotification(): android.app.Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this, 0, launchIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = Intent(this, RunForegroundService::class.java).setAction(ACTION_STOP_RUN)
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(lastTitle)
            .setContentText(lastText)
            .setSmallIcon(R.drawable.ic_notif_antigem)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, L.engineering.run.stopRun, stopPending)
            .build()
    }
}
