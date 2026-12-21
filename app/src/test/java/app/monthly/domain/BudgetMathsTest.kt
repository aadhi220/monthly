package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** Spends for other people and spends from a pot stay out of the budget, but not out of paid-with. */
class BudgetMathsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val dec = YearMonth.of(2026, 12)
    private val food = 1L
    private val bills = 2L
    private val bank = 10L
    private val card = 11L
    private val friend = 100L
    private val wifiPot = 200L

    private fun at(d: Int) = LocalDateTime.of(2026, 12, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private val me = ExpenseAmount(50_000, at(1), food, bank)
    private val forSomeoneElse = ExpenseAmount(25_000, at(2), bills, card, owedPaise = 25_000, personId = friend)
    private val split = ExpenseAmount(80_000, at(2), food, card, owedPaise = 35_000 + 45_000, personId = friend)
    private val fromPot = ExpenseAmount(60_000, at(3), bills, card, potId = wifiPot)
    private val all = listOf(me, forSomeoneElse, split, fromPot)

    @Test fun eachKindCountsItsOwnPart() {
        assertEquals(50_000L, me.budgetPaise)
        assertEquals(0L, forSomeoneElse.budgetPaise)
        assertEquals(0L, split.budgetPaise) // friend's share is the whole 800 here
        assertEquals(0L, fromPot.budgetPaise)
        val half = ExpenseAmount(80_000, at(2), food, card, owedPaise = 45_000, personId = friend)
        assertEquals(35_000L, half.budgetPaise)
        assertEquals(45_000L, half.outsidePaise)
    }

    @Test fun monthCountsOnlyTheBudgetPart() {
        val half = split.copy(owedPaise = 45_000)
        val s = MonthTotals.compute(dec, 1_000_000, listOf(me, forSomeoneElse, half, fromPot), zone)
        assertEquals(50_000L + 35_000L, s.spentPaise)
        assertEquals(1_000_000L - 85_000L, s.leftPaise)
        // Categories: budget part only; bills had nothing against the budget, so it's left out.
        assertEquals(listOf(Share(food, 85_000)), s.byCategory)
        // Paid with: full amounts, as on the card statement.
        assertEquals(listOf(Share(card, 25_000 + 80_000 + 60_000), Share(bank, 50_000)), s.byAccount)
        assertEquals(50_000L + 25_000 + 80_000 + 60_000, s.paidPaise)
        // Outside the budget: the pot, and what was spent for others.
        assertEquals(listOf(Share(wifiPot, 60_000)), s.byPot)
        assertEquals(25_000L + 45_000L, s.forOthersPaise)
        assertEquals(s.paidPaise, s.spentPaise + s.byPot.sumOf { it.amountPaise } + s.forOthersPaise)
    }

    @Test fun dayAndWeekCountOnlyTheBudgetPart() {
        val day = PeriodTotals.compute(Period(Span.DAY, LocalDate.of(2026, 12, 2)), all, zone)
        assertEquals(0L, day.spentPaise)
        assertEquals(0, day.count)
        assertEquals(listOf(Share(card, 25_000 + 80_000)), day.byAccount)
        val week = PeriodTotals.compute(Period(Span.WEEK, LocalDate.of(2026, 12, 2)), all, zone)
        assertEquals(50_000L, week.spentPaise)
        assertEquals(1, week.count)
        assertEquals(50_000L, week.perDay.first { it.first == LocalDate.of(2026, 12, 1) }.second)
        assertEquals(0L, week.perDay.first { it.first == LocalDate.of(2026, 12, 3) }.second)
    }

    @Test fun spentTodayLeavesOutOthersAndPots() {
        assertEquals(0L, MonthTotals.spentOn(LocalDate.of(2026, 12, 2), all, zone))
        assertEquals(50_000L, MonthTotals.spentOn(LocalDate.of(2026, 12, 1), all, zone))
    }

    @Test fun potSpendForSomeoneElseIsOnlyInThePot() {
        val e = ExpenseAmount(10_000, at(4), bills, card, owedPaise = 10_000, personId = friend, potId = wifiPot)
        val s = MonthTotals.compute(dec, 1_000_000, listOf(e), zone)
        assertEquals(0L, s.spentPaise)
        assertEquals(listOf(Share(wifiPot, 10_000)), s.byPot)
        assertEquals(0L, s.forOthersPaise)
    }

    @Test fun analysisFiltersByWhoAndBudget() {
        val half = split.copy(owedPaise = 45_000)
        val list = listOf(me, forSomeoneElse, half, fromPot)
        val span = DateSpan.month(dec)
        val budgets = listOf(BudgetEntry(dec, 1_000_000))

        val everything = Analysis.compute(AnalysisFilter(span), list, budgets, zone)
        assertEquals(50_000L + 25_000 + 80_000 + 60_000, everything.spentPaise)
        assertEquals(85_000L, everything.budgetCountedPaise)

        val mine = Analysis.compute(AnalysisFilter(span, forWhom = ForWhom.ME), list, budgets, zone)
        assertEquals(50_000L + 35_000 + 60_000, mine.spentPaise)
        assertEquals(3, mine.count)
        assertEquals(85_000L, mine.budgetCountedPaise)

        val others = Analysis.compute(AnalysisFilter(span, forWhom = ForWhom.OTHERS), list, budgets, zone)
        assertEquals(25_000L + 45_000, others.spentPaise)
        assertEquals(2, others.count)
        assertEquals(0L, others.budgetCountedPaise)

        val pot = Analysis.compute(AnalysisFilter(span, budgetIds = setOf(wifiPot)), list, budgets, zone)
        assertEquals(60_000L, pot.spentPaise)
        assertEquals(listOf(Share(bills, 60_000)), pot.byCategory)

        val monthly = Analysis.compute(AnalysisFilter(span, budgetIds = setOf(AnalysisFilter.MONTHLY_BUDGET)), list, budgets, zone)
        assertEquals(50_000L + 25_000 + 80_000, monthly.spentPaise)
    }
}
