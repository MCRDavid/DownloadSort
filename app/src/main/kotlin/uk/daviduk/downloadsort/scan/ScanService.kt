package uk.daviduk.downloadsort.scan

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.launch
import uk.daviduk.downloadsort.core.Stopped
import uk.daviduk.downloadsort.MainActivity
import uk.daviduk.downloadsort.DownloadSortApp
import uk.daviduk.downloadsort.R

/** Runs a scan with the screen off. The notification shows counts only, never names. */
class ScanService : Service() {
    @Volatile private var cancelled = false
    private var running = false
    private val app get() = application as DownloadSortApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            cancelled = true
            if (!running) stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Scan progress", NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, 1, notification(ScanProgress("Starting")), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        if (running) return START_NOT_STICKY
        running = true
        cancelled = false
        app.scan.value = ScanProgress("Starting")
        app.scanMessage.value = null
        app.scope.launch(app.work) {
            val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DownloadSort:scan")
            // Renewed as files are done, so a very long scan is not cut short but a stuck one lets go.
            lock.setReferenceCounted(false)
            lock.acquire(LOCK_FOR)
            try {
                var shown = 0L; var drawn = 0L
                val result = Scanner(app.db, packageManager, app.root).scan({ cancelled }, ::waitIfHot, ready = app::changed) { p ->
                    val now = SystemClock.elapsedRealtime()
                    // A few times a second is plenty for the screen, and once for the notification.
                    if (now - drawn > 200 || p.stage != app.scan.value?.stage || p.note != app.scan.value?.note) { drawn = now; app.scan.value = p }
                    if (now - shown > 1000) {
                        shown = now
                        lock.acquire(LOCK_FOR)
                        getSystemService(NotificationManager::class.java).notify(1, notification(p))
                    }
                }
                app.db.setSetting(LAST, System.currentTimeMillis().toString())
                app.scanMessage.value = "Scan finished. ${"%,d".format(result.files)} files in ${time(result.ms)}." +
                    if (result.unreadable > 0) " ${"%,d".format(result.unreadable)} could not be read and were left alone." else ""
            } catch (_: Stopped) {
                app.scanMessage.value = "Scan stopped. What it found so far is kept, and the next scan carries on from here."
            } catch (e: Throwable) {
                app.problems.note("stopped a scan", e)
                app.scanMessage.value = "The scan stopped because of a problem. What it found so far is kept. Settings has the details."
            } finally {
                lock.release()
                app.scan.value = null
                app.changed()
                running = false
                ServiceCompat.stopForeground(this@ScanService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun time(ms: Long) = if (ms < 90_000) "${(ms + 500) / 1000} seconds" else "${(ms + 30_000) / 60_000} minutes"

    private var restedAt = 0L

    /** Works about half the time while Android says the phone is warm, and not at all while it is hot. */
    private fun waitIfHot(say: (String?) -> Unit) {
        // Thousands of small files go by in a second, so there is no need to ask for each.
        if (SystemClock.elapsedRealtime() - restedAt < 500) return
        val power = getSystemService(PowerManager::class.java)
        val heat = power.currentThermalStatus
        say(if (heat >= PowerManager.THERMAL_STATUS_MODERATE) "Your phone is warm, so the scan takes rests and is slower." else null)
        if (heat >= PowerManager.THERMAL_STATUS_MODERATE && restedAt > 0) Thread.sleep((SystemClock.elapsedRealtime() - restedAt).coerceIn(0, 3000))
        while (!cancelled && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) {
            say("Your phone is hot, so the scan is waiting for it to cool down.")
            Thread.sleep(2000)
        }
        restedAt = SystemClock.elapsedRealtime()
    }

    private fun notification(p: ScanProgress) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(p.stage)
        .setContentText(p.words.ifEmpty { "DownloadSort is scanning" })
        .setProgress(100, ((p.part ?: 0f) * 100).toInt(), p.part == null)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, "Stop", PendingIntent.getService(this, 1, Intent(this, ScanService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE))
        .build()

    companion object {
        /** The setting that holds when the last whole scan ended. */
        const val LAST = "last_scan"
        private const val CHANNEL = "scan"
        private const val STOP = "stop"
        private const val LOCK_FOR = 3600_000L
        fun start(context: Context) = context.startForegroundService(Intent(context, ScanService::class.java))
        fun stop(context: Context) = context.startService(Intent(context, ScanService::class.java).setAction(STOP))
    }
}
