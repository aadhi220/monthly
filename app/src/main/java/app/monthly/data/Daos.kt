package app.monthly.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY archived, sort_order, id")
    fun observe(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY archived, sort_order, id")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM categories")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<CategoryEntity>)

    @Update
    suspend fun update(rows: List<CategoryEntity>)
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY archived, sort_order, id")
    fun observe(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY archived, sort_order, id")
    suspend fun all(): List<AccountEntity>

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM accounts")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<AccountEntity>)

    @Update
    suspend fun update(rows: List<AccountEntity>)
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE at >= :start AND at < :end ORDER BY at DESC")
    fun observeRange(start: Long, end: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE at >= :start AND at < :end ORDER BY at DESC")
    suspend fun range(start: Long, end: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun byId(id: Long): ExpenseEntity?

    @Insert
    suspend fun insert(row: ExpenseEntity): Long

    @Update
    suspend fun update(row: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)

    /** Every spend paid with a card account, newest first. */
    @Query("SELECT * FROM expenses WHERE account_id IN (SELECT id FROM accounts WHERE kind = 'CARD') ORDER BY at DESC")
    fun observeOnCards(): Flow<List<ExpenseEntity>>

    /** Every spend made (partly) for someone else, newest first. */
    @Query("SELECT * FROM expenses WHERE person_id IS NOT NULL ORDER BY at DESC")
    fun observeForOthers(): Flow<List<ExpenseEntity>>
}

/** People and pots: short named lists, archived rather than deleted. */
@Dao
interface PersonDao {
    @Query("SELECT * FROM people ORDER BY archived, sort_order, id")
    fun observe(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM people WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): PersonEntity?

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM people")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(row: PersonEntity): Long

    @Update
    suspend fun update(row: PersonEntity)
}

@Dao
interface PotDao {
    @Query("SELECT * FROM pots ORDER BY archived, sort_order, id")
    fun observe(): Flow<List<PotEntity>>

    @Query("SELECT * FROM pots WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun byName(name: String): PotEntity?

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM pots")
    suspend fun maxOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(row: PotEntity): Long

    @Update
    suspend fun update(row: PotEntity)
}

@Dao
interface RepaymentDao {
    @Query("SELECT * FROM repayments ORDER BY at DESC")
    fun observe(): Flow<List<RepaymentEntity>>

    @Insert
    suspend fun insert(row: RepaymentEntity): Long

    @Query("DELETE FROM repayments WHERE id = :id")
    suspend fun delete(id: Long)

    @Update
    suspend fun update(row: RepaymentEntity)
}

@Dao
interface CardMoveDao {
    @Query("SELECT * FROM card_moves ORDER BY at DESC")
    fun observe(): Flow<List<CardMoveEntity>>

    @Insert
    suspend fun insert(row: CardMoveEntity): Long

    @Query("DELETE FROM card_moves WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface StatementDao {
    @Query("SELECT * FROM statements ORDER BY close_date DESC")
    fun observe(): Flow<List<StatementEntity>>

    @Query("SELECT * FROM statement_ticks")
    fun observeTicks(): Flow<List<StatementTickEntity>>

    /** One statement per card and close date: saving again replaces it. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: StatementEntity)

    @Query("DELETE FROM statements WHERE account_id = :accountId AND close_date = :closeDate")
    suspend fun delete(accountId: Long, closeDate: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun tick(row: StatementTickEntity)

    @Query("DELETE FROM statement_ticks WHERE account_id = :accountId AND close_date = :closeDate AND expense_id = :expenseId")
    suspend fun untick(accountId: Long, closeDate: String, expenseId: Long)

    @Query("DELETE FROM statement_ticks WHERE expense_id = :expenseId")
    suspend fun untickExpense(expenseId: Long)
}

@Dao
interface SettlementDao {
    @Query("SELECT * FROM settlements ORDER BY month DESC")
    fun observe(): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlements WHERE month = :month")
    suspend fun byMonth(month: String): SettlementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: SettlementEntity)

    @Query("DELETE FROM settlements WHERE month = :month")
    suspend fun delete(month: String)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY from_month")
    fun observe(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY from_month")
    suspend fun all(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(row: BudgetEntity)
}
