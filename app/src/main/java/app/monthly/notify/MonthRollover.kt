package app.monthly.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.monthly.app
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Handles the month and reminder alarms, boot and app updates. */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action !in setOf(ACTION_MONTH, ACTION_REMINDER, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) return
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                val repo = app.repo
                when (action) {
                    ACTION_MONTH -> Reminders.postMonthEnd(context, repo, YearMonth.now(repo.zone).minusMonths(1))
                    ACTION_REMINDER -> Reminders.postDaily(context, repo)
                }
                repo.changed()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_MONTH = "app.monthly.MONTH_ROLLOVER"
        const val ACTION_REMINDER = "app.monthly.DAILY_REMINDER"
    }
}
