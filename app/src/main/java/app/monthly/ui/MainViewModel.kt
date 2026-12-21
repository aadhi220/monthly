package app.monthly.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.monthly.data.AccountEntity
import app.monthly.data.CardInfo
import app.monthly.data.SettlementEntity
import app.monthly.data.StatementEntity
import app.monthly.data.StatementTickEntity
import app.monthly.domain.MonthSettlement
import app.monthly.data.CategoryEntity
import app.monthly.domain.CardMoveKind
import app.monthly.data.ExpenseEntity
import app.monthly.data.PersonEntity
import app.monthly.data.PotEntity
import app.monthly.data.RepaymentEntity
import app.monthly.domain.PersonOwed
import app.monthly.data.Repository
import app.monthly.domain.AnalysisFilter
import app.monthly.domain.AnalysisResult
import app.monthly.domain.DateSpan
import app.monthly.domain.MonthSummary
import app.monthly.domain.Period
import app.monthly.domain.PeriodSummary
import app.monthly.domain.Span
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(val repo: Repository) : ViewModel() {
    private fun <T> kotlinx.coroutines.flow.Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    /** The day, week or month on screen. Starts on today, in the span the user last chose. */
    val period = MutableStateFlow(
        Period(runCatching { Span.valueOf(repo.settings.viewSpan) }.getOrDefault(Span.MONTH), LocalDate.now()),
    )
    val month: StateFlow<YearMonth> = period.map { it.month }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, period.value.month)
    val categories: StateFlow<List<CategoryEntity>> = repo.categories.state(emptyList())
    val accounts: StateFlow<List<AccountEntity>> = repo.accounts.state(emptyList())
    val people: StateFlow<List<PersonEntity>> = repo.people.state(emptyList())
    val pots: StateFlow<List<PotEntity>> = repo.pots.state(emptyList())
    /** What each person still owes, most first. */
    val owed: StateFlow<List<PersonOwed>> = repo.owed.state(emptyList())
    val spendsForOthers: StateFlow<List<ExpenseEntity>> = repo.spendsForOthers.state(emptyList())
    val repayments: StateFlow<List<RepaymentEntity>> = repo.repayments.state(emptyList())
    /** Card accounts with cycles and set-aside status. */
    val cards: StateFlow<List<CardInfo>> = repo.cards.state(emptyList())
    val statements: StateFlow<List<StatementEntity>> = repo.statements.state(emptyList())
    val statementTicks: StateFlow<List<StatementTickEntity>> = repo.statementTicks.state(emptyList())
    /** Months marked settled, newest first. */
    val settled: StateFlow<Set<YearMonth>> = repo.settlements.map { l -> l.mapTo(HashSet()) { YearMonth.parse(it.month) } }.state(emptySet())
    val settlements: StateFlow<List<SettlementEntity>> = repo.settlements.state(emptyList())

    /** A month's settlement figures, from its summary. */
    fun settlement(month: YearMonth) = repo.month(month).map { MonthSettlement.of(it) }
    val summary: StateFlow<MonthSummary?> = month.flatMapLatest { repo.month(it) }.state(null)
    /** Spends in the period on screen (day, week or month). */
    val expenses: StateFlow<List<ExpenseEntity>> = period.flatMapLatest { repo.periodExpenses(it) }.state(emptyList())
    /** Totals for a day or week. Null in month view. */
    val periodSummary: StateFlow<PeriodSummary?> =
        period.flatMapLatest { p -> if (p.span == Span.MONTH) flowOf(null) else repo.periodSummary(p) }.state(null)
    val history: StateFlow<List<MonthSummary>> = repo.history(YearMonth.now(), 6).state(emptyList())
    val currentBudget: StateFlow<Long?> = repo.month(YearMonth.now()).map { it.budgetPaise }.state(null)
    val updates = UpdateModel(repo.settings, viewModelScope)
    val budgetAsked = MutableStateFlow(repo.settings.budgetAsked)

    /** First-launch answer: the monthly budget, from this month on. */
    fun answerBudget(paise: Long?) {
        repo.settings.budgetAsked = true
        budgetAsked.value = true
        if (paise != null) setBudget(paise)
    }

    /** The Analysis screen's filter. Starts on this month, all categories and accounts. */
    val analysisFilter = MutableStateFlow(AnalysisFilter(DateSpan.month(YearMonth.now())))
    val analysis: StateFlow<Pair<AnalysisResult, List<ExpenseEntity>>?> =
        analysisFilter.flatMapLatest { repo.analysis(it) }.state(null)

    /** Opens Analysis on a span, optionally on one category (e.g. from a dashboard row). */
    fun openAnalysis(span: DateSpan, categoryId: Long? = null) {
        analysisFilter.value = AnalysisFilter(span, setOfNotNull(categoryId))
    }

    fun shift(delta: Int) {
        period.value = period.value.shift(delta, LocalDate.now())
    }

    /** Switches between day, week and month, keeping the date in view. */
    fun showSpan(span: Span) {
        repo.settings.viewSpan = span.name
        period.value = period.value.copy(span = span)
    }

    /** Opens one day, e.g. from a bar in the week chart. */
    fun showDay(date: LocalDate) {
        repo.settings.viewSpan = Span.DAY.name
        period.value = Period(Span.DAY, date)
    }

    /** Opens a month from the history list, on its last day (or today for the current month). */
    fun showMonth(m: YearMonth) {
        val today = LocalDate.now()
        period.value = Period(Span.MONTH, minOf(m.atEndOfMonth(), today))
    }

    fun save(e: ExpenseEntity) = viewModelScope.launch { repo.saveExpense(e) }
    fun delete(id: Long) = viewModelScope.launch { repo.deleteExpense(id) }
    fun setBudget(paise: Long) = viewModelScope.launch { repo.setBudget(YearMonth.now(), paise) }

    fun addCategory(name: String) = viewModelScope.launch { repo.addCategory(name) }
    fun updateCategory(c: CategoryEntity) = viewModelScope.launch { repo.updateCategory(c) }
    fun moveCategory(id: Long, delta: Int) = viewModelScope.launch { repo.moveCategory(id, delta) }
    fun addRepayment(personId: Long, paise: Long, writeOff: Boolean = false, date: LocalDate? = null) =
        viewModelScope.launch { repo.addRepayment(personId, paise, writeOff = writeOff, date = date) }
    fun deleteRepayment(id: Long) = viewModelScope.launch { repo.deleteRepayment(id) }
    fun addPerson(name: String) = viewModelScope.launch { repo.addPerson(name) }
    fun updatePerson(p: PersonEntity) = viewModelScope.launch { repo.updatePerson(p) }
    fun addPot(name: String) = viewModelScope.launch { repo.addPot(name) }
    fun updatePot(p: PotEntity) = viewModelScope.launch { repo.updatePot(p) }

    fun addAccount(a: AccountEntity) = viewModelScope.launch { repo.addAccount(a) }
    fun startTracking(accountId: Long, from: LocalDate, startingPaise: Long) =
        viewModelScope.launch { repo.startTracking(accountId, from, startingPaise) }
    fun stopTracking(accountId: Long) = viewModelScope.launch { repo.stopTracking(accountId) }
    fun addCardMove(accountId: Long, kind: CardMoveKind, paise: Long) = viewModelScope.launch { repo.addCardMove(accountId, kind, paise) }
    fun deleteCardMove(id: Long) = viewModelScope.launch { repo.deleteCardMove(id) }
    fun updateAccount(a: AccountEntity) = viewModelScope.launch { repo.updateAccount(a) }
    fun moveAccount(id: Long, delta: Int) = viewModelScope.launch { repo.moveAccount(id, delta) }

    fun settle(m: YearMonth, note: String = "") = viewModelScope.launch { repo.settle(m, note) }
    fun unsettle(m: YearMonth) = viewModelScope.launch { repo.unsettle(m) }
    fun putStatement(s: StatementEntity) = viewModelScope.launch { repo.putStatement(s) }
    fun deleteStatement(accountId: Long, close: LocalDate) = viewModelScope.launch { repo.deleteStatement(accountId, close) }
    fun setTick(accountId: Long, close: LocalDate, expenseId: Long, ticked: Boolean) =
        viewModelScope.launch { repo.setTick(accountId, close, expenseId, ticked) }
    fun updateRepayment(r: RepaymentEntity) = viewModelScope.launch { repo.updateRepayment(r) }

    /** Applies a settings change, then refreshes the notification, widget and alarms. */
    fun settingsChanged(change: () -> Unit) = viewModelScope.launch {
        change()
        repo.changed()
    }

    fun export(uri: Uri, done: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val msg = runCatching { repo.exportJson(uri) }.fold({ "Backup saved" }, { "Backup failed: ${it.message}" })
        withContext(Dispatchers.Main) { done(msg) }
    }

    fun import(uri: Uri, done: (String) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val msg = runCatching { repo.importJson(uri) }.fold({ "Restored $it spends" }, { "Import failed: ${it.message}" })
        withContext(Dispatchers.Main) { done(msg) }
    }
}
