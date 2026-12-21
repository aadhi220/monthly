package app.monthly.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.CardInfo
import app.monthly.data.CardMoveEntity
import app.monthly.data.ExpenseEntity
import app.monthly.data.StatementEntity
import app.monthly.domain.StatementCheck
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import kotlin.math.abs
import app.monthly.domain.Analysis
import app.monthly.domain.CardCycle
import app.monthly.domain.CardMoveKind
import app.monthly.domain.CardStatus
import app.monthly.domain.CardTracker
import app.monthly.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val dayFmt = DateTimeFormatter.ofPattern("d MMM")

/** "21 Nov – 20 Dec". */
private fun CardCycle.label() = "${start.format(dayFmt)} – ${close.format(dayFmt)}"

/** "Move ₹X now", "Covered" or "₹X extra set aside". */
internal fun CardStatus.moveText(): String = when {
    moveNowPaise > 0 -> "Move ${Money.format(moveNowPaise)} now"
    moveNowPaise == 0L -> "Covered"
    else -> "${Money.format(-moveNowPaise)} extra set aside"
}

/**
 * Card bills. The list shows each card and what to move; a card's page shows its statement
 * cycles at full amounts and the money set aside for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(
    vm: MainViewModel,
    initialCard: Long?,
    onBack: () -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    /** Opens the add sheet on this card and day, for a spend missing from a statement. */
    onAddSpend: (Long, LocalDate) -> Unit,
) {
    val cards by vm.cards.collectAsStateWithLifecycle()
    var cardId by rememberSaveable { mutableStateOf(initialCard) }
    // The statement being checked, by its close day (epoch day).
    var statementDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val open = cardId?.let { id -> cards.firstOrNull { it.account.id == id } }
    val cycle = statementDay?.let { d -> open?.closed?.firstOrNull { it.close.toEpochDay() == d } }
    // Opened straight on a card: Back leaves the screen. Opened on the list: Back returns to it.
    val fromList = initialCard == null
    val back = {
        when {
            statementDay != null -> statementDay = null
            cardId != null && fromList -> cardId = null
            else -> onBack()
        }
    }
    BackHandler(enabled = cardId != null && fromList) { cardId = null }
    BackHandler(enabled = statementDay != null) { statementDay = null }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                TopAppBar(
                    title = { Text(cycle?.let { "Statement · ${it.label()}" } ?: open?.account?.name ?: "Card bills") },
                    navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                )
            }
        },
    ) { pad ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp)
        if (open != null && cycle != null) StatementDetail(vm, open, cycle, padding, onEdit, onAddSpend)
        else if (open != null) CardDetail(vm, open, padding, onEdit) { statementDay = it.close.toEpochDay() }
        else CardList(cards, padding) { cardId = it }
    }
}

@Composable
private fun CardList(cards: List<CardInfo>, padding: PaddingValues, onOpen: (Long) -> Unit) {
    val active = cards.filter { !it.account.archived }
    val total = CardTracker.totalToMove(active.mapNotNull { it.status })
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Hero(
                if (total > 0) "Move ${Money.format(total)}" else if (active.any { it.status != null }) "Covered" else "No card tracked",
                when {
                    active.isEmpty() -> "Set an account's kind to Card in Settings → Paid with"
                    total > 0 -> "to your card money, to cover what's on the cards"
                    active.any { it.status != null } -> "Every tracked card has its money set aside"
                    else -> "Open a card and start tracking the money you set aside for it"
                },
            )
        }
        if (active.isNotEmpty()) item {
            Section("Cards") {
                active.forEachIndexed { i, c ->
                    if (i > 0) HorizontalDivider()
                    Row(Modifier.fillMaxWidth().clickable { onOpen(c.account.id) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c.account.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                c.current?.let { "This cycle ${Money.format(c.currentTotal)} · closes ${it.close.format(dayFmt)}" } ?: "Statement days not set",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(c.status?.moveText() ?: "Not tracked", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(big: String, small: String, content: @Composable () -> Unit = {}) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(big, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text(small, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun CardDetail(vm: MainViewModel, c: CardInfo, padding: PaddingValues, onEdit: (ExpenseEntity) -> Unit, onStatement: (CardCycle) -> Unit) {
    val statements by vm.statements.collectAsStateWithLifecycle()
    val ticks by vm.statementTicks.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    var moving by rememberSaveable { mutableStateOf(false) }
    var paying by rememberSaveable { mutableStateOf(false) }
    var starting by rememberSaveable { mutableStateOf(false) }
    var stopping by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val status = c.status

    @Composable
    fun Spends(list: List<ExpenseEntity>) = list.forEachIndexed { i, e ->
        if (i > 0) HorizontalDivider()
        SpendRow(e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, c.account.name, today, extra = spendExtra(e, personById, potById)) { onEdit(e) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            if (status == null) {
                Hero("Not tracked", "Track the money you set aside for this card, and see what to move before the bill.") {
                    Spacer(Modifier.padding(top = 12.dp))
                    Button(onClick = { starting = true }) { Text("Start tracking") }
                }
            } else {
                Hero(
                    status.moveText(),
                    "On the card ${Money.format(status.owedPaise)} · " +
                        (if (status.heldPaise >= 0) "set aside ${Money.format(status.heldPaise)}" else "paid ${Money.format(-status.heldPaise)} more than set aside") +
                        (c.trackFrom?.let { " · since ${it.format(dayFmt)}" } ?: ""),
                ) {
                    Spacer(Modifier.padding(top = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { moving = true }) { Text(if (status.isShort) "Moved ${Money.format(status.moveNowPaise)}" else "Moved money") }
                        OutlinedButton(onClick = { paying = true }) { Text("Paid the bill") }
                    }
                }
            }
        }
        val cur = c.current
        val prev = c.previous
        if (cur == null) {
            item { Section("Statement") { Hint("Set this card's close and due days in Settings → Paid with to see its cycles.") } }
        } else {
            item {
                Section("This cycle · ${cur.label()}") {
                    Text(
                        "${Money.format(c.currentTotal)} so far · closes ${cur.close.format(dayFmt)}, due ${cur.due.format(dayFmt)}",
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                    if (c.currentSpends.isEmpty()) Hint("No spends on this card yet in this cycle.") else Spends(c.currentSpends)
                }
            }
        }
        if (prev != null) {
            item {
                Section("Last statement · ${prev.label()}") {
                    val paid = c.previousPaid
                    Text(
                        Money.format(c.previousTotal) + " · " + when {
                            c.previousTotal == 0L -> "nothing to pay"
                            paid != null -> "paid ${Money.format(paid.amountPaise)} on ${Analysis.dayOf(paid.at, zone).format(dayFmt)}"
                            prev.due.isBefore(today) -> "was due ${prev.due.format(dayFmt)}"
                            else -> "due ${prev.due.format(dayFmt)}"
                        },
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                    Spends(c.spends.filter { Analysis.dayOf(it.at, zone) in prev })
                }
            }
        }
        if (c.closed.isNotEmpty()) item {
            Section("Check statements · tap one") {
                c.closed.forEachIndexed { i, cy ->
                    if (i > 0) HorizontalDivider()
                    val st = statements.firstOrNull { it.accountId == c.account.id && it.closeDate == cy.close.toString() }
                    val inCycle = c.spends.filter { Analysis.dayOf(it.at, zone) in cy }
                    val logged = inCycle.sumOf { it.amountPaise }
                    val ids = inCycle.mapTo(HashSet()) { it.id }
                    val ticked = ticks.count { it.accountId == c.account.id && it.closeDate == cy.close.toString() && it.expenseId in ids }
                    Row(Modifier.fillMaxWidth().clickable { onStatement(cy) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(cy.label(), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Logged ${Money.format(logged)}" + if (inCycle.isNotEmpty()) " · $ticked of ${inCycle.size} ticked" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val check = st?.let { StatementCheck(it.spendsPaise, logged) }
                        Text(
                            check?.let { if (it.matches) "Matches" else "${Money.format(abs(it.differencePaise))} off" } ?: "Not checked",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (check != null && !check.matches) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        if (c.moves.isNotEmpty()) item {
            Section("Set aside and bills · tap to remove") {
                c.moves.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider()
                    MoveRow(m, dayLabel(Analysis.dayOf(m.at, zone), today)) { deleting = m.id }
                }
            }
        }
        if (status != null) item {
            TextButton(onClick = { stopping = true }) { Text("Stop tracking") }
        }
    }

    if (moving && status != null) {
        AmountDialog("Moved to card money", status.moveNowPaise.coerceAtLeast(0), "What you set aside for ${c.account.name}", onDismiss = { moving = false }) {
            vm.addCardMove(c.account.id, CardMoveKind.SET_ASIDE, it); moving = false
        }
    }
    if (paying && status != null) {
        // The last statement's total when it is unpaid; otherwise what is on the card.
        val bill = if (c.previous != null && c.previousPaid == null && c.previousTotal > 0) c.previousTotal else status.owedPaise.coerceAtLeast(0)
        AmountDialog("Paid the bill", bill, "Paid from the money set aside", onDismiss = { paying = false }) {
            vm.addCardMove(c.account.id, CardMoveKind.BILL_PAID, it); paying = false
        }
    }
    if (starting) {
        // Default: the start of the last statement, which is usually still unpaid.
        val from = c.previous?.takeIf { c.previousPaid == null }?.start ?: c.current?.start ?: today.withDayOfMonth(1)
        StartTrackingDialog(from, today, onDismiss = { starting = false }) { day, amount ->
            vm.startTracking(c.account.id, day, amount); starting = false
        }
    }
    if (stopping) {
        AlertDialog(
            onDismissRequest = { stopping = false },
            title = { Text("Stop tracking ${c.account.name}?") },
            text = { Text("The moves stay in the list. If you start again from a later day, older moves won't count.") },
            confirmButton = { TextButton(onClick = { vm.stopTracking(c.account.id); stopping = false }) { Text("Stop") } },
            dismissButton = { TextButton(onClick = { stopping = false }) { Text("Cancel") } },
        )
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Remove this entry?") },
            text = { Text("What to move is worked out again without it.") },
            confirmButton = { TextButton(onClick = { vm.deleteCardMove(id); deleting = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun MoveRow(m: CardMoveEntity, day: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (m.kind == CardMoveKind.BILL_PAID.name) "Bill paid" else "Set aside", style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(day, m.note.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(Money.format(m.amountPaise), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** Track from which day, and how much is already set aside. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartTrackingDialog(initial: LocalDate, today: LocalDate, onDismiss: () -> Unit, onStart: (LocalDate, Long) -> Unit) {
    var epochDay by rememberSaveable { mutableStateOf(initial.toEpochDay()) }
    var text by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf(false) }
    val day = LocalDate.ofEpochDay(epochDay)
    val paise = if (text.isBlank()) 0L else Money.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start tracking") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Card spends from this day count as owed. Earlier ones don't.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { picking = true }) { Text("From ${day.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}") }
                OutlinedTextField(
                    text, { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text("Already set aside") }, prefix = { Text("₹") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = { TextButton(enabled = paise != null, onClick = { onStart(day, paise ?: 0) }) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (picking) {
        // The date picker works in UTC midnights.
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { epochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/**
 * One closed cycle against the bank's statement: the statement's spends total, the difference
 * from what was logged (full amounts), and each logged spend with a tick box.
 */
@Composable
private fun StatementDetail(
    vm: MainViewModel,
    c: CardInfo,
    cycle: CardCycle,
    padding: PaddingValues,
    onEdit: (ExpenseEntity) -> Unit,
    onAddSpend: (Long, LocalDate) -> Unit,
) {
    val statements by vm.statements.collectAsStateWithLifecycle()
    val ticks by vm.statementTicks.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val key = cycle.close.toString()
    val st = statements.firstOrNull { it.accountId == c.account.id && it.closeDate == key }
    // Oldest first, to read down the statement.
    val spends = c.spends.filter { Analysis.dayOf(it.at, zone) in cycle }.sortedBy { it.at }
    val logged = spends.sumOf { it.amountPaise }
    val tickedIds = ticks.filter { it.accountId == c.account.id && it.closeDate == key }.mapTo(HashSet()) { it.expenseId }
    val ticked = spends.filter { it.id in tickedIds }
    var entering by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            if (st == null) {
                Hero("Logged ${Money.format(logged)}", "Type in the statement's spends total for this cycle to compare. Use the spends line, not the amount due.") {
                    Spacer(Modifier.padding(top = 12.dp))
                    Button(onClick = { entering = true }) { Text("Enter statement total") }
                }
            } else {
                val check = StatementCheck(st.spendsPaise, logged)
                Hero(
                    check.text(),
                    "Statement ${Money.format(st.spendsPaise)} · logged ${Money.format(logged)}" +
                        listOfNotNull(
                            st.duePaise?.let { "due ${Money.format(it)}" },
                            st.dueDate?.let { "by ${LocalDate.parse(it).format(dayFmt)}" },
                        ).joinToString(" ").let { if (it.isEmpty()) "" else " · $it" },
                ) {
                    Spacer(Modifier.padding(top = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { entering = true }) { Text("Change") }
                        TextButton(onClick = { removing = true }) { Text("Remove") }
                    }
                }
            }
        }
        item {
            Section("Logged spends · tick them off") {
                Text(
                    if (spends.isEmpty()) "Nothing logged on this card in this cycle."
                    else "${ticked.size} of ${spends.size} ticked · ${Money.format(ticked.sumOf { it.amountPaise })} of ${Money.format(logged)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                spends.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = e.id in tickedIds, onCheckedChange = { on -> vm.setTick(c.account.id, cycle.close, e.id, on) })
                        Box(Modifier.weight(1f)) {
                            SpendRow(e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, c.account.name, today, extra = spendExtra(e, personById, potById)) { onEdit(e) }
                        }
                    }
                }
                TextButton(onClick = { onAddSpend(c.account.id, minOf(cycle.close, today)) }) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add a missing spend")
                }
            }
        }
    }

    if (entering) {
        StatementDialog(st, cycle, onDismiss = { entering = false }) { spendsPaise, duePaise, dueDate ->
            vm.putStatement(StatementEntity(accountId = c.account.id, closeDate = key, spendsPaise = spendsPaise, duePaise = duePaise, dueDate = dueDate?.toString(), note = st?.note ?: ""))
            entering = false
        }
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text("Remove the statement total?") },
            text = { Text("The ticks stay.") },
            confirmButton = { TextButton(onClick = { vm.deleteStatement(c.account.id, cycle.close); removing = false }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } },
        )
    }
}

/** The statement's spends total (needed), and the amount and date due (for reference). */
@Composable
private fun StatementDialog(st: StatementEntity?, cycle: CardCycle, onDismiss: () -> Unit, onSave: (Long, Long?, LocalDate?) -> Unit) {
    var spends by rememberSaveable { mutableStateOf(st?.spendsPaise?.let { Money.toInput(it) } ?: "") }
    var due by rememberSaveable { mutableStateOf(st?.duePaise?.let { Money.toInput(it) } ?: "") }
    var dueDay by rememberSaveable { mutableStateOf((st?.dueDate?.let(LocalDate::parse) ?: cycle.due).toEpochDay()) }
    val spendsPaise = Money.parse(spends)
    val duePaise = if (due.isBlank()) null else Money.parse(due)
    val ok = spendsPaise != null && (due.isBlank() || duePaise != null)
    fun clean(v: String) = v.filter { it.isDigit() || it == '.' || it == ',' }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Statement ${cycle.label()}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    spends, { spends = clean(it) }, label = { Text("Spends total") }, prefix = { Text("₹") }, singleLine = true,
                    supportingText = { Text("The statement's spends or purchases line") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    due, { due = clean(it) }, label = { Text("Amount due (optional)") }, prefix = { Text("₹") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                DateButton(LocalDate.ofEpochDay(dueDay), null, { dueDay = it.toEpochDay() }, label = "Due ")
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { 
                // Keep the date only when it was given: an amount due, or a date other than the worked-out one.
                val day = LocalDate.ofEpochDay(dueDay)
                onSave(spendsPaise!!, duePaise, day.takeIf { duePaise != null || it != cycle.due || st?.dueDate != null })
             }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
