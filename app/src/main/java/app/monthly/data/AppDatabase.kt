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
 */
@Database(
    entities = [
        CardEntity::class, TagEntity::class, SpendEntity::class, SpendTagEntity::class,
        CategoryEntity::class, AccountEntity::class, ExpenseEntity::class, BudgetEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categories(): CategoryDao
    abstract fun accounts(): AccountDao
    abstract fun expenses(): ExpenseDao
    abstract fun budgets(): BudgetDao
    abstract fun backup(): BackupDao

    companion object {
        fun open(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "monthly.db")
                .setDriver(AndroidSQLiteDriver())
                .build()
    }
}
