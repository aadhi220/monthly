package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OwedTest {
    private val friendA = 1L
    private val friendB = 2L
    private fun spend(amount: Long, owed: Long, person: Long?) = ExpenseAmount(amount, 0, 1, 1, owedPaise = owed, personId = person)

    @Test fun owedLessRepaymentsAndWriteOffs() {
        val spends = listOf(
            spend(80_000, 80_000, friendA), // movie, all theirs
            spend(25_000, 25_000, friendB), // phone top-up
            spend(50_000, 0, null), // mine
        )
        val repayments = listOf(
            RepaymentAmount(friendA, 45_000),
            RepaymentAmount(friendB, 25_000),
        )
        val rows = Owed.compute(spends, repayments)
        assertEquals(listOf(PersonOwed(friendA, 80_000, 45_000, 0), PersonOwed(friendB, 25_000, 25_000, 0)), rows)
        assertEquals(35_000L, rows[0].leftPaise)
        assertEquals(35_000L, Owed.total(rows))

        // Writing off the rest settles it.
        val settled = Owed.compute(spends, repayments + RepaymentAmount(friendA, 35_000, writeOff = true))
        assertEquals(0L, settled.first { it.personId == friendA }.leftPaise)
        assertEquals(35_000L, settled.first { it.personId == friendA }.writtenOffPaise)
        assertEquals(0L, Owed.total(settled))
    }

    @Test fun overpaymentDoesNotHideWhatOthersOwe() {
        val rows = Owed.compute(
            listOf(spend(10_000, 10_000, friendA), spend(5_000, 2_500, friendB)),
            listOf(RepaymentAmount(friendA, 12_000)),
        )
        assertEquals(-2_000L, rows.first { it.personId == friendA }.leftPaise)
        assertEquals(2_500L, Owed.total(rows))
    }

    @Test fun forChoiceToOwed() {
        assertEquals(0L, Owed.owedFor(ForChoice.ME, 10_000, 4_000))
        assertEquals(10_000L, Owed.owedFor(ForChoice.SOMEONE_ELSE, 10_000, 4_000))
        assertEquals(4_000L, Owed.owedFor(ForChoice.SPLIT, 10_000, 4_000))
        assertEquals(10_000L, Owed.owedFor(ForChoice.SPLIT, 10_000, 99_000))
        assertEquals(ForChoice.ME, Owed.choiceOf(null, 0, 10_000))
        assertEquals(ForChoice.SOMEONE_ELSE, Owed.choiceOf(friendA, 10_000, 10_000))
        assertEquals(ForChoice.SPLIT, Owed.choiceOf(friendA, 4_000, 10_000))
    }
}
