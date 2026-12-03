package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class BudgetsTest {
    private val dec = YearMonth.of(2026, 12)

    @Test fun noEntriesUsesDefault() {
        assertEquals(Budgets.DEFAULT_PAISE, Budgets.forMonth(dec, emptyList()))
    }

    @Test fun latestEntryOnOrBeforeMonthWins() {
        val entries = listOf(BudgetEntry(dec, 1_000_000), BudgetEntry(YearMonth.of(2027, 3), 1_500_000))
        assertEquals(1_000_000L, Budgets.forMonth(dec, entries))
        assertEquals(1_000_000L, Budgets.forMonth(YearMonth.of(2027, 2), entries))
        assertEquals(1_500_000L, Budgets.forMonth(YearMonth.of(2027, 3), entries))
        assertEquals(1_500_000L, Budgets.forMonth(YearMonth.of(2028, 1), entries))
    }

    @Test fun monthsBeforeFirstEntryUseIt() {
        val entries = listOf(BudgetEntry(dec, 1_000_000))
        assertEquals(1_000_000L, Budgets.forMonth(YearMonth.of(2026, 6), entries))
    }
}
