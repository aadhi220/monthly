package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickTextTest {
    private val cats = listOf(
        Named(1, "Food & Dining"),
        Named(2, "Groceries"),
        Named(3, "Fuel & Transport"),
        Named(9, "Others"),
    )
    private val accs = listOf(Named(10, "Bank"), Named(11, "Credit card"), Named(12, "Debit card"), Named(13, "Cash"))

    private fun p(t: String) = QuickText.parse(t, cats, accs, 9, 10)

    @Test fun amountOnlyUsesDefaults() {
        assertEquals(QuickEntry(45_000, 9, 10, ""), p("450"))
    }

    @Test fun categoryAndAccountInEitherOrder() {
        assertEquals(QuickEntry(45_000, 1, 11, "biryani"), p("450 food credit biryani"))
        assertEquals(QuickEntry(45_000, 1, 11, ""), p("450 credit food"))
        assertEquals(QuickEntry(120_000, 3, 10, ""), p("₹1,200 fuel"))
        assertEquals(QuickEntry(5_000, 9, 13, "chai"), p("50 cash chai"))
    }

    @Test fun ambiguousOrUnknownWordBecomesNote() {
        assertEquals(QuickEntry(8_000, 9, 10, "card tea"), p("80 card tea")) // "card" fits two accounts
        assertEquals(QuickEntry(8_000, 9, 10, "tea snacks"), p("80 tea snacks"))
    }

    @Test fun badInput() {
        assertNull(p("food 450"))
        assertNull(p("   "))
        assertNull(QuickText.parse("450", emptyList(), accs, 9, 10))
    }

    @Test fun missingDefaultsFallBack() {
        val e = QuickText.parse("10", cats, accs, 99, 99)!!
        assertEquals(9L, e.categoryId) // last category ("Others" is seeded last)
        assertEquals(10L, e.accountId)
    }
}
