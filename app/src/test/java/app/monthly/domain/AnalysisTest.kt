package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class AnalysisTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val dec = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 9)
    private val food = 1L
    private val fuel = 2L
    private val health = 3L
    private val bank = 10L
    private val card = 11L

    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    private val spends = listOf(
        ExpenseAmount(10_000, at(2026, 12, 1, 0), food, bank),
        ExpenseAmount(20_000, at(2026, 12, 5), food, card),
        ExpenseAmount(50_000, at(2026, 12, 7), fuel, card),
        ExpenseAmount(67_000, at(2026, 12, 8), health, bank),
        ExpenseAmount(30_000, at(2026, 11, 20), food, bank),
        ExpenseAmount(40_000, at(2026, 7, 3), food, bank),
        ExpenseAmount(99_900, at(2026, 6, 30), food, bank), // before the 6-month trend
    )
    private val budgets = listOf(BudgetEntry(YearMonth.of(2026, 1), 1_300_000))

    @Test fun wholeMonthWithBudget() {
        val r = Analysis.compute(AnalysisFilter(DateSpan.month(dec)), spends, budgets, zone)
        assertEquals(147_000L, r.spentPaise)
        assertEquals(4, r.count)
        assertEquals(1_300_000L, r.budgetPaise)
        assertEquals(listOf(Share(health, 67_000), Share(fuel, 50_000), Share(food, 30_000)), r.byCategory)
    }

    @Test fun categoryFilterKeepsFullBreakdown() {
        val r = Analysis.compute(AnalysisFilter(DateSpan.month(dec), categoryIds = setOf(food)), spends, budgets, zone)
        assertEquals(30_000L, r.spentPaise)
        assertEquals(2, r.count)
        assertEquals(3, r.byCategory.size) // still lists every category, so each can be tapped
    }

    @Test fun accountFilterNarrowsEverything() {
        val r = Analysis.compute(AnalysisFilter(DateSpan.month(dec), accountIds = setOf(card)), spends, budgets, zone)
        assertEquals(70_000L, r.spentPaise)
        assertEquals(listOf(Share(fuel, 50_000), Share(food, 20_000)), r.byCategory)
    }

    @Test fun trendIsSixMonthsWithTheSameFilter() {
        val r = Analysis.compute(AnalysisFilter(DateSpan.month(dec), categoryIds = setOf(food)), spends, budgets, zone)
        assertEquals((7..12).map { YearMonth.of(2026, it) }, r.trend.map { it.first })
        assertEquals(listOf(40_000L, 0L, 0L, 0L, 30_000L, 30_000L), r.trend.map { it.second })
    }

    @Test fun customRangeHasNoBudget() {
        val span = DateSpan(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 8))
        val r = Analysis.compute(AnalysisFilter(span), spends, budgets, zone)
        assertEquals(137_000L, r.spentPaise)
        assertNull(r.budgetPaise)
        assertEquals("5–8 Dec", span.label(today))
    }

    @Test fun labelsAndLoadSpan() {
        assertEquals("December", DateSpan.month(dec).label(today))
        assertEquals("November 2025", DateSpan.month(YearMonth.of(2025, 11)).label(today))
        assertEquals("Oct – Dec", DateSpan.months(dec, 3).label(today))
        assertEquals("28 Nov – 3 Dec", DateSpan(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 3)).label(today))
        val load = Analysis.loadSpan(AnalysisFilter(DateSpan.month(dec)))
        assertEquals(LocalDate.of(2026, 7, 1), load.start)
        assertEquals(LocalDate.of(2026, 12, 31), load.end)
    }
}
