package app.monthly.data

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Version 1 budget card. Hidden since version 2; the table is kept so no data is lost. */
@Entity(tableName = "cards")
data class CardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "limit_paise") val limitPaise: Long? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val archived: Boolean = false,
)

@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: String = "#757575",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(
    tableName = "spends",
    foreignKeys = [ForeignKey(entity = CardEntity::class, parentColumns = ["id"], childColumns = ["card_id"])],
    indices = [Index("card_id"), Index("at")],
)
data class SpendEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "card_id") val cardId: Long,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    val note: String = "",
    /** When it was spent, epoch millis. */
    val at: Long,
)

@Entity(
    tableName = "spend_tags",
    primaryKeys = ["spend_id", "tag_id"],
    foreignKeys = [
        ForeignKey(entity = SpendEntity::class, parentColumns = ["id"], childColumns = ["spend_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tag_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tag_id")],
)
data class SpendTagEntity(
    @ColumnInfo(name = "spend_id") val spendId: Long,
    @ColumnInfo(name = "tag_id") val tagId: Long,
)

/** What a spend was for: Food & Dining, Groceries… */
@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val color: String = "#757575",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val archived: Boolean = false,
)

/** What a spend was paid with: Bank, Credit card, Cash… */
@Entity(tableName = "accounts", indices = [Index(value = ["name"], unique = true)])
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val archived: Boolean = false,
)

/** One spend against the monthly budget. Categories and accounts are archived, never deleted. */
@Entity(tableName = "expenses", indices = [Index("at"), Index("category_id"), Index("account_id")])
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    /** When it was spent, epoch millis. Counts in the month of this date. */
    val at: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val note: String = "",
)

/** Monthly budget from [fromMonth] ("2026-12") on, until a later row replaces it. */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey @ColumnInfo(name = "from_month") val fromMonth: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
)
