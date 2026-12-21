package app.monthly.data

import android.content.Context
import androidx.room3.AutoMigration
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import androidx.sqlite.driver.AndroidSQLiteDriver

/**
 * Version 2 moved to one monthly budget with categories and accounts. The version 1
 * tables (cards, tags, spends, spend_tags) stay, unused, so nothing is lost.
 * Version 3 added people, pots and repayments, and who/which pot on each spend.
 */
@Database(
    entities = [
        CardEntity::class, TagEntity::class, SpendEntity::class, SpendTagEntity::class,
        CategoryEntity::class, AccountEntity::class, ExpenseEntity::class, BudgetEntity::class,
        PersonEntity::class, PotEntity::class, RepaymentEntity::class,
    ],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categories(): CategoryDao
    abstract fun accounts(): AccountDao
    abstract fun expenses(): ExpenseDao
    abstract fun budgets(): BudgetDao
    abstract fun people(): PersonDao
    abstract fun pots(): PotDao
    abstract fun repayments(): RepaymentDao
    abstract fun backup(): BackupDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "monthly.db")
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
