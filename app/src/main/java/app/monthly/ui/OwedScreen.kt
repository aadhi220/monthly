package app.monthly.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.ExpenseEntity
import app.monthly.data.RepaymentEntity
import app.monthly.domain.Analysis
import app.monthly.domain.Money
import app.monthly.domain.Owed
import app.monthly.domain.PersonOwed
import java.time.LocalDate
import java.time.ZoneId

/**
 * Who owes me what. The list shows each person and what they still owe; tapping one shows
 * their spends and repayments, with "Add repayment" and "Write off rest".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwedScreen(vm: MainViewModel, onBack: () -> Unit, onEdit: (ExpenseEntity) -> Unit) {
    val owed by vm.owed.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    var personId by rememberSaveable { mutableStateOf<Long?>(null) }
    val names = people.associate { it.id to it.name }
    val open = personId?.let { id -> owed.firstOrNull { it.personId == id } }
    val back = { if (personId != null) personId = null else onBack() }
    androidx.activity.compose.BackHandler(enabled = personId != null) { personId = null }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                TopAppBar(
                    title = { Text(open?.let { names[it.personId] } ?: "Owed to you") },
                    navigationIcon = { IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                )
            }
        },
    ) { pad ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp)
        if (open != null) PersonDetail(vm, open, padding, onEdit)
        else PeopleList(owed, names, padding) { personId = it }
    }
}

@Composable
private fun PeopleList(owed: List<PersonOwed>, names: Map<Long, String>, padding: PaddingValues, onOpen: (Long) -> Unit) {
    val (open, settled) = owed.partition { it.leftPaise != 0L }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(Money.format(Owed.total(owed)), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (owed.isEmpty()) "Pick \"Someone else\" or \"Split\" when you add a spend for a friend"
                        else "owed to you in all",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (open.isNotEmpty()) item {
            Section("Still owed") { open.forEach { PersonRow(it, names) { onOpen(it.personId) } } }
        }
        if (settled.isNotEmpty()) item {
            Section("Settled") { settled.forEach { PersonRow(it, names) { onOpen(it.personId) } } }
        }
    }
}

@Composable
private fun PersonRow(p: PersonOwed, names: Map<Long, String>, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(names[p.personId] ?: "?", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Lent ${Money.format(p.lentPaise)} · paid back ${Money.format(p.repaidPaise)}" +
                    if (p.writtenOffPaise > 0) " · written off ${Money.format(p.writtenOffPaise)}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            when {
                p.leftPaise > 0 -> Money.format(p.leftPaise)
                p.leftPaise < 0 -> "you owe ${Money.format(-p.leftPaise)}"
                else -> "settled"
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PersonDetail(vm: MainViewModel, p: PersonOwed, padding: PaddingValues, onEdit: (ExpenseEntity) -> Unit) {
    val spends by vm.spendsForOthers.collectAsStateWithLifecycle()
    val repayments by vm.repayments.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val accById = accounts.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val mine = spends.filter { it.personId == p.personId }
    val paid = repayments.filter { it.personId == p.personId }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    var adding by rememberSaveable { mutableStateOf(false) }
    var writingOff by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var writeOffDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(
                        if (p.leftPaise >= 0) Money.format(p.leftPaise) else "You owe ${Money.format(-p.leftPaise)}",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (p.leftPaise > 0) "still owed" else if (p.leftPaise == 0L) "settled" else "they paid back more than they owed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.padding(top = 12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { adding = true }) { Text("Add repayment") }
                        if (p.leftPaise > 0) OutlinedButton(onClick = { writingOff = true }) { Text("Write off rest") }
                    }
                }
            }
        }
        item {
            Section(if (mine.isEmpty()) "No spends" else "Spends") {
                mine.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider()
                    SpendRow(
                        e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, accById[e.accountId]?.name ?: "?", today,
                        extra = spendExtra(e, personById, potById),
                    ) { onEdit(e) }
                }
            }
        }
        if (paid.isNotEmpty()) item {
            Section("Paid back · tap to change or remove") {
                paid.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider()
                    RepaymentRow(r, dayLabel(Analysis.dayOf(r.at, zone), today)) { editing = r.id }
                }
            }
        }
    }

    if (adding) {
        AmountDateDialog(
            "Add repayment", p.leftPaise.coerceAtLeast(0), today, "What they paid you back",
            onDismiss = { adding = false },
        ) { paise, day -> vm.addRepayment(p.personId, paise, date = day); adding = false }
    }
    if (writingOff) {
        AlertDialog(
            onDismissRequest = { writingOff = false },
            title = { Text("Write off ${Money.format(p.leftPaise)}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Counts the rest as settled. It stays in your spends; it just isn't owed any more.")
                    DateButton(LocalDate.ofEpochDay(writeOffDay), today, { writeOffDay = it.toEpochDay() })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.addRepayment(p.personId, p.leftPaise, writeOff = true, date = LocalDate.ofEpochDay(writeOffDay)); writingOff = false
                }) { Text("Write off") }
            },
            dismissButton = { TextButton(onClick = { writingOff = false }) { Text("Cancel") } },
        )
    }
    paid.firstOrNull { it.id == editing }?.let { r ->
        AmountDateDialog(
            if (r.writeOff) "Written off" else "Repayment", r.amountPaise, Analysis.dayOf(r.at, zone),
            "Removing it puts this amount back on what they owe",
            onDismiss = { editing = null },
            onRemove = { vm.deleteRepayment(r.id); editing = null },
        ) { paise, day ->
            // Keep the time when the day is unchanged, so the order of the list stays put.
            val at = if (day == Analysis.dayOf(r.at, zone)) r.at else vm.repo.atOn(day)
            vm.updateRepayment(r.copy(amountPaise = paise, at = at)); editing = null
        }
    }
}

@Composable
private fun RepaymentRow(r: RepaymentEntity, day: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (r.writeOff) "Written off" else "Paid back", style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(day, r.note.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(Money.format(r.amountPaise), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}
