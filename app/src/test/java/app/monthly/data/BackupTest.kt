package app.monthly.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val data = BackupData(
        budgets = listOf(BudgetEntity("2026-12", 1_000_000)),
        categories = listOf(CategoryEntity(1, "Food", "#E53935", 1), CategoryEntity(2, "Bills", "#1E88E5", 2, archived = true)),
        accounts = listOf(
            AccountEntity(1, "Bank", 1),
            AccountEntity(2, "Card", 2, kind = "CARD", closeDay = 20, dueDay = 5, trackFrom = 500),
            AccountEntity(3, "Wallet", 3, kind = "BALANCE"),
        ),
        expenses = listOf(
            ExpenseEntity(1, 50_000, 1_000, 1, 1, "lunch"),
            ExpenseEntity(2, 80_000, 2_000, 1, 2, "movie", personId = 1, owedPaise = 45_000),
            ExpenseEntity(3, 60_000, 3_000, 2, 2, "", potId = 1),
        ),
        legacy = LegacyData(),
        people = listOf(PersonEntity(1, "Friend A", 1)),
        pots = listOf(PotEntity(1, "Wifi", 1)),
        repayments = listOf(RepaymentEntity(1, 1, 45_000, 4_000, "upi"), RepaymentEntity(2, 1, 100, 5_000, "", writeOff = true)),
        cardMoves = listOf(CardMoveEntity(1, 2, 30_000, 600, "SET_ASIDE", "start"), CardMoveEntity(2, 2, 20_000, 7_000, "BILL_PAID")),
        statements = listOf(
            StatementEntity(1, 2, "2026-12-20", 140_000, 120_000, "2027-01-05", "pdf"),
            StatementEntity(2, 2, "2026-11-20", 50_000),
        ),
        statementTicks = listOf(StatementTickEntity(2, "2026-12-20", 2), StatementTickEntity(2, "2026-12-20", 3)),
        settlements = listOf(SettlementEntity("2026-11", 8_000, "moved")),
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
        assertTrue(d.people.isEmpty() && d.pots.isEmpty() && d.repayments.isEmpty() && d.cardMoves.isEmpty())
        assertTrue(d.statements.isEmpty() && d.statementTicks.isEmpty() && d.settlements.isEmpty())
        // Accounts from before kinds existed import as Bank with no statement days or tracking.
        assertEquals(AccountEntity(1, "Bank", 1), d.accounts.single())
    }

    @Test fun rejectsBadCardData() {
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(cardMoves = listOf(CardMoveEntity(1, 9, 100, 1, "SET_ASIDE"))), 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(cardMoves = listOf(CardMoveEntity(1, 2, 100, 1, "SOMETHING"))), 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(accounts = data.accounts + AccountEntity(4, "Other", 4, kind = "CARD", closeDay = 32, dueDay = 5)), 1))
        }
    }

    @Test fun tickForADeletedSpendIsDropped() {
        val d = Backup.fromJson(Backup.toJson(data.copy(statementTicks = data.statementTicks + StatementTickEntity(2, "2026-12-20", 99)), 1))
        assertEquals(data.statementTicks, d.statementTicks)
    }

    @Test fun rejectsBadStatementOrSettlement() {
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(statements = listOf(StatementEntity(1, 9, "2026-12-20", 1))), 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(statements = listOf(StatementEntity(1, 2, "20 Dec", 1))), 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Backup.fromJson(Backup.toJson(data.copy(settlements = listOf(SettlementEntity("December", 1))), 1))
        }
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
