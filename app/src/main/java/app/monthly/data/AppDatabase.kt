package app.monthly.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.AndroidSQLiteDriver

/**
 * Version 2 moved to one monthly budget with categories and accounts. The version 1
 * tables (cards, tags, spends, spend_tags) stay, unused, so nothing is lost.
 * Version 3 added people, pots and repayments, and who/which pot on each spend.
 * Version 4 added account kinds, card statement days and the card_moves ledger.
 * Version 5 added card statements, their ticks and month settlements.
 */
@Database(
    entities = [
        CardEntity::class, TagEntity::class, SpendEntity::class, SpendTagEntity::class,
        CategoryEntity::class, AccountEntity::class, ExpenseEntity::class, BudgetEntity::class,
        PersonEntity::class, PotEntity::class, RepaymentEntity::class, CardMoveEntity::class,
        StatementEntity::class, StatementTickEntity::class, SettlementEntity::class,
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = AppDatabase.KindsFromNames::class),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categories(): CategoryDao
    abstract fun accounts(): AccountDao
    abstract fun expenses(): ExpenseDao
    abstract fun budgets(): BudgetDao
    abstract fun people(): PersonDao
    abstract fun pots(): PotDao
    abstract fun repayments(): RepaymentDao
    abstract fun cardMoves(): CardMoveDao
    abstract fun statements(): StatementDao
    abstract fun settlements(): SettlementDao
    abstract fun backup(): BackupDao

    /**
     * Existing accounts start as Bank. The starting accounts "Cash" and "Credit card" get their
     * own kinds; the card has no statement days until the user sets them.
     */
    class KindsFromNames : AutoMigrationSpec {
        override suspend fun onPostMigrate(connection: SQLiteConnection) {
            connection.execSQL("UPDATE accounts SET kind = 'CASH' WHERE TRIM(name) = 'Cash' COLLATE NOCASE")
            connection.execSQL("UPDATE accounts SET kind = 'CARD' WHERE TRIM(name) = 'Credit card' COLLATE NOCASE")
        }
    }

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "monthly.db")
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
