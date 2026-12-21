package app.monthly.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import app.monthly.app
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Money
import app.monthly.domain.QuickText
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Saves what was typed into a notification, and handles the month-end "Done" button. */
class QuickAddReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REPLY -> reply(context, intent)
            ACTION_SAVINGS_DONE -> {
                NotificationManagerCompat.from(context).cancel(Reminders.MONTH_END_ID)
                val month = runCatching { YearMonth.parse(intent.getStringExtra(EXTRA_MONTH)) }.getOrNull() ?: return
                val pending = goAsync()
                val app = context.app
                app.scope.launch {
                    try { app.repo.settle(month) } finally { pending.finish() }
                }
            }
        }
    }

    private fun reply(context: Context, intent: Intent) {
        val typed = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(QuickNotification.KEY_TEXT)?.toString().orEmpty()
        val source = intent.getIntExtra(EXTRA_SOURCE, QuickNotification.ID)
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                val repo = app.repo
                val lists = repo.quickLists()
                val entry = QuickText.parse(typed, lists.categories, lists.accounts, lists.defaultCategoryId, lists.defaultAccountId)
                var fixId = 0L
                val message = if (entry == null) {
                    "Couldn't read \"$typed\". Type an amount first, like 450 food"
                } else {
                    fixId = repo.saveExpense(
                        ExpenseEntity(amountPaise = entry.amountPaise, at = System.currentTimeMillis(), categoryId = entry.categoryId, accountId = entry.accountId, note = entry.note),
                    )
                    val cat = lists.categories.first { it.id == entry.categoryId }.name
                    val acc = lists.accounts.first { it.id == entry.accountId }.name
                    "Added ${Money.format(entry.amountPaise)} · $cat · $acc"
                }
                // The reminder is done with once answered; the ongoing one shows the result.
                if (source != QuickNotification.ID) NotificationManagerCompat.from(context).cancel(source)
                QuickNotification.refresh(context, repo, message, fixId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REPLY = "app.monthly.QUICK_REPLY"
        const val ACTION_SAVINGS_DONE = "app.monthly.SAVINGS_DONE"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_MONTH = "month"
    }
}
