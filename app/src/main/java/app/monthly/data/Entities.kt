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
    /** An [app.monthly.domain.AccountKind] name: BANK, CARD, CASH or BALANCE. */
    @ColumnInfo(defaultValue = "BANK") val kind: String = "BANK",
    /** A card's statement close day, 1–31 (clamped to short months). Null until set. */
    @ColumnInfo(name = "close_day") val closeDay: Int? = null,
    /** A card's bill due day, 1–31: the first such day after the close. */
    @ColumnInfo(name = "due_day") val dueDay: Int? = null,
    /** Set-aside tracking counts card spends from this day (epoch millis, start of day). Null: not tracked. */
    @ColumnInfo(name = "track_from") val trackFrom: Long? = null,
)

/** Money set aside for a card bill ([kind] SET_ASIDE), or the bill paid (BILL_PAID). */
@Entity(tableName = "card_moves", indices = [Index("account_id"), Index("at")])
data class CardMoveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    /** Epoch millis. */
    val at: Long,
    /** An [app.monthly.domain.CardMoveKind] name. */
    val kind: String,
    val note: String = "",
)

/**
 * One spend. Categories, accounts, people and pots are archived, never deleted.
 * It counts against the monthly budget as its amount less [owedPaise], and not at all
 * when [potId] is set.
 */
@Entity(
    tableName = "expenses",
    indices = [Index("at"), Index("category_id"), Index("account_id"), Index("person_id"), Index("pot_id")],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    /** When it was spent, epoch millis. Counts in the month of this date. */
    val at: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val note: String = "",
    /** Who it was (partly) for. Null when it was all for me. */
    @ColumnInfo(name = "person_id") val personId: Long? = null,
    /** The part [personId] owes back: the whole amount, or their share of a split. */
    @ColumnInfo(name = "owed_paise", defaultValue = "0") val owedPaise: Long = 0,
    /** The savings pot that paid for it. Null for the monthly budget. */
    @ColumnInfo(name = "pot_id") val potId: Long? = null,
)

/** Someone I spend for, who pays me back. */
@Entity(tableName = "people", indices = [Index(value = ["name"], unique = true)])
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val archived: Boolean = false,
)

/** A savings pot that pays for some bills outside the monthly budget (e.g. "Wifi & Mobile"). */
@Entity(tableName = "pots", indices = [Index(value = ["name"], unique = true)])
data class PotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    val archived: Boolean = false,
)

/** Money a person paid back, or a remainder written off ([writeOff]), which counts as paid. */
@Entity(tableName = "repayments", indices = [Index("person_id"), Index("at")])
data class RepaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "person_id") val personId: Long,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    /** Epoch millis. */
    val at: Long,
    val note: String = "",
    @ColumnInfo(name = "write_off") val writeOff: Boolean = false,
)

/** Monthly budget from [fromMonth] ("2026-12") on, until a later row replaces it. */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey @ColumnInfo(name = "from_month") val fromMonth: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
)

/**
 * A card statement as typed in from the bank's PDF or app: the spends total for the cycle
 * that closed on [closeDate] ("2026-12-20"), and optionally the amount and date due.
 */
@Entity(tableName = "statements", indices = [Index(value = ["account_id", "close_date"], unique = true)])
data class StatementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "close_date") val closeDate: String,
    @ColumnInfo(name = "spends_paise") val spendsPaise: Long,
    @ColumnInfo(name = "due_paise") val duePaise: Long? = null,
    /** "2027-01-05", for reference. */
    @ColumnInfo(name = "due_date") val dueDate: String? = null,
    val note: String = "",
)

/**
 * A spend ticked off against a card statement (the cycle closing on [closeDate]). Keyed by card
 * and close date, so ticks work before a statement total is typed in. A tick for a deleted
 * spend is removed with it, and ignored if one is ever left behind.
 */
@Entity(tableName = "statement_ticks", primaryKeys = ["account_id", "close_date", "expense_id"], indices = [Index("expense_id")])
data class StatementTickEntity(
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "close_date") val closeDate: String,
    @ColumnInfo(name = "expense_id") val expenseId: Long,
)

/** A month ("2026-12") marked settled: leftover moved to Savings, or overspend taken from Emergency. */
@Entity(tableName = "settlements")
data class SettlementEntity(
    @PrimaryKey val month: String,
    /** Epoch millis. */
    @ColumnInfo(name = "settled_at") val settledAt: Long,
    val note: String = "",
)
