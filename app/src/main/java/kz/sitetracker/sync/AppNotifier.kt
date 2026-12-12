package kz.sitetracker.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kz.sitetracker.MainActivity
import kz.sitetracker.R
import kz.sitetracker.data.Issue
import kz.sitetracker.data.SiteConditions

/** Notification channels and the notifications for real app events. Nothing is shown without the user's permission. */
class AppNotifier(private val context: Context) {

    fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_ISSUES, "Issues on my sites", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Someone reported a new issue on a site you own"
                },
                NotificationChannel(CHANNEL_SAFETY, "Work safety alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Weather became unsafe for work at one of your sites"
                },
                NotificationChannel(CHANNEL_SYNC, "Sync", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Offline reports that were sent or could not be sent"
                }
            )
        )
    }

    /** Android 13+ needs the runtime permission; older versions only the user's global switch. */
    fun canPost(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun show(report: SyncReport) {
        if (!canPost()) return
        if (report.newIssues.isNotEmpty()) newIssues(report.newIssues)
        report.newlyUnsafe.forEach(::siteUnsafe)
        if (report.sent > 0) outboxSent(report.sent)
        if (report.failedSends > 0) outboxFailed(report.failedSends)
    }

    private fun newIssues(issues: List<Issue>) {
        val bySite = issues.groupBy { it.siteId }
        bySite.forEach { (siteId, list) ->
            val first = list.first()
            val title = if (list.size == 1) "New issue on ${first.siteName}" else "${list.size} new issues on ${first.siteName}"
            val text = if (list.size == 1) "${first.authorName}: ${first.title}" else list.joinToString { it.title }
            post(ID_ISSUES + siteId, CHANNEL_ISSUES, title, text, siteId)
        }
    }

    private fun siteUnsafe(conditions: SiteConditions) {
        val now = conditions.current
        post(
            ID_SAFETY + conditions.site.id,
            CHANNEL_SAFETY,
            "Unsafe to work at ${conditions.site.name}",
            "${now.kind.title}, wind gusts ${"%.0f".format(now.windGusts)} m/s. Postpone work at height.",
            conditions.site.id
        )
    }

    private fun outboxSent(count: Int) = post(
        ID_SYNC_SENT, CHANNEL_SYNC,
        "Offline reports sent",
        if (count == 1) "1 issue you wrote offline was sent." else "$count issues you wrote offline were sent.",
        siteId = null
    )

    private fun outboxFailed(count: Int) = post(
        ID_SYNC_FAILED, CHANNEL_SYNC,
        "Some reports could not be sent",
        if (count == 1) "The server refused 1 issue. Open the app to retry or discard it." else "The server refused $count issues. Open the app to retry or discard them.",
        siteId = null
    )

    @android.annotation.SuppressLint("MissingPermission") // canPost() was checked by the caller
    private fun post(id: Int, channel: String, title: String, text: String, siteId: Int?) {
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (siteId != null) putExtra(EXTRA_SITE_ID, siteId)
        }
        val tap = PendingIntent.getActivity(context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    companion object {
        const val CHANNEL_ISSUES = "issues"
        const val CHANNEL_SAFETY = "safety"
        const val CHANNEL_SYNC = "sync"
        const val EXTRA_SITE_ID = "siteId"

        private const val ID_ISSUES = 1_000_000
        private const val ID_SAFETY = 2_000_000
        private const val ID_SYNC_SENT = 3_000_001
        private const val ID_SYNC_FAILED = 3_000_002
    }
}
