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
