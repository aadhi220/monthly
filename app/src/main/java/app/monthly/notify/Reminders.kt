package app.monthly.notify

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import app.monthly.R
import app.monthly.data.Repository
import app.monthly.domain.Money
import java.time.LocalDate
import java.time.YearMonth

/** The daily "Anything spent today?" reminder and the month-end Savings note. */
object Reminders {
    const val DAILY_ID = 2
    const val MONTH_END_ID = 3

    suspend fun postDaily(context: Context, repo: Repository) {
        if (!QuickNotification.canPost(context)) return
        QuickNotification.ensureChannels(context)
        val today = LocalDate.now(repo.zone)
        val s = repo.currentSummary()
        val lines = mutableListOf("${Money.format(repo.spentToday())} spent today · ${Texts.headline(s)}")
        if (today.dayOfMonth == today.lengthOfMonth() && !s.isOver && s.leftPaise > 0) {
            lines += "Last day: what's left goes to Savings tomorrow."
        }
        if (today.dayOfMonth == 1) {
            val last = YearMonth.from(today).minusMonths(1)
            val ls = repo.summary(last)
            if (!repo.isSettled(last) && ls.spentPaise > 0) lines += Texts.monthEnd(ls) + " Open Monthly to settle it."
        }
        val b = NotificationCompat.Builder(context, QuickNotification.CH_REMIND)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Anything spent today?")
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(QuickNotification.openApp(context))
            .addAction(QuickNotification.replyAction(context, DAILY_ID))
            .addAction(R.drawable.ic_add, "Add…", QuickNotification.openSheet(context, 0))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(QuickNotification.publicVersion(context, QuickNotification.CH_REMIND))
        QuickNotification.post(context, DAILY_ID, b)
    }

    /** "₹X left in November. Move it to Savings." with a button that marks the month settled. */
    suspend fun postMonthEnd(context: Context, repo: Repository, month: YearMonth) {
        if (!QuickNotification.canPost(context) || repo.isSettled(month)) return
        QuickNotification.ensureChannels(context)
        val s = repo.summary(month)
        if (s.spentPaise == 0L) return // nothing was tracked that month (e.g. before the app was used)
        val done = PendingIntent.getBroadcast(
            context, 20,
            Intent(context, QuickAddReceiver::class.java).setAction(QuickAddReceiver.ACTION_SAVINGS_DONE)
                .putExtra(QuickAddReceiver.EXTRA_MONTH, month.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val next = Money.format(repo.currentSummary().budgetPaise)
        val b = NotificationCompat.Builder(context, QuickNotification.CH_MONTH)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Texts.monthEnd(s))
            .setContentText("The new month starts at $next. Open Monthly to settle ${Texts.monthName(s)}.")
            .setContentIntent(QuickNotification.openApp(context))
            .addAction(R.drawable.ic_add, if (s.isOver || s.leftPaise <= 0) "OK" else "Done, moved", done)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(QuickNotification.publicVersion(context, QuickNotification.CH_MONTH))
        QuickNotification.post(context, MONTH_END_ID, b)
    }
}
