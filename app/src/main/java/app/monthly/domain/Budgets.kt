package app.monthly.domain

import java.time.YearMonth

/** A monthly budget that applies from [fromMonth] until a later entry replaces it. */
data class BudgetEntry(val fromMonth: YearMonth, val amountPaise: Long)

object Budgets {
    const val DEFAULT_PAISE = 1_000_000L

    /** Budget for [month]: the latest entry starting on or before it, else the earliest entry, else the default. */
    fun forMonth(month: YearMonth, entries: List<BudgetEntry>): Long =
        entries.filter { it.fromMonth <= month }.maxByOrNull { it.fromMonth }?.amountPaise
            ?: entries.minByOrNull { it.fromMonth }?.amountPaise
            ?: DEFAULT_PAISE
}
