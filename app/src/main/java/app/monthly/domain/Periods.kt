package app.monthly.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** What the dashboard shows: one day, one week (Monday to Sunday) or one calendar month. */
enum class Span { DAY, WEEK, MONTH }

/** A span of time around [anchor]: the day itself, its Monday-to-Sunday week, or its month. */
data class Period(val span: Span, val anchor: LocalDate) {
    val start: LocalDate
        get() = when (span) {
            Span.DAY -> anchor
            Span.WEEK -> anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            Span.MONTH -> anchor.withDayOfMonth(1)
        }

    /** Last day, inclusive. */
    val end: LocalDate
        get() = when (span) {
            Span.DAY -> anchor
            Span.WEEK -> start.plusDays(6)
            Span.MONTH -> YearMonth.from(anchor).atEndOfMonth()
        }

    val month: YearMonth get() = YearMonth.from(anchor)
    val days: List<LocalDate> get() = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()

    fun contains(date: LocalDate) = !date.isBefore(start) && !date.isAfter(end)

    /** Start (inclusive) and end (exclusive) in epoch millis. */
    fun bounds(zone: ZoneId): Pair<Long, Long> =
        start.atStartOfDay(zone).toInstant().toEpochMilli() to end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** The next or previous period of the same span. The anchor never goes past [today]. */
    fun shift(delta: Int, today: LocalDate): Period {
        val moved = when (span) {
            Span.DAY -> anchor.plusDays(delta.toLong())
            Span.WEEK -> anchor.plusWeeks(delta.toLong())
            Span.MONTH -> anchor.plusMonths(delta.toLong())
        }
        return copy(anchor = if (moved.isAfter(today)) today else moved)
    }

    /** True while this period holds [today], so there is nothing later to step to. */
    fun isCurrent(today: LocalDate) = contains(today)

    /** "Today", "Yesterday", "Wed, 2 Dec"; "This week", "Last week", "23–29 Nov"; "December". */
    fun label(today: LocalDate): String = when (span) {
        Span.DAY -> when (anchor) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> anchor.format(if (anchor.year == today.year) DAY else DAY_YEAR)
        }
        Span.WEEK -> {
            val thisWeek = Period(Span.WEEK, today)
            when (start) {
                thisWeek.start -> "This week"
                thisWeek.start.minusWeeks(1) -> "Last week"
                else -> weekRange()
            }
        }
        Span.MONTH -> {
            val name = anchor.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
            if (anchor.year == today.year) name else "$name ${anchor.year}"
        }
    }

    /** "23–29 Nov", or "30 Nov – 6 Dec" across months. */
    fun weekRange(): String =
        if (start.month == end.month) "${start.dayOfMonth}–${end.format(DAY_MONTH)}"
        else "${start.format(DAY_MONTH)} – ${end.format(DAY_MONTH)}"

    /** "spent today", "spent yesterday", "spent this week", "spent last week", else "spent that day" / "that week". */
    fun spentPhrase(today: LocalDate): String = when (span) {
        Span.DAY -> when (anchor) {
            today -> "spent today"
            today.minusDays(1) -> "spent yesterday"
            else -> "spent that day"
        }
        Span.WEEK -> when (start) {
            Period(Span.WEEK, today).start -> "spent this week"
            Period(Span.WEEK, today).start.minusWeeks(1) -> "spent last week"
            else -> "spent that week"
        }
        Span.MONTH -> "spent"
    }

    private companion object {
        val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
        val DAY_YEAR: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
        val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
    }
}

/** What was spent in a day or a week. No budget: only the month has one. */
data class PeriodSummary(
    val period: Period,
    val spentPaise: Long,
    val count: Int,
    val byCategory: List<Share>,
    val byAccount: List<Share>,
    /** Spent on each day of the period, in order. */
    val perDay: List<Pair<LocalDate, Long>>,
)

object PeriodTotals {
    /** Like the month: spent, count and categories are budget spends; paid-with is full amounts. */
    fun compute(period: Period, expenses: List<ExpenseAmount>, zone: ZoneId): PeriodSummary {
        val (start, end) = period.bounds(zone)
        val inside = expenses.filter { it.atMillis in start until end }
        val counted = inside.filter { it.budgetPaise > 0 }
        val byDay = inside.groupBy { java.time.Instant.ofEpochMilli(it.atMillis).atZone(zone).toLocalDate() }
        return PeriodSummary(
            period,
            inside.sumOf { it.budgetPaise },
            counted.size,
            MonthTotals.shares(inside, { it.categoryId }, { it.budgetPaise }),
            MonthTotals.shares(inside, { it.accountId }, { it.amountPaise }),
            period.days.map { d -> d to (byDay[d]?.sumOf { it.budgetPaise } ?: 0L) },
        )
    }
}
