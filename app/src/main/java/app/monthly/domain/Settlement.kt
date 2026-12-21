package app.monthly.domain

import java.time.LocalDate
import java.time.YearMonth

/**
 * The month-end settlement of one month, from its [MonthSummary]. The budget part uses the
 * budget maths (my own part, nothing from pots); pots and spends for others are full amounts.
 */
data class MonthSettlement(
    val month: YearMonth,
    val budgetPaise: Long,
    /** What counted against the budget. */
    val countedPaise: Long,
    /** Full amounts paid from each pot, largest first. */
    val byPot: List<Share>,
    /** Parts spent for other people (not from a pot). */
    val forOthersPaise: Long,
) {
    /** Left of the budget, to move to Savings. 0 when over. */
    val leftoverPaise: Long get() = (budgetPaise - countedPaise).coerceAtLeast(0)
    /** Over the budget, taken from Emergency. 0 when not over. */
    val overPaise: Long get() = (countedPaise - budgetPaise).coerceAtLeast(0)
    val potsPaise: Long get() = byPot.sumOf { it.amountPaise }

    /** "Leftover ₹X → move to Savings", "Over ₹X → take from Emergency" or "Spent exactly the budget". */
    fun text(): String = when {
        overPaise > 0 -> "Over ${Money.format(overPaise)} → take from Emergency"
        leftoverPaise > 0 -> "Leftover ${Money.format(leftoverPaise)} → move to Savings"
        else -> "Spent exactly the budget"
    }

    companion object {
        fun of(s: MonthSummary) = MonthSettlement(s.month, s.budgetPaise, s.spentPaise, s.byPot, s.forOthersPaise)

        /**
         * The month the dashboard asks to settle on [today]: last month, from the 1st on,
         * until it is settled. Null when it is settled or nothing was logged in it.
         */
        fun toSettle(today: LocalDate, last: MonthSummary, settled: Set<YearMonth>): YearMonth? {
            val month = YearMonth.from(today).minusMonths(1)
            if (last.month != month || month in settled) return null
            return month.takeIf { last.paidPaise > 0 }
        }
    }
}
