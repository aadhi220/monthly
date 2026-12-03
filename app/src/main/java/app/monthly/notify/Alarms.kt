package app.monthly.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.monthly.data.Settings
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The app's only scheduled work: one inexact alarm at 00:01 on the 1st (new month) and
 * one daily reminder alarm. Both are re-armed after every change, boot and update.
 */
object Alarms {
    fun scheduleAll(context: Context, settings: Settings) {
        scheduleMonth(context)
        scheduleReminder(context, settings)
    }

    private fun scheduleMonth(context: Context) {
        val zone = ZoneId.systemDefault()
        val at = YearMonth.now(zone).plusMonths(1).atDay(1).atStartOfDay(zone).plusMinutes(1).toInstant().toEpochMilli()
        context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, pending(context, RefreshReceiver.ACTION_MONTH, 10))
    }

    private fun scheduleReminder(context: Context, settings: Settings) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = pending(context, RefreshReceiver.ACTION_REMINDER, 11)
        if (!settings.reminderOn) {
            am.cancel(pi)
            return
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextReminder(ZonedDateTime.now(), settings.reminderMinutes), pi)
    }

    /** Next time of day [minutes] after [now]: today if still ahead, else tomorrow. */
    fun nextReminder(now: ZonedDateTime, minutes: Int): Long {
        val time = LocalTime.of(minutes / 60, minutes % 60)
        var at = now.toLocalDate().atTime(time).atZone(now.zone)
        if (!at.isAfter(now)) at = LocalDate.from(now).plusDays(1).atTime(time).atZone(now.zone)
        return at.toInstant().toEpochMilli()
    }

    private fun pending(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        context, code,
        Intent(context, RefreshReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
