package app.monthly.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The dates an analysis covers, first and last day inclusive. */
data class DateSpan(val start: LocalDate, val end: LocalDate) {
    /** True when the span is exactly one calendar month, so it has a budget to compare with. */
    val wholeMonth: YearMonth?
        get() = YearMonth.from(start).takeIf { start.dayOfMonth == 1 && end == it.atEndOfMonth() }

    fun bounds(zone: ZoneId): Pair<Long, Long> =
        start.atStartOfDay(zone).toInstant().toEpochMilli() to end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** "December", "November 2025", "Oct – Dec", or "3–9 Dec". */
    fun label(today: LocalDate): String {
        wholeMonth?.let { m ->
            val name = m.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            return if (m.year == today.year) name else "$name ${m.year}"
        }
        if (start.dayOfMonth == 1 && end == YearMonth.from(end).atEndOfMonth()) {
            val fmt = DateTimeFormatter.ofPattern(if (end.year == today.year) "MMM" else "MMM yyyy")
            return "${start.format(fmt)} – ${end.format(fmt)}"
        }
        val dm = DateTimeFormatter.ofPattern("d MMM")
        return if (start.month == end.month && start.year == end.year) "${start.dayOfMonth}–${end.format(dm)}"
        else "${start.format(dm)} – ${end.format(dm)}"
    }

    companion object {
        fun month(m: YearMonth) = DateSpan(m.atDay(1), m.atEndOfMonth())

        /** The [count] months ending with [last], as one span. */
        fun months(last: YearMonth, count: Int) = DateSpan(last.minusMonths(count - 1L).atDay(1), last.atEndOfMonth())
    }
}

/** Whose part of a spend to look at: my own, or what was spent for other people. */
enum class ForWhom { ME, OTHERS }

/**
 * What to look at: a date span, and which categories, accounts and budgets (empty = all).
 * [budgetIds] holds pot ids, and [MONTHLY_BUDGET] for spends from the monthly budget.
 * With [forWhom] set, each spend counts only that part of its amount; otherwise the full amount.
 */
data class AnalysisFilter(
    val span: DateSpan,
    val categoryIds: Set<Long> = emptySet(),
    val accountIds: Set<Long> = emptySet(),
    val forWhom: ForWhom? = null,
    val budgetIds: Set<Long> = emptySet(),
) {
    /** The part of [e] this filter looks at. */
    fun amountOf(e: ExpenseAmount): Long = when (forWhom) {
        null -> e.amountPaise
        ForWhom.ME -> e.minePaise
        ForWhom.OTHERS -> e.owedPaise
    }

    /** Every filter except the category one, so the category breakdown can show all of them. */
    fun matchesExceptCategory(e: ExpenseAmount) =
        (accountIds.isEmpty() || e.accountId in accountIds) &&
            (budgetIds.isEmpty() || (e.potId ?: MONTHLY_BUDGET) in budgetIds) &&
            (forWhom == null || amountOf(e) > 0)

    fun matches(e: ExpenseAmount) = (categoryIds.isEmpty() || e.categoryId in categoryIds) && matchesExceptCategory(e)

    val isFiltered: Boolean
        get() = categoryIds.isNotEmpty() || accountIds.isNotEmpty() || forWhom != null || budgetIds.isNotEmpty()

    companion object {
        /** The monthly budget in [budgetIds]. Pot ids start at 1. */
        const val MONTHLY_BUDGET = 0L
    }
}

data class AnalysisResult(
    val filter: AnalysisFilter,
    /** The matching spends, counted as [AnalysisFilter.amountOf]. */
    val spentPaise: Long,
    val count: Int,
    /** How much of the matching spends counts against the monthly budget. */
    val budgetCountedPaise: Long,
    /** Spent per category in the span, largest first, after the account filter (not the category filter). */
    val byCategory: List<Share>,
    /** The month's budget when the span is one whole month, else null. */
    val budgetPaise: Long?,
    /** Spent with the same category and account filter in each of the 6 months ending with the span's last month. */
    val trend: List<Pair<YearMonth, Long>>,
)

object Analysis {
    const val TREND_MONTHS = 6

    /** Dates to load so [compute] has everything for the span and the trend. */
    fun loadSpan(filter: AnalysisFilter): DateSpan {
        val trend = DateSpan.months(YearMonth.from(filter.span.end), TREND_MONTHS)
        return DateSpan(minOf(filter.span.start, trend.start), maxOf(filter.span.end, trend.end))
    }

    fun compute(filter: AnalysisFilter, expenses: List<ExpenseAmount>, budgets: List<BudgetEntry>, zone: ZoneId): AnalysisResult {
        val (start, end) = filter.span.bounds(zone)
        val inSpan = expenses.filter { it.atMillis in start until end }
        // The category breakdown ignores the category filter, so every category stays tappable.
        val forBreakdown = inSpan.filter(filter::matchesExceptCategory)
        val matching = inSpan.filter(filter::matches)
        val byCategory = MonthTotals.shares(forBreakdown, { it.categoryId }, filter::amountOf)
        val last = YearMonth.from(filter.span.end)
        val trend = (Analysis.TREND_MONTHS - 1 downTo 0).map { i ->
            val m = last.minusMonths(i.toLong())
            val (ms, me) = MonthTotals.bounds(m, zone)
            m to expenses.filter { it.atMillis in ms until me && filter.matches(it) }.sumOf(filter::amountOf)
        }
        return AnalysisResult(
            filter,
            matching.sumOf(filter::amountOf),
            matching.size,
            if (filter.forWhom == ForWhom.OTHERS) 0 else matching.sumOf { it.budgetPaise },
            byCategory,
            filter.span.wholeMonth?.let { Budgets.forMonth(it, budgets) },
            trend,
        )
    }

    fun dayOf(atMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(atMillis).atZone(zone).toLocalDate()
}
