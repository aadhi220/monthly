package app.monthly.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query

/** Whole-table reads and writes for backup and restore. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM budgets") suspend fun budgets(): List<BudgetEntity>
    @Query("SELECT * FROM categories") suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM accounts") suspend fun accounts(): List<AccountEntity>
    @Query("SELECT * FROM expenses ORDER BY at") suspend fun expenses(): List<ExpenseEntity>
    @Query("SELECT * FROM people") suspend fun people(): List<PersonEntity>
    @Query("SELECT * FROM pots") suspend fun pots(): List<PotEntity>
    @Query("SELECT * FROM repayments ORDER BY at") suspend fun repayments(): List<RepaymentEntity>
    @Query("SELECT * FROM cards") suspend fun cards(): List<CardEntity>
    @Query("SELECT * FROM tags") suspend fun tags(): List<TagEntity>
    @Query("SELECT * FROM spends") suspend fun spends(): List<SpendEntity>
    @Query("SELECT * FROM spend_tags") suspend fun spendTags(): List<SpendTagEntity>

    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM expenses") suspend fun clearExpenses()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM people") suspend fun clearPeople()
    @Query("DELETE FROM pots") suspend fun clearPots()
    @Query("DELETE FROM repayments") suspend fun clearRepayments()
    @Query("DELETE FROM spend_tags") suspend fun clearSpendTags()
    @Query("DELETE FROM spends") suspend fun clearSpends()
    @Query("DELETE FROM tags") suspend fun clearTags()
    @Query("DELETE FROM cards") suspend fun clearCards()

    @Insert suspend fun insertBudgets(rows: List<BudgetEntity>)
    @Insert suspend fun insertCategories(rows: List<CategoryEntity>)
    @Insert suspend fun insertAccounts(rows: List<AccountEntity>)
    @Insert suspend fun insertExpenses(rows: List<ExpenseEntity>)
    @Insert suspend fun insertPeople(rows: List<PersonEntity>)
    @Insert suspend fun insertPots(rows: List<PotEntity>)
    @Insert suspend fun insertRepayments(rows: List<RepaymentEntity>)
    @Insert suspend fun insertCards(rows: List<CardEntity>)
    @Insert suspend fun insertTags(rows: List<TagEntity>)
    @Insert suspend fun insertSpends(rows: List<SpendEntity>)
    @Insert suspend fun insertSpendTags(rows: List<SpendTagEntity>)
}
