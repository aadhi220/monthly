package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class MonthTotalsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val dec = YearMonth.of(2026, 12)
    private val budget = 1_000_000L
    private val food = 1L
    private val fuel = 2L
    private val bank = 10L
    private val card = 11L

    private fun at(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private val spends = listOf(
        ExpenseAmount(25_000, at(2026, 12, 1, 0, 0), food, bank), // first instant of the month
        ExpenseAmount(300_000, at(2026, 12, 31, 23, 59), fuel, card),
        ExpenseAmount(10_000, at(2026, 12, 15), food, card),
        ExpenseAmount(999_900, at(2026, 11, 30, 23, 59), food, bank), // last month
        ExpenseAmount(999_900, at(2027, 1, 1, 0, 0), food, bank), // next month
    )

    @Test fun totalsAndSharesForTheMonth() {
        val s = MonthTotals.compute(dec, budget, spends, zone)
        assertEquals(335_000L, s.spentPaise)
        assertEquals(665_000L, s.leftPaise)
        assertFalse(s.isOver)
        assertEquals(listOf(Share(fuel, 300_000), Share(food, 35_000)), s.byCategory)
        assertEquals(listOf(Share(card, 310_000), Share(bank, 25_000)), s.byAccount)
    }

    @Test fun resetsNextMonthWithoutCarryOver() {
        val jan = MonthTotals.compute(YearMonth.of(2027, 1), budget, spends, zone)
        assertEquals(999_900L, jan.spentPaise)
        assertEquals(budget - 999_900L, jan.leftPaise) // December's leftover is not added
    }

    @Test fun overBudget() {
        val s = MonthTotals.compute(dec, 300_000, spends, zone)
        assertTrue(s.isOver)
        assertEquals(35_000L, s.overPaise)
        assertEquals(-35_000L, s.leftPaise)
        assertEquals(1f, s.progress)
        assertEquals(0L, s.perDayPaise(LocalDate.of(2026, 12, 20)))
    }

    @Test fun perDayCountsToday() {
        val s = MonthTotals.compute(dec, budget, emptyList(), zone)
        assertEquals(31, s.daysLeft(LocalDate.of(2026, 12, 1)))
        assertEquals(1, s.daysLeft(LocalDate.of(2026, 12, 31)))
        assertEquals(45_400L, s.perDayPaise(LocalDate.of(2026, 12, 10))) // ₹10,000 / 22 days = ₹454.54, shown as ₹454
        assertNull(s.perDayPaise(LocalDate.of(2027, 1, 2)))
    }

    @Test fun historyNewestFirstWithItsOwnBudget() {
        val budgets = listOf(BudgetEntry(YearMonth.of(2026, 11), 800_000), BudgetEntry(dec, budget))
        val h = MonthTotals.history(dec, 3, budgets, spends, zone)
        assertEquals(listOf(dec, YearMonth.of(2026, 11), YearMonth.of(2026, 10)), h.map { it.month })
        assertEquals(budget, h[0].budgetPaise)
        assertEquals(800_000L, h[1].budgetPaise)
        assertEquals(999_900L, h[1].spentPaise)
        assertEquals(0L, h[2].spentPaise)
    }

    @Test fun lateEntryCountsInItsDatesMonth() {
        val today = LocalDate.of(2026, 12, 2)
        val now = at(2026, 12, 2, 9, 30)
        val late = MonthTotals.atMillisFor(LocalDate.of(2026, 11, 30), today, now, zone)
        assertEquals(YearMonth.of(2026, 11), MonthTotals.monthOf(late, zone))
        assertEquals(now, MonthTotals.atMillisFor(today, today, now, zone))
    }

    @Test fun spentOnOneDay() {
        assertEquals(10_000L, MonthTotals.spentOn(LocalDate.of(2026, 12, 15), spends, zone))
    }
}
