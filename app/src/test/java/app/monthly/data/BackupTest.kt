package app.monthly.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val data = BackupData(
        budgets = listOf(BudgetEntity("2026-12", 1_000_000)),
        categories = listOf(CategoryEntity(1, "Food", "#E53935", 1), CategoryEntity(2, "Bills", "#1E88E5", 2, archived = true)),
        accounts = listOf(AccountEntity(1, "Bank", 1), AccountEntity(2, "Card", 2)),
        expenses = listOf(
            ExpenseEntity(1, 50_000, 1_000, 1, 1, "lunch"),
            ExpenseEntity(2, 80_000, 2_000, 1, 2, "movie", personId = 1, owedPaise = 45_000),
            ExpenseEntity(3, 60_000, 3_000, 2, 2, "", potId = 1),
        ),
        legacy = LegacyData(),
        people = listOf(PersonEntity(1, "Friend A", 1)),
        pots = listOf(PotEntity(1, "Wifi", 1)),
        repayments = listOf(RepaymentEntity(1, 1, 45_000, 4_000, "upi"), RepaymentEntity(2, 1, 100, 5_000, "", writeOff = true)),
    )

    @Test fun roundTrip() {
        assertEquals(data, Backup.fromJson(Backup.toJson(data, 9_999)))
    }

    @Test fun olderBackupWithoutPeopleOrPotsImports() {
        val old = """
            {"app":"monthly","version":2,"exportedAt":1,
             "budgets":[{"fromMonth":"2026-12","amountPaise":1000000}],
             "categories":[{"id":1,"name":"Food","color":"#E53935","sortOrder":1,"archived":false}],
             "accounts":[{"id":1,"name":"Bank","sortOrder":1,"archived":false}],
             "expenses":[{"id":1,"amountPaise":50000,"at":1000,"categoryId":1,"accountId":1,"note":"lunch"}],
             "legacy":{"cards":[],"tags":[],"spends":[]}}
        """.trimIndent()
        val d = Backup.fromJson(old)
        assertEquals(listOf(ExpenseEntity(1, 50_000, 1_000, 1, 1, "lunch")), d.expenses)
        assertEquals(null, d.expenses[0].personId)
        assertEquals(0L, d.expenses[0].owedPaise)
        assertEquals(null, d.expenses[0].potId)
        assertTrue(d.people.isEmpty() && d.pots.isEmpty() && d.repayments.isEmpty())
    }

    @Test fun rejectsMissingPersonOrPot() {
        fun broken(e: ExpenseEntity) = Backup.toJson(data.copy(expenses = listOf(e)), 1)
        assertThrows(IllegalArgumentException::class.java) { Backup.fromJson(broken(ExpenseEntity(9, 100, 1, 1, 1, personId = 7, owedPaise = 100))) }
        assertThrows(IllegalArgumentException::class.java) { Backup.fromJson(broken(ExpenseEntity(9, 100, 1, 1, 1, potId = 7))) }
        assertThrows(IllegalArgumentException::class.java) { Backup.fromJson(broken(ExpenseEntity(9, 100, 1, 1, 1, personId = 1, owedPaise = 200))) }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(repayments = listOf(RepaymentEntity(1, 7, 100, 1))), 1))
        }
    }
}
