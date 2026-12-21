package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class SettlementTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val dec = YearMonth.of(2026, 12)
    private val bank = 10L
    private val card = 11L
    private val potA = 200L
    private val potB = 201L
    private val friend = 100L

    private fun at(m: YearMonth, d: Int) = LocalDateTime.of(m.year, m.monthValue, d, 12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun summary(month: YearMonth, budgets: List<BudgetEntry>, spends: List<ExpenseAmount>) =
        MonthTotals.compute(month, Budgets.forMonth(month, budgets), spends, zone)

    @Test fun leftoverGoesToSavings() {
        val s = MonthSettlement.of(summary(dec, listOf(BudgetEntry(dec, 1_000_000)), listOf(ExpenseAmount(600_000, at(dec, 3), 1, bank))))
        assertEquals(1_000_000, s.budgetPaise)
        assertEquals(600_000, s.countedPaise)
        assertEquals(400_000, s.leftoverPaise)
        assertEquals(0, s.overPaise)
        assertEquals("Leftover ₹4,000 → move to Savings", s.text())
    }

    @Test fun overComesFromEmergency() {
        val s = MonthSettlement.of(summary(dec, listOf(BudgetEntry(dec, 1_000_000)), listOf(ExpenseAmount(1_250_000, at(dec, 3), 1, card))))
        assertEquals(0, s.leftoverPaise)
        assertEquals(250_000, s.overPaise)
        assertEquals("Over ₹2,500 → take from Emergency", s.text())
    }

    @Test fun exactlyTheBudget() {
        val s = MonthSettlement.of(summary(dec, listOf(BudgetEntry(dec, 500_000)), listOf(ExpenseAmount(500_000, at(dec, 3), 1, bank))))
        assertEquals(0, s.leftoverPaise)
        assertEquals(0, s.overPaise)
        assertEquals("Spent exactly the budget", s.text())
    }

    @Test fun potsAndOthersStayOutOfTheBudget() {
        val spends = listOf(
            ExpenseAmount(300_000, at(dec, 1), 1, bank),
            ExpenseAmount(80_000, at(dec, 2), 1, card, potId = potA),
            ExpenseAmount(20_000, at(dec, 9), 1, card, potId = potA),
            ExpenseAmount(150_000, at(dec, 4), 1, card, potId = potB),
            // A split: 40,000 mine, 60,000 theirs.
            ExpenseAmount(100_000, at(dec, 5), 1, card, owedPaise = 60_000, personId = friend),
        )
        val s = MonthSettlement.of(summary(dec, listOf(BudgetEntry(dec, 1_000_000)), spends))
        assertEquals(340_000, s.countedPaise)
        assertEquals(660_000, s.leftoverPaise)
        assertEquals(listOf(Share(potB, 150_000), Share(potA, 100_000)), s.byPot)
        assertEquals(250_000, s.potsPaise)
        assertEquals(60_000, s.forOthersPaise)
    }

    @Test fun monthWithNoBudgetChangeUsesTheEarlierBudget() {
        // The budget was set in October and not changed since: December settles against it.
        val budgets = listOf(BudgetEntry(YearMonth.of(2026, 10), 800_000))
        val s = MonthSettlement.of(summary(dec, budgets, listOf(ExpenseAmount(500_000, at(dec, 3), 1, bank))))
        assertEquals(800_000, s.budgetPaise)
        assertEquals(300_000, s.leftoverPaise)
        // A later change doesn't reach back.
        val later = budgets + BudgetEntry(YearMonth.of(2027, 1), 900_000)
        assertEquals(800_000, MonthSettlement.of(summary(dec, later, emptyList())).budgetPaise)
    }

    @Test fun dashboardAsksForLastMonthUntilSettled() {
        val last = summary(dec, listOf(BudgetEntry(dec, 1_000_000)), listOf(ExpenseAmount(100, at(dec, 3), 1, bank)))
        val jan1 = LocalDate.of(2027, 1, 1)
        assertEquals(dec, MonthSettlement.toSettle(jan1, last, emptySet()))
        assertEquals(dec, MonthSettlement.toSettle(LocalDate.of(2027, 1, 20), last, setOf(YearMonth.of(2026, 11))))
        assertNull(MonthSettlement.toSettle(jan1, last, setOf(dec)))
        // Still in December: nothing to settle yet.
        assertNull(MonthSettlement.toSettle(LocalDate.of(2026, 12, 31), last, emptySet()))
        // Nothing logged in December.
        assertNull(MonthSettlement.toSettle(jan1, summary(dec, emptyList(), emptyList()), emptySet()))
        // Only pot spends: still worth settling (the pot totals).
        val potOnly = summary(dec, emptyList(), listOf(ExpenseAmount(100, at(dec, 3), 1, card, potId = potA)))
        assertEquals(dec, MonthSettlement.toSettle(jan1, potOnly, emptySet()))
    }
}
