package app.monthly.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test fun formatsIndianGrouping() {
        assertEquals("₹0", Money.format(0))
        assertEquals("₹999", Money.format(99_900))
        assertEquals("₹1,000", Money.format(100_000))
        assertEquals("₹12,000", Money.format(1_200_000))
        assertEquals("₹1,23,456.50", Money.format(12_345_650))
        assertEquals("₹1,00,00,000", Money.format(1_000_000_000))
        assertEquals("-₹2,500.05", Money.format(-250_005))
    }

    @Test fun parsesAmounts() {
        assertEquals(45_000L, Money.parse("450"))
        assertEquals(120_000L, Money.parse("₹1,200"))
        assertEquals(9_950L, Money.parse("99.5"))
        assertEquals(9_955L, Money.parse(" 99.55 "))
        assertNull(Money.parse("0"))
        assertNull(Money.parse("99.555"))
        assertNull(Money.parse("abc"))
        assertNull(Money.parse("-5"))
        assertNull(Money.parse(""))
    }

    @Test fun shortForm() {
        assertEquals("₹450", Money.short(45_000))
        assertEquals("₹1k", Money.short(1_00_000))
        assertEquals("₹1.2k", Money.short(1_25_000))
        assertEquals("₹12k", Money.short(12_50_000))
        assertEquals("₹1.5L", Money.short(1_50_00_000))
    }

    @Test fun inputRoundTrips() {
        assertEquals("450", Money.toInput(45_000))
        assertEquals("99.50", Money.toInput(9_950))
        assertEquals(9_950L, Money.parse(Money.toInput(9_950)))
    }
}
