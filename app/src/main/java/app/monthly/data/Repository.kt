package app.monthly.data

import android.content.Context
import android.net.Uri
import androidx.room3.withWriteTransaction
import app.monthly.domain.Analysis
import app.monthly.domain.AnalysisFilter
import app.monthly.domain.AnalysisResult
import app.monthly.domain.BudgetEntry
import app.monthly.domain.Budgets
import app.monthly.domain.ExpenseAmount
import app.monthly.domain.MonthSummary
import app.monthly.domain.MonthTotals
import app.monthly.domain.Named
import app.monthly.domain.Owed
import app.monthly.domain.PersonOwed
import app.monthly.domain.RepaymentAmount
import app.monthly.domain.Period
import app.monthly.domain.PeriodSummary
import app.monthly.domain.PeriodTotals
import app.monthly.notify.Alarms
import app.monthly.notify.QuickNotification
import app.monthly.widget.BudgetWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class Repository(private val context: Context, private val db: AppDatabase, val settings: Settings) {
    val zone: ZoneId get() = ZoneId.systemDefault()

    val categories: Flow<List<CategoryEntity>> = db.categories().observe()
    val accounts: Flow<List<AccountEntity>> = db.accounts().observe()
    val budgets: Flow<List<BudgetEntity>> = db.budgets().observe()
    val people: Flow<List<PersonEntity>> = db.people().observe()
    val pots: Flow<List<PotEntity>> = db.pots().observe()
    val repayments: Flow<List<RepaymentEntity>> = db.repayments().observe()
    /** Spends made (partly) for someone else, newest first. */
    val spendsForOthers: Flow<List<ExpenseEntity>> = db.expenses().observeForOthers()

    /** What each person still owes, most first. */
    val owed: Flow<List<PersonOwed>> = combine(spendsForOthers, repayments) { e, r ->
        Owed.compute(e.map { it.amount() }, r.map { RepaymentAmount(it.personId, it.amountPaise, it.writeOff) })
    }

    fun month(month: YearMonth): Flow<MonthSummary> {
        val (start, end) = MonthTotals.bounds(month, zone)
        return combine(budgets, db.expenses().observeRange(start, end)) { b, e ->
            MonthTotals.compute(month, Budgets.forMonth(month, b.entries()), e.map { it.amount() }, zone)
        }
    }

    fun monthExpenses(month: YearMonth): Flow<List<ExpenseEntity>> {
        val (start, end) = MonthTotals.bounds(month, zone)
        return db.expenses().observeRange(start, end)
    }

    /** Expenses in a day, week or month, newest first. */
    fun periodExpenses(p: Period): Flow<List<ExpenseEntity>> {
        val (start, end) = p.bounds(zone)
        return db.expenses().observeRange(start, end)
    }

    fun periodSummary(p: Period): Flow<PeriodSummary> =
        periodExpenses(p).map { list -> PeriodTotals.compute(p, list.map { it.amount() }, zone) }

    /**
     * An analysis and the spends that match it (newest first). Loads the span plus the
     * 6-month trend in one query and updates when spends change.
     */
    fun analysis(filter: AnalysisFilter): Flow<Pair<AnalysisResult, List<ExpenseEntity>>> {
        val (start, end) = Analysis.loadSpan(filter).bounds(zone)
        val (fs, fe) = filter.span.bounds(zone)
        return combine(budgets, db.expenses().observeRange(start, end)) { b, list ->
            Analysis.compute(filter, list.map { it.amount() }, b.entries(), zone) to
                list.filter { it.at in fs until fe && filter.matches(it.amount()) }
        }
    }

    /** The [count] months ending with [last], newest first. */
    fun history(last: YearMonth, count: Int): Flow<List<MonthSummary>> {
        val start = MonthTotals.bounds(last.minusMonths(count - 1L), zone).first
        val end = MonthTotals.bounds(last, zone).second
        return combine(budgets, db.expenses().observeRange(start, end)) { b, e ->
            MonthTotals.history(last, count, b.entries(), e.map { it.amount() }, zone)
        }
    }

    suspend fun summary(month: YearMonth): MonthSummary {
        val (start, end) = MonthTotals.bounds(month, zone)
        val budget = Budgets.forMonth(month, db.budgets().all().entries())
        return MonthTotals.compute(month, budget, db.expenses().range(start, end).map { it.amount() }, zone)
    }

    suspend fun currentSummary(): MonthSummary = summary(YearMonth.now(zone))

    suspend fun spentToday(): Long {
        val today = LocalDate.now(zone)
        val (start, end) = MonthTotals.bounds(YearMonth.from(today), zone)
        return MonthTotals.spentOn(today, db.expenses().range(start, end).map { it.amount() }, zone)
    }

    suspend fun allCategories(): List<CategoryEntity> = db.categories().all()
    suspend fun allAccounts(): List<AccountEntity> = db.accounts().all()
    suspend fun expense(id: Long): ExpenseEntity? = db.expenses().byId(id)

    /** Active categories and accounts as names for text matching, plus the defaults to use. */
    suspend fun quickLists(): QuickLists {
        val cats = db.categories().all().filter { !it.archived }
        val accs = db.accounts().all().filter { !it.archived }
        val defCat = cats.firstOrNull { it.id == settings.defaultCategoryId } ?: cats.firstOrNull { it.name == "Others" } ?: cats.lastOrNull()
        val defAcc = accs.firstOrNull { it.id == settings.defaultAccountId } ?: accs.firstOrNull()
        return QuickLists(cats.map { Named(it.id, it.name) }, accs.map { Named(it.id, it.name) }, defCat?.id ?: 0, defAcc?.id ?: 0)
    }

    suspend fun ensureSeeded() {
        if (settings.seededV2) return
        db.withWriteTransaction {
            if (db.categories().all().isEmpty()) {
                db.categories().insert(Seed.categories.mapIndexed { i, (name, color) -> CategoryEntity(name = name, color = color, sortOrder = i + 1) })
            }
            if (db.accounts().all().isEmpty()) {
                db.accounts().insert(Seed.accounts.mapIndexed { i, name -> AccountEntity(name = name, sortOrder = i + 1) })
            }
            if (db.budgets().all().isEmpty()) {
                db.budgets().put(BudgetEntity(YearMonth.now(zone).toString(), Budgets.DEFAULT_PAISE))
            }
        }
        settings.seededV2 = true
        changed()
    }

    suspend fun saveExpense(e: ExpenseEntity): Long {
        // Nobody to owe it means nothing is owed; never more than the amount.
        val row = e.copy(note = e.note.trim(), owedPaise = if (e.personId == null) 0 else e.owedPaise.coerceIn(0, e.amountPaise))
        val id = if (row.id == 0L) db.expenses().insert(row) else row.id.also { db.expenses().update(row) }
        changed()
        return id
    }

    suspend fun deleteExpense(id: Long) {
        db.expenses().delete(id)
        changed()
    }

    /** Adds a repayment from [personId], or a write-off of what is left. */
    suspend fun addRepayment(personId: Long, amountPaise: Long, note: String = "", writeOff: Boolean = false) {
        if (amountPaise <= 0) return
        db.repayments().insert(RepaymentEntity(personId = personId, amountPaise = amountPaise, at = System.currentTimeMillis(), note = note.trim(), writeOff = writeOff))
        changed()
    }

    suspend fun deleteRepayment(id: Long) {
        db.repayments().delete(id)
        changed()
    }

    /** Adds a person (or finds one by name, any case, and unarchives it). Null for a blank name. */
    suspend fun addPerson(name: String): Long? {
        val clean = cleanName(name) ?: return null
        val existing = db.people().byName(clean)
        val id = when {
            existing == null -> db.people().insert(PersonEntity(name = clean, sortOrder = db.people().maxOrder() + 1))
            existing.archived -> existing.id.also { db.people().update(existing.copy(archived = false)) }
            else -> existing.id
        }
        changed()
        return id
    }

    suspend fun updatePerson(p: PersonEntity) {
        db.people().update(p.copy(name = p.name.trim()))
        changed()
    }

    /** Adds a pot (or finds one by name, any case, and unarchives it). Null for a blank name. */
    suspend fun addPot(name: String): Long? {
        val clean = cleanName(name) ?: return null
        val existing = db.pots().byName(clean)
        val id = when {
            existing == null -> db.pots().insert(PotEntity(name = clean, sortOrder = db.pots().maxOrder() + 1))
            existing.archived -> existing.id.also { db.pots().update(existing.copy(archived = false)) }
            else -> existing.id
        }
        changed()
        return id
    }

    suspend fun updatePot(p: PotEntity) {
        db.pots().update(p.copy(name = p.name.trim()))
        changed()
    }

    private fun cleanName(name: String): String? = name.trim().replace(Regex("\\s+"), " ").takeIf { it.isNotEmpty() }

    /** Sets the budget from [month] on. Earlier months keep theirs. */
    suspend fun setBudget(month: YearMonth, amountPaise: Long) {
        db.budgets().put(BudgetEntity(month.toString(), amountPaise))
        changed()
    }

    /**
     * Adds a category and returns its id. A name that already exists (any case) returns
     * that category instead, unarchived. Null for a blank name.
     */
    suspend fun addCategory(name: String): Long? {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return null
        val existing = db.categories().byName(clean)
        if (existing != null) {
            if (existing.archived) db.categories().update(listOf(existing.copy(archived = false)))
        } else {
            db.categories().insert(listOf(CategoryEntity(name = clean, color = nextColor(), sortOrder = db.categories().maxOrder() + 1)))
        }
        changed()
        return db.categories().byName(clean)?.id
    }

    suspend fun updateCategory(c: CategoryEntity) {
        db.categories().update(listOf(c.copy(name = c.name.trim())))
        changed()
    }

    suspend fun moveCategory(id: Long, delta: Int) {
        val list = db.categories().all().filter { !it.archived }
        db.categories().update(reorder(list, list.indexOfFirst { it.id == id }, delta) { c, n -> c.copy(sortOrder = n) } ?: return)
        changed()
    }

    suspend fun addAccount(name: String) {
        db.accounts().insert(listOf(AccountEntity(name = name.trim(), sortOrder = db.accounts().maxOrder() + 1)))
        changed()
    }

    suspend fun updateAccount(a: AccountEntity) {
        db.accounts().update(listOf(a.copy(name = a.name.trim())))
        changed()
    }

    suspend fun moveAccount(id: Long, delta: Int) {
        val list = db.accounts().all().filter { !it.archived }
        db.accounts().update(reorder(list, list.indexOfFirst { it.id == id }, delta) { a, n -> a.copy(sortOrder = n) } ?: return)
        changed()
    }

    suspend fun exportJson(uri: Uri) {
        val json = Backup.toJson(Backup.read(db), System.currentTimeMillis())
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Can't write that file")
        out.use { it.write(json.toByteArray(Charsets.UTF_8)) }
    }

    /** Replaces all data with the backup. Returns the number of spends restored. */
    suspend fun importJson(uri: Uri): Int {
        val input = context.contentResolver.openInputStream(uri) ?: error("Can't read that file")
        val data = Backup.fromJson(input.use { it.readBytes().toString(Charsets.UTF_8) })
        Backup.replaceAll(db, data)
        // A version 1 backup has no categories, accounts or budget: create the defaults.
        settings.seededV2 = false
        ensureSeeded()
        changed()
        return data.expenses.size
    }

    /** Refreshes everything outside the app that shows totals, and re-arms the alarms. */
    suspend fun changed() {
        QuickNotification.refresh(context, this)
        BudgetWidget.refresh(context)
        Alarms.scheduleAll(context, settings)
    }

    private suspend fun nextColor(): String {
        val palette = listOf("#1E88E5", "#D81B60", "#00ACC1", "#7CB342", "#F4511E", "#5E35B1", "#C0CA33", "#6D4C41")
        return palette[db.categories().all().size % palette.size]
    }

    private fun <T> reorder(list: List<T>, i: Int, delta: Int, withOrder: (T, Int) -> T): List<T>? {
        val j = i + delta
        if (i < 0 || j !in list.indices) return null
        val m = list.toMutableList()
        m.add(j, m.removeAt(i))
        return m.mapIndexed { n, t -> withOrder(t, n + 1) }
    }

    private fun List<BudgetEntity>.entries() = map { BudgetEntry(YearMonth.parse(it.fromMonth), it.amountPaise) }
    private fun ExpenseEntity.amount() = ExpenseAmount(amountPaise, at, categoryId, accountId, owedPaise, potId, personId)
}

data class QuickLists(val categories: List<Named>, val accounts: List<Named>, val defaultCategoryId: Long, val defaultAccountId: Long)
