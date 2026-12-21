package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CardsTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun cycleRunsFromDayAfterCloseToCloseDay() {
        val c = CardCycles.cycleOn(d("2026-12-10"), closeDay = 20, dueDay = 5)
        assertEquals(CardCycle(d("2026-11-21"), d("2026-12-20"), d("2027-01-05")), c)
        // After the close: the next cycle.
        assertEquals(CardCycle(d("2026-12-21"), d("2027-01-20"), d("2027-02-05")), CardCycles.cycleOn(d("2026-12-21"), 20, 5))
    }

    @Test fun spendOnCloseDayBelongsToClosingCycle() {
        val c = CardCycles.cycleOn(d("2026-12-20"), 20, 5)
        assertEquals(d("2026-12-20"), c.close)
        val spends = listOf(CardSpend(d("2026-11-20"), 100), CardSpend(d("2026-11-21"), 200), CardSpend(d("2026-12-20"), 400), CardSpend(d("2026-12-21"), 800))
        assertEquals(600, CardCycles.total(c, spends))
    }

    @Test fun closeDay31ClampsToShortMonths() {
        // February closes on its last day; March starts on the 1st.
        val feb = CardCycles.cycleOn(d("2027-02-15"), closeDay = 31, dueDay = 10)
        assertEquals(CardCycle(d("2027-02-01"), d("2027-02-28"), d("2027-03-10")), feb)
        assertEquals(CardCycle(d("2027-03-01"), d("2027-03-31"), d("2027-04-10")), CardCycles.cycleOn(d("2027-03-01"), 31, 10))
        // Leap year.
        assertEquals(d("2028-02-29"), CardCycles.cycleOn(d("2028-02-29"), 31, 10).close)
        // Close on the 30th: the February spend on the 29th of a leap year is in the cycle closing that day.
        assertEquals(CardCycle(d("2028-01-31"), d("2028-02-29"), d("2028-03-10")), CardCycles.cycleOn(d("2028-02-29"), 30, 10))
        assertEquals(d("2028-03-01"), CardCycles.cycleOn(d("2028-03-01"), 30, 10).start)
    }

    @Test fun dueDayAfterCloseInSameMonthOrNext() {
        assertEquals(d("2026-12-28"), CardCycles.dueAfter(d("2026-12-10"), 28))
        assertEquals(d("2027-01-05"), CardCycles.dueAfter(d("2026-12-25"), 5))
        // Due on the close day itself means the next month.
        assertEquals(d("2027-01-25"), CardCycles.dueAfter(d("2026-12-25"), 25))
        // Due day 31 after a January close lands on February's last day.
        assertEquals(d("2027-01-31"), CardCycles.dueAfter(d("2027-01-15"), 31))
        assertEquals(d("2027-02-28"), CardCycles.dueAfter(d("2027-01-31"), 31))
    }

    @Test fun previousCycle() {
        val c = CardCycles.cycleOn(d("2027-03-10"), 31, 10)
        assertEquals(CardCycle(d("2027-02-01"), d("2027-02-28"), d("2027-03-10")), CardCycles.previous(c, 31, 10))
    }

    @Test fun setAsideSums() {
        val from = d("2026-12-01")
        val spends = listOf(CardSpend(d("2026-11-30"), 99_900), CardSpend(d("2026-12-01"), 40_000), CardSpend(d("2026-12-15"), 60_000))
        // Before anything is set aside: move all of it.
        var s = CardTracker.status(from, spends, emptyList())
        assertEquals(100_000, s.owedPaise)
        assertEquals(0, s.heldPaise)
        assertEquals(100_000, s.moveNowPaise)
        assertTrue(s.isShort)

        val moves = mutableListOf(CardMove(CardMoveKind.SET_ASIDE, 30_000, from), CardMove(CardMoveKind.SET_ASIDE, 50_000, d("2026-12-16")))
        s = CardTracker.status(from, spends, moves)
        assertEquals(20_000, s.moveNowPaise)

        // Paying the bill lowers what's owed and what's held by the same amount.
        moves += CardMove(CardMoveKind.BILL_PAID, 70_000, d("2026-12-20"))
        s = CardTracker.status(from, spends, moves)
        assertEquals(30_000, s.owedPaise)
        assertEquals(10_000, s.heldPaise)
        assertEquals(20_000, s.moveNowPaise)

        // Over-saving shows as extra.
        moves += CardMove(CardMoveKind.SET_ASIDE, 25_000, d("2026-12-21"))
        s = CardTracker.status(from, spends, moves)
        assertEquals(-5_000, s.moveNowPaise)
        assertFalse(s.isShort)
    }

    @Test fun movesBeforeTrackFromDontCount() {
        val moves = listOf(CardMove(CardMoveKind.SET_ASIDE, 10_000, d("2026-11-01")), CardMove(CardMoveKind.SET_ASIDE, 5_000, d("2026-12-01")))
        val s = CardTracker.status(d("2026-12-01"), listOf(CardSpend(d("2026-12-02"), 8_000)), moves)
        assertEquals(5_000, s.heldPaise)
        assertEquals(3_000, s.moveNowPaise)
    }

    @Test fun totalToMoveCountsOnlyShortCards() {
        val short = CardStatus(spentPaise = 50_000, setAsideTotalPaise = 20_000, billsPaidPaise = 0)
        val extra = CardStatus(spentPaise = 10_000, setAsideTotalPaise = 40_000, billsPaidPaise = 0)
        assertEquals(30_000, CardTracker.totalToMove(listOf(short, extra)))
    }

    @Test fun billPaidForCycle() {
        val c = CardCycles.cycleOn(d("2026-12-10"), 20, 5)
        assertNull(CardTracker.billPaidFor(c, listOf(CardMove(CardMoveKind.BILL_PAID, 1, d("2026-12-19")))))
        val paid = CardMove(CardMoveKind.BILL_PAID, 2, d("2027-01-03"))
        assertEquals(paid, CardTracker.billPaidFor(c, listOf(CardMove(CardMoveKind.SET_ASIDE, 5, d("2026-12-22")), paid)))
    }

    @Test fun statementCheck() {
        assertEquals("Matches", StatementCheck(1_234_50, 1_234_50).text())
        val more = StatementCheck(statementPaise = 150_000, loggedPaise = 120_000)
        assertEquals(30_000, more.differencePaise)
        assertFalse(more.matches)
        assertEquals("Statement ₹300 more than logged", more.text())
        assertEquals("Statement ₹50.25 less than logged", StatementCheck(100_000, 105_025).text())
    }

    @Test fun closedCyclesNewestFirstBackToFirstSpend() {
        val today = d("2027-03-10")
        val all = CardCycles.closedCycles(today, 20, 5, since = d("2026-12-25"))
        // Last closed: 21 Jan – 20 Feb; then 21 Dec – 20 Jan. The one closing 20 Dec ends before the first spend.
        assertEquals(listOf(d("2027-02-20"), d("2027-01-20")), all.map { it.close })
        // No spends at all: still the last closed cycle.
        assertEquals(listOf(d("2027-02-20")), CardCycles.closedCycles(today, 20, 5, since = null).map { it.close })
        // Capped.
        assertEquals(3, CardCycles.closedCycles(today, 20, 5, since = d("2020-01-01"), max = 3).size)
    }

    @Test fun unknownKindIsBank() {
        assertEquals(AccountKind.BANK, AccountKind.of(null))
        assertEquals(AccountKind.BANK, AccountKind.of("WHATEVER"))
        assertEquals(AccountKind.CARD, AccountKind.of("CARD"))
    }
}
