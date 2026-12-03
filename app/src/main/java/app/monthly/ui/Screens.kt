package app.monthly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Money
import app.monthly.domain.MonthSummary
import app.monthly.notify.Texts
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

fun YearMonth.label(short: Boolean = false): String {
    val name = month.getDisplayName(if (short) TextStyle.SHORT else TextStyle.FULL, Locale.getDefault())
    return if (year == YearMonth.now().year) name else "$name $year"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dashboard(vm: MainViewModel, onSettings: () -> Unit, onAdd: () -> Unit, onEdit: (ExpenseEntity) -> Unit) {
    val month by vm.month.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val savingsDone by vm.savingsDone.collectAsStateWithLifecycle()
    val update by vm.updates.available.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val accById = accounts.associateBy { it.id }
    val today = LocalDate.now()
    val current = YearMonth.from(today)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { vm.shiftMonth(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                        Text(month.label())
                        IconButton(onClick = { vm.shiftMonth(1) }, enabled = month < current) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
                        }
                    }
                },
                actions = { IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") } },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add spend") })
        },
    ) { pad ->
        val s = summary ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            update?.let { r ->
                item { Notice("Update available: Monthly ${r.tag.removePrefix("v")}", "Update", false) { vm.updates.show(r) } }
            }
            // Month-end: last month's leftover goes to Savings (or the overspend came from Emergency).
            val last = history.firstOrNull { it.month == current.minusMonths(1) }
            if (month == current && last != null && last.spentPaise > 0 && savingsDone != last.month.toString()) {
                item {
                    Notice(Texts.monthEnd(last), if (last.isOver) "OK" else "Done, moved", last.isOver) { vm.markSavingsDone(last.month) }
                }
            }
            if (month == current && today.dayOfMonth == today.lengthOfMonth() && s.leftPaise > 0) {
                item { Notice("Last day: what's left (${Money.format(s.leftPaise)}) goes to Savings tomorrow.", null, false) {} }
            }
            item { Hero(s, today) }
            if (s.byCategory.isNotEmpty()) {
                item {
                    Section("By category") {
                        CategoryDonut(s, catById.mapValues { it.value.name }, catById.mapValues { hexColor(it.value.color) })
                    }
                }
                item {
                    Section("Paid with") {
                        s.byAccount.forEach { share ->
                            ShareRow(accById[share.id]?.name ?: "?", share.amountPaise, s.spentPaise, MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item {
                Section(if (expenses.isEmpty()) "No spends yet" else "Spends") {
                    expenses.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider()
                        SpendRow(e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, accById[e.accountId]?.name ?: "?", today) { onEdit(e) }
                    }
                }
            }
            if (history.any { it.spentPaise > 0 && it.month != current }) {
                item {
                    Section("Past months") {
                        history.filter { it.month != current && it.spentPaise > 0 }.forEach { h -> HistoryRow(h) { vm.showMonth(h.month) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, button: String?, warn: Boolean, onButton: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = if (warn) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            button?.let { TextButton(onClick = onButton) { Text(it) } }
        }
    }
}

@Composable
private fun Hero(s: MonthSummary, today: LocalDate) {
    val err = MaterialTheme.colorScheme.error
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            if (s.isOver) {
                Text(Money.format(s.overPaise) + " over", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, color = err)
                Text("Taken from Emergency", style = MaterialTheme.typography.titleSmall, color = err)
            } else {
                Text(Money.format(s.leftPaise) + " left", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Spent ${Money.format(s.spentPaise)} of ${Money.format(s.budgetPaise)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { s.progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = if (s.isOver) err else MaterialTheme.colorScheme.primary,
                drawStopIndicator = {},
            )
            s.perDayPaise(today)?.let { perDay ->
                Spacer(Modifier.height(12.dp))
                val days = s.daysLeft(today)
                Text(
                    "${Money.format(perDay)} a day for the next $days ${if (days == 1) "day" else "days"}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun CategoryDonut(s: MonthSummary, names: Map<Long, String>, colors: Map<Long, Color>) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.16f
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                val total = s.spentPaise.toFloat().coerceAtLeast(1f)
                s.byCategory.forEach { share ->
                    val sweep = 360f * share.amountPaise / total
                    val gap = if (s.byCategory.size > 1) 1.5f else 0f
                    drawArc(colors[share.id] ?: Color.Gray, start, (sweep - gap).coerceAtLeast(0.5f), false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Money.format(s.spentPaise), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            s.byCategory.forEach { share ->
                val pct = (100.0 * share.amountPaise / s.spentPaise.coerceAtLeast(1)).toInt()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ColorDot(colors[share.id] ?: Color.Gray)
                    Spacer(Modifier.width(8.dp))
                    Text(names[share.id] ?: "?", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("${Money.format(share.amountPaise)} · $pct%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ShareRow(name: String, amount: Long, total: Long, color: Color) {
    Column {
        Row {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(Money.format(amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (amount.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp),
            color = color,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun SpendRow(e: ExpenseEntity, category: String, color: String?, account: String, today: LocalDate, onClick: () -> Unit) {
    val date = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).toLocalDate()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ColorDot(color?.let(::hexColor) ?: Color.Gray)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(category, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(dayLabel(date, today), account, e.note.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(Money.format(e.amountPaise), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HistoryRow(h: MonthSummary, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(h.month.label(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text("${Money.format(h.spentPaise)} spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            if (h.isOver) "${Money.format(h.overPaise)} over" else "${Money.format(h.leftPaise)} saved",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (h.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}
