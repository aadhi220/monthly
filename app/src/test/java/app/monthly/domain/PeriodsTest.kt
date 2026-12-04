package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PeriodsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 4) // a Friday

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    @Test fun weekRunsMondayToSunday() {
        val w = Period(Span.WEEK, today)
        assertEquals(LocalDate.of(2026, 11, 30), w.start)
        assertEquals(LocalDate.of(2026, 12, 6), w.end)
        assertEquals(7, w.days.size)
        assertEquals("30 Nov – 6 Dec", w.weekRange())
        assertEquals("23–29 Nov", Period(Span.WEEK, LocalDate.of(2026, 11, 25)).weekRange())
    }

    @Test fun labels() {
        assertEquals("Today", Period(Span.DAY, today).label(today))
        assertEquals("Yesterday", Period(Span.DAY, today.minusDays(1)).label(today))
        assertEquals("Tue, 1 Dec", Period(Span.DAY, LocalDate.of(2026, 12, 1)).label(today))
        assertEquals("This week", Period(Span.WEEK, today).label(today))
        assertEquals("Last week", Period(Span.WEEK, today.minusWeeks(1)).label(today))
        assertEquals("16–22 Nov", Period(Span.WEEK, LocalDate.of(2026, 11, 18)).label(today))
        assertEquals("spent today", Period(Span.DAY, today).spentPhrase(today))
        assertEquals("spent yesterday", Period(Span.DAY, today.minusDays(1)).spentPhrase(today))
        assertEquals("spent that day", Period(Span.DAY, today.minusDays(2)).spentPhrase(today))
        assertEquals("spent last week", Period(Span.WEEK, today.minusWeeks(1)).spentPhrase(today))
    }

    @Test fun shiftStopsAtToday() {
        val d = Period(Span.DAY, today)
        assertEquals(today.minusDays(1), d.shift(-1, today).anchor)
        assertEquals(today, d.shift(1, today).anchor)
        assertEquals(today, Period(Span.WEEK, today.minusDays(3)).shift(1, today).anchor)
        assertEquals(LocalDate.of(2026, 11, 4), Period(Span.MONTH, today).shift(-1, today).anchor)
        assertTrue(Period(Span.WEEK, today.minusDays(4)).isCurrent(today)) // Monday of this week
        assertFalse(Period(Span.WEEK, today.minusDays(5)).isCurrent(today)) // last Sunday
    }

    @Test fun totalsForADayAndAWeek() {
        val spends = listOf(
            ExpenseAmount(10_000, at(2026, 12, 4, 0, 0), 1, 10), // first instant of today
            ExpenseAmount(5_000, at(2026, 12, 4, 23, 59), 2, 11),
            ExpenseAmount(20_000, at(2026, 11, 30), 1, 10), // Monday, same week, last month
            ExpenseAmount(99_900, at(2026, 11, 29, 23, 59), 1, 10), // last Sunday: previous week
            ExpenseAmount(99_900, at(2026, 12, 5, 0, 0), 1, 10), // tomorrow (Saturday): same week, not today
        )
        val day = PeriodTotals.compute(Period(Span.DAY, today), spends, zone)
        assertEquals(15_000L, day.spentPaise)
        assertEquals(2, day.count)
        assertEquals(listOf(Share(1, 10_000), Share(2, 5_000)), day.byCategory)

        val week = PeriodTotals.compute(Period(Span.WEEK, today), spends, zone)
        assertEquals(134_900L, week.spentPaise) // Mon ₹200 + Fri ₹150 + Sat ₹999
        assertEquals(4, week.count)
        assertEquals(20_000L, week.perDay[0].second)
        assertEquals(15_000L, week.perDay[4].second)
        assertEquals(99_900L, week.perDay[5].second)
        assertEquals(0L, week.perDay[6].second)
    }
}
