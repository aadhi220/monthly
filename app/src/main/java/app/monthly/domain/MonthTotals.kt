package app.monthly.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * One spend as the maths sees it. [owedPaise] is the part someone else owes back (the whole
 * amount when it was for someone else). A spend with a [potId] was paid from a savings pot.
 */
data class ExpenseAmount(
    val amountPaise: Long,
    val atMillis: Long,
    val categoryId: Long,
    val accountId: Long,
    val owedPaise: Long = 0,
    val potId: Long? = null,
    val personId: Long? = null,
) {
    /** My own part: the amount less what someone else owes back. */
    val minePaise: Long get() = (amountPaise - owedPaise).coerceAtLeast(0)

    /** What counts against the monthly budget: my own part, and nothing when a pot paid for it. */
    val budgetPaise: Long get() = if (potId != null) 0 else minePaise

    /** Paid with money that isn't the monthly budget's: a pot, or the part spent for someone else. */
    val outsidePaise: Long get() = amountPaise - budgetPaise
}

/** Spent in one category or one account. */
data class Share(val id: Long, val amountPaise: Long)

data class MonthSummary(
    val month: YearMonth,
    val budgetPaise: Long,
    val spentPaise: Long,
    /** Budget spends per category, largest first. */
    val byCategory: List<Share>,
    /** Full amounts per paid-with account (what the card or bank shows), largest first. */
    val byAccount: List<Share>,
    /** Full amounts paid from each pot this month, largest first. Outside the budget. */
    val byPot: List<Share> = emptyList(),
    /** Parts spent for other people this month (not from a pot). Outside the budget. */
    val forOthersPaise: Long = 0,
) {
    /** Everything paid this month, inside the budget or not. */
    val paidPaise: Long get() = byAccount.sumOf { it.amountPaise }
    /** Negative when over budget. */
    val leftPaise: Long get() = budgetPaise - spentPaise
    val isOver: Boolean get() = spentPaise > budgetPaise
    val overPaise: Long get() = (spentPaise - budgetPaise).coerceAtLeast(0)
    val progress: Float
        get() = if (budgetPaise <= 0) (if (spentPaise > 0) 1f else 0f)
        else (spentPaise.toDouble() / budgetPaise).coerceIn(0.0, 1.0).toFloat()

    /** Days left in the month counting [today]; 0 when [today] is not in this month. */
    fun daysLeft(today: LocalDate): Int =
        if (YearMonth.from(today) == month) month.lengthOfMonth() - today.dayOfMonth + 1 else 0

    /** Whole rupees that can be spent per day for the rest of the month; null when the month is not the current one. */
    fun perDayPaise(today: LocalDate): Long? {
        val days = daysLeft(today)
        if (days == 0) return null
        return if (leftPaise <= 0) 0 else leftPaise / days / 100 * 100
    }
}

object MonthTotals {
    /** Start (inclusive) and end (exclusive) of [month] in epoch millis, in [zone]. */
    fun bounds(month: YearMonth, zone: ZoneId): Pair<Long, Long> {
        val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }

    fun monthOf(atMillis: Long, zone: ZoneId): YearMonth = YearMonth.from(Instant.ofEpochMilli(atMillis).atZone(zone))

    /**
     * Totals for [month]. Expenses outside the month are left out. Spent and the category
     * shares count only what is against the budget; paid-with shares count full amounts.
     */
    fun compute(month: YearMonth, budgetPaise: Long, expenses: List<ExpenseAmount>, zone: ZoneId): MonthSummary {
        val (start, end) = bounds(month, zone)
        val inMonth = expenses.filter { it.atMillis in start until end }
        val potSpends = inMonth.filter { it.potId != null }
        return MonthSummary(
            month,
            budgetPaise,
            inMonth.sumOf { it.budgetPaise },
            shares(inMonth, { it.categoryId }, { it.budgetPaise }),
            shares(inMonth, { it.accountId }, { it.amountPaise }),
            shares(potSpends, { it.potId!! }, { it.amountPaise }),
            inMonth.filter { it.potId == null }.sumOf { it.owedPaise },
        )
    }

    /** Sums [amount] per [key], drops zero totals, largest first. */
    fun shares(list: List<ExpenseAmount>, key: (ExpenseAmount) -> Long, amount: (ExpenseAmount) -> Long): List<Share> =
        list.groupBy(key)
            .map { (id, l) -> Share(id, l.sumOf(amount)) }
            .filter { it.amountPaise > 0 }
            .sortedByDescending { it.amountPaise }

    /** Summaries for the [count] months ending with [last], newest first. */
    fun history(last: YearMonth, count: Int, budgets: List<BudgetEntry>, expenses: List<ExpenseAmount>, zone: ZoneId): List<MonthSummary> =
        (0 until count).map { i ->
            val m = last.minusMonths(i.toLong())
            compute(m, Budgets.forMonth(m, budgets), expenses, zone)
        }

    fun spentOn(day: LocalDate, expenses: List<ExpenseAmount>, zone: ZoneId): Long {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return expenses.filter { it.atMillis in start until end }.sumOf { it.budgetPaise }
    }

    /**
     * When a spend on [date] is stored: now if the date is today, else noon that day,
     * so it counts in the month of its date.
     */
    fun atMillisFor(date: LocalDate, today: LocalDate, nowMillis: Long, zone: ZoneId): Long =
        if (date == today) nowMillis else date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
}
