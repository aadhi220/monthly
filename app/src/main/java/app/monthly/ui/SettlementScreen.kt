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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.domain.Analysis
import app.monthly.domain.Money
import app.monthly.domain.Owed
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Month-end settlement of [month]: what the budget left over or overran (budget maths), pot
 * spends per pot and what is still owed to me or due on the cards (full amounts), and
 * "Mark settled" (with undo).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettlementScreen(vm: MainViewModel, month: YearMonth, onBack: () -> Unit, onOwed: () -> Unit, onCards: (Long?) -> Unit) {
    val flow = remember(month) { vm.settlement(month) }
    val st by flow.collectAsState(initial = null)
    val settlements by vm.settlements.collectAsStateWithLifecycle()
    val owed by vm.owed.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val potById = pots.associateBy { it.id }
    val done = settlements.firstOrNull { it.month == month.toString() }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var undoing by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                TopAppBar(
                    title = { Text("Settle ${month.label()}") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                )
            }
        },
    ) { pad ->
        val s = st ?: return@Scaffold
        val err = MaterialTheme.colorScheme.error
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text(
                            s.text(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (s.overPaise > 0) err else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Budget ${Money.format(s.budgetPaise)} · counted against it ${Money.format(s.countedPaise)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.padding(top = 12.dp))
                        if (done == null) {
                            Button(onClick = { confirming = true }) { Text("Mark settled") }
                        } else {
                            val day = Analysis.dayOf(done.settledAt, zone).format(DateTimeFormatter.ofPattern("d MMM yyyy"))
                            Text(
                                "Settled on $day" + done.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedButton(onClick = { undoing = true }) { Text("Undo") }
                        }
                    }
                }
            }
            if (s.byPot.isNotEmpty() || s.forOthersPaise > 0) item {
                Section("Outside the budget · full amounts") {
                    s.byPot.forEach { share -> Line("From ${potById[share.id]?.name ?: "?"}", Money.format(share.amountPaise)) }
                    if (s.forOthersPaise > 0) Line("Spent for others", Money.format(s.forOthersPaise))
                }
            }
            val owedTotal = Owed.total(owed)
            val tracked = cards.filter { !it.account.archived && it.status != null }
            if (owedTotal > 0 || tracked.isNotEmpty()) item {
                Section("Still open now") {
                    if (owedTotal > 0) Line("Owed to you", Money.format(owedTotal), onOwed)
                    tracked.forEach { c -> Line(c.account.name, c.status!!.moveText()) { onCards(c.account.id) } }
                }
            }
        }
    }

    if (confirming) {
        var note by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("Settle ${month.label()}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(st?.text() ?: "")
                    OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { vm.settle(month, note); confirming = false }) { Text("Mark settled") } },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
    if (undoing) {
        AlertDialog(
            onDismissRequest = { undoing = false },
            title = { Text("Mark ${month.label()} not settled?") },
            text = { Text("It shows on the dashboard again until you settle it.") },
            confirmButton = { TextButton(onClick = { vm.unsettle(month); undoing = false }) { Text("Undo") } },
            dismissButton = { TextButton(onClick = { undoing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Line(name: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
