package app.monthly.notify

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
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import app.monthly.R
import app.monthly.data.Repository
import app.monthly.domain.Money
import app.monthly.domain.MonthSummary
import app.monthly.ui.MainActivity
import app.monthly.ui.QuickAddActivity
import java.time.LocalDate

/**
 * The ongoing "quick add" notification. It is a plain notification the app re-posts
 * after every change; no service keeps it alive.
 */
object QuickNotification {
    const val CH_QUICK = "quick_add"
    const val CH_REMIND = "reminders"
    const val CH_MONTH = "month_end"
    const val ID = 1
    const val KEY_TEXT = "quick_text"

    fun canPost(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Re-posts the notification with current totals. [message] and [fixId] show the result of a quick add. */
    suspend fun refresh(context: Context, repo: Repository, message: String? = null, fixId: Long = 0) {
        if (!repo.settings.showNotification) {
            NotificationManagerCompat.from(context).cancel(ID)
            return
        }
        if (!canPost(context)) return
        ensureChannels(context)

        val s = repo.currentSummary()
        val names = repo.allCategories().associate { it.id to it.name }
        val perDay = s.perDayPaise(LocalDate.now(repo.zone))
        val title = Texts.headline(s)
        val hint = "Type 450, or 450 food card"
        val text = message ?: perDay?.let { "${Money.format(it)} a day for ${s.daysLeft(LocalDate.now(repo.zone))} days" } ?: hint

        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        message?.let { style.addLine(it) }
        perDay?.let { style.addLine("${Money.format(it)} a day for ${s.daysLeft(LocalDate.now(repo.zone))} days") }
        style.addLine("Spent ${Money.format(s.spentPaise)} of ${Money.format(s.budgetPaise)}")
        s.byCategory.take(3).forEach { style.addLine("${names[it.id] ?: "?"}: ${Money.format(it.amountPaise)}") }
        if (message == null) style.setSummaryText(hint)

        val b = NotificationCompat.Builder(context, CH_QUICK)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(style)
            .setContentIntent(openApp(context))
            .addAction(replyAction(context, ID))
            .addAction(R.drawable.ic_add, "Add…", openSheet(context, 0))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, CH_QUICK))
        if (fixId != 0L) b.addAction(R.drawable.ic_add, "Fix it", openSheet(context, fixId))
        post(context, ID, b)
    }

    fun post(context: Context, id: Int, b: NotificationCompat.Builder) {
        try {
            NotificationManagerCompat.from(context).notify(id, b.build())
        } catch (_: SecurityException) {
            // Permission was revoked between the check and the post.
        }
    }

    fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** The add sheet; with [expenseId] it opens that spend for editing. */
    fun openSheet(context: Context, expenseId: Long): PendingIntent = PendingIntent.getActivity(
        context, if (expenseId == 0L) 1 else 3,
        Intent(context, QuickAddActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(QuickAddActivity.EXTRA_EXPENSE_ID, expenseId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Inline "Add amount" field. [source] is the notification it sits on, so the receiver can update it. */
    fun replyAction(context: Context, source: Int): NotificationCompat.Action {
        // The reply action needs a mutable PendingIntent so the system can add the typed text.
        val reply = PendingIntent.getBroadcast(
            context, 100 + source,
            Intent(context, QuickAddReceiver::class.java).setAction(QuickAddReceiver.ACTION_REPLY).putExtra(QuickAddReceiver.EXTRA_SOURCE, source),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
        )
        val input = RemoteInput.Builder(KEY_TEXT).setLabel("450, or 450 food card").build()
        return NotificationCompat.Action.Builder(R.drawable.ic_add, "Add amount", reply)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
    }

    fun publicVersion(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Monthly")
        .setContentText("Tap to add a spend")
        .build()

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_QUICK) == null) {
            nm.createNotificationChannel(NotificationChannel(CH_QUICK, "Quick add", NotificationManager.IMPORTANCE_LOW).apply {
                description = "What's left this month and a field to add a spend"
                setShowBadge(false)
            })
        }
        if (nm.getNotificationChannel(CH_REMIND) == null) {
            nm.createNotificationChannel(NotificationChannel(CH_REMIND, "Daily reminder", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Asks once a day whether you spent anything"
            })
        }
        if (nm.getNotificationChannel(CH_MONTH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH_MONTH, "Month end", NotificationManager.IMPORTANCE_LOW).apply {
                description = "What was left last month, to move to Savings"
            })
        }
    }
}

/** Short texts shared by the notification, widget and dashboard. */
object Texts {
    fun headline(s: MonthSummary): String =
        if (s.isOver) "${Money.format(s.overPaise)} over, from Emergency"
        else "${Money.format(s.leftPaise)} left of ${Money.format(s.budgetPaise)}"

    fun monthName(s: MonthSummary): String =
        s.month.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())

    /** "₹1,200 left in November. Move it to Savings." or the over-budget version. */
    fun monthEnd(s: MonthSummary): String = when {
        s.isOver -> "${Money.format(s.overPaise)} over in ${monthName(s)}, taken from Emergency."
        s.leftPaise > 0 -> "${Money.format(s.leftPaise)} left in ${monthName(s)}. Move it to Savings."
        else -> "${monthName(s)} ended exactly on budget."
    }
}
