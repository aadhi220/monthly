package app.monthly.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow

/** Small app settings in SharedPreferences. The budget itself lives in the database. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Light, dark or the system's choice, and true black when dark. Screens follow it at once. */
    val theme = MutableStateFlow(
        ThemeChoice(
            runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            prefs.getBoolean("pure_black", false),
        ),
    )

    fun setTheme(t: ThemeChoice) {
        prefs.edit { putString("theme_mode", t.mode.name).putBoolean("pure_black", t.pureBlack) }
        theme.value = t
    }

    /** Categories, accounts and the first budget have been created. */
    var seededV2: Boolean
        get() = prefs.getBoolean("seeded_v2", false)
        set(v) = prefs.edit { putBoolean("seeded_v2", v) }

    /** Used when the notification text names no category. 0 = "Others". */
    var defaultCategoryId: Long
        get() = prefs.getLong("default_category_id", 0L)
        set(v) = prefs.edit { putLong("default_category_id", v) }

    /** Used when no account is picked. 0 = first account (Bank). */
    var defaultAccountId: Long
        get() = prefs.getLong("default_account_id", 0L)
        set(v) = prefs.edit { putLong("default_account_id", v) }

    var showNotification: Boolean
        get() = prefs.getBoolean("show_notification", true)
        set(v) = prefs.edit { putBoolean("show_notification", v) }

    var reminderOn: Boolean
        get() = prefs.getBoolean("reminder_on", true)
        set(v) = prefs.edit { putBoolean("reminder_on", v) }

    /** Daily reminder time, minutes after midnight. */
    var reminderMinutes: Int
        get() = prefs.getInt("reminder_minutes", 21 * 60)
        set(v) = prefs.edit { putInt("reminder_minutes", v) }

    /** The first-launch "monthly budget" question has been answered. */
    var budgetAsked: Boolean
        get() = prefs.getBoolean("budget_asked", false)
        set(v) = prefs.edit { putBoolean("budget_asked", v) }

    /** Last update check, epoch millis. */
    var lastUpdateCheck: Long
        get() = prefs.getLong("last_update_check", 0L)
        set(v) = prefs.edit { putLong("last_update_check", v) }

    /** Newer release found by the last check, as JSON (tag, apkUrl, size, notes); empty when none. */
    var pendingUpdate: String
        get() = prefs.getString("pending_update", "") ?: ""
        set(v) = prefs.edit { putString("pending_update", v) }

    /** Dashboard view: "DAY", "WEEK" or "MONTH". */
    var viewSpan: String
        get() = prefs.getString("view_span", "MONTH") ?: "MONTH"
        set(v) = prefs.edit { putString("view_span", v) }

    /**
     * Last month ("2026-11") whose leftover the user marked as moved to Savings. Only read once,
     * to move it into the settlements table (`Repository.moveSavingsDone`); empty after that.
     */
    var savingsDoneMonth: String
        get() = prefs.getString("savings_done_month", "") ?: ""
        set(v) = prefs.edit { putString("savings_done_month", v) }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** [pureBlack]: a true black background in dark mode, for AMOLED screens. */
data class ThemeChoice(val mode: ThemeMode = ThemeMode.SYSTEM, val pureBlack: Boolean = false)
