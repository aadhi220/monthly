package app.monthly.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.CardInfo
import app.monthly.data.ExpenseEntity
import app.monthly.domain.CardTracker
import app.monthly.domain.MonthSettlement
import app.monthly.data.PersonEntity
import app.monthly.data.PotEntity
import app.monthly.domain.Owed
import app.monthly.domain.Money
import app.monthly.R
import app.monthly.domain.DateSpan
import app.monthly.domain.MonthSummary
import app.monthly.domain.Period
import app.monthly.domain.PeriodSummary
import app.monthly.domain.Share
import app.monthly.domain.Span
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
fun Dashboard(
    vm: MainViewModel,
    onSettings: () -> Unit,
    onAdd: (LocalDate?) -> Unit,
    onEdit: (ExpenseEntity) -> Unit,
    onAnalysis: () -> Unit,
    onOwed: () -> Unit,
    /** Opens card bills: one card by id, or the list for null. */
    onCards: (Long?) -> Unit,
    /** Opens the month-end settlement of a month. */
    onSettle: (YearMonth) -> Unit,
) {
    val period by vm.period.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val previous = when (period.span) {
        Span.DAY -> "Previous day"
        Span.WEEK -> "Previous week"
        Span.MONTH -> "Previous month"
    }

    Scaffold(
        topBar = {
            // A solid background, so the list does not show through the header as it scrolls.
            Surface(color = MaterialTheme.colorScheme.surface) { Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { vm.shift(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, previous) }
                            Text(period.label(today), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { vm.shift(1) }, enabled = !period.isCurrent(today)) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, previous.replace("Previous", "Next"))
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { vm.openAnalysis(DateSpan(period.start, period.end)); onAnalysis() }) {
                            Icon(painterResource(R.drawable.ic_analysis), "Analysis")
                        }
                        IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Settings") }
                    },
                )
                SpanSwitch(period.span, vm::showSpan)
            } }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                // A past day in day view: the new spend starts on that day.
                onClick = { onAdd(period.anchor.takeIf { period.span == Span.DAY && it != today }) },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add spend") },
            )
        },
    ) { pad ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 96.dp)
        // Tapping a category opens Analysis on the period in view, filtered to that category.
        val onCategory: (Long) -> Unit = { id -> vm.openAnalysis(DateSpan(period.start, period.end), id); onAnalysis() }
        if (period.span == Span.MONTH) MonthView(vm, padding, today, onEdit, onCategory, onOwed, onCards, onSettle)
        else PeriodView(vm, padding, today, onEdit, onCategory, onOwed, onCards)
    }
}

/** Day · Week · Month, under the title. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpanSwitch(selected: Span, onSelect: (Span) -> Unit) {
    val spans = listOf(Span.DAY to "Day", Span.WEEK to "Week", Span.MONTH to "Month")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        spans.forEachIndexed { i, (span, text) ->
            SegmentedButton(
                selected = span == selected,
                onClick = { onSelect(span) },
                shape = SegmentedButtonDefaults.itemShape(i, spans.size),
            ) { Text(text) }
        }
    }
}

/** The month: what's left of the budget, per day, charts, spends and past months. */
@Composable
private fun MonthView(
    vm: MainViewModel,
    padding: PaddingValues,
    today: LocalDate,
    onEdit: (ExpenseEntity) -> Unit,
    onCategory: (Long) -> Unit,
    onOwed: () -> Unit,
    onCards: (Long?) -> Unit,
    onSettle: (YearMonth) -> Unit,
) {
    val month by vm.month.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val settled by vm.settled.collectAsStateWithLifecycle()
    val update by vm.updates.available.collectAsStateWithLifecycle()
    val owed by vm.owed.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val accById = accounts.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val current = YearMonth.from(today)
    val s = summary?.takeIf { it.month == month } ?: return

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        update?.let { r ->
            item { Notice("Update available: Monthly ${r.tag.removePrefix("v")}", "Update", false) { vm.updates.show(r) } }
        }
        // Month-end: from the 1st, settle last month until it is marked settled.
        val last = history.firstOrNull { it.month == current.minusMonths(1) }
        val toSettle = last?.let { MonthSettlement.toSettle(today, it, settled) }
        if (month == current && last != null && toSettle != null) {
            item { SettleCard("Settle ${last.month.label()}", MonthSettlement.of(last).text(), last.isOver) { onSettle(last.month) } }
        }
        // Any past month: its settlement, settled or not.
        if (month < current && s.paidPaise > 0) {
            item {
                val done = month in settled
                SettleCard(
                    if (done) "${month.label()} settled" else "Settle ${month.label()}",
                    MonthSettlement.of(s).text(), s.isOver && !done, quiet = done,
                ) { onSettle(month) }
            }
        }
        if (month == current && today.dayOfMonth == today.lengthOfMonth() && s.leftPaise > 0) {
            item { Notice("Last day: what's left (${Money.format(s.leftPaise)}) goes to Savings tomorrow.", null, false) {} }
        }
        item { Hero(s, today) }
        owedItem(Owed.total(owed), onOwed)
        moveItem(cards, onCards)
        if (s.byCategory.isNotEmpty()) {
            item {
                Section("By category · tap one for details") {
                    CategoryDonut(s.spentPaise, s.byCategory, catById.mapValues { it.value.name }, catById.mapValues { hexColor(it.value.color) }, onCategory)
                }
            }
        }
        if (s.byPot.isNotEmpty() || s.forOthersPaise > 0) {
            item {
                Section("Outside budget") {
                    val total = s.byPot.sumOf { it.amountPaise } + s.forOthersPaise
                    s.byPot.forEach { share ->
                        ShareRow("From ${potById[share.id]?.name ?: "?"}", share.amountPaise, total, MaterialTheme.colorScheme.tertiary)
                    }
                    if (s.forOthersPaise > 0) ShareRow("Spent for others", s.forOthersPaise, total, MaterialTheme.colorScheme.tertiary)
                }
            }
        }
        if (s.byAccount.isNotEmpty()) {
            item {
                Section("Paid with · full amounts") {
                    val cardIds = cards.mapTo(HashSet()) { it.account.id }
                    s.byAccount.forEach { share ->
                        // A card opens its statement and set-aside page.
                        val open = if (share.id in cardIds) ({ onCards(share.id) }) else null
                        ShareRow(accById[share.id]?.name ?: "?", share.amountPaise, s.paidPaise, MaterialTheme.colorScheme.primary, open)
                    }
                }
            }
        }
        item {
            Section(if (expenses.isEmpty()) "No spends yet" else "Spends") {
                expenses.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider()
                    SpendRow(
                        e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, accById[e.accountId]?.name ?: "?", today,
                        extra = spendExtra(e, personById, potById),
                    ) { onEdit(e) }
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

/** A day or a week: only what was spent. The budget belongs to the month view. */
@Composable
private fun PeriodView(
    vm: MainViewModel,
    padding: PaddingValues,
    today: LocalDate,
    onEdit: (ExpenseEntity) -> Unit,
    onCategory: (Long) -> Unit,
    onOwed: () -> Unit,
    onCards: (Long?) -> Unit,
) {
    val period by vm.period.collectAsStateWithLifecycle()
    val summary by vm.periodSummary.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val owed by vm.owed.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val accById = accounts.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val s = summary?.takeIf { it.period == period } ?: return

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SpentHero(s, today) }
        owedItem(Owed.total(owed), onOwed)
        moveItem(cards, onCards)
        if (period.span == Span.WEEK) {
            item { Section("Each day") { WeekBars(s, today, onDay = vm::showDay) } }
        }
        if (s.byCategory.isNotEmpty()) {
            item {
                Section("By category · tap one for details") {
                    CategoryDonut(s.spentPaise, s.byCategory, catById.mapValues { it.value.name }, catById.mapValues { hexColor(it.value.color) }, onCategory)
                }
            }
        }
        // Spends for others or from a pot don't count above, but are still listed.
        if (expenses.isNotEmpty()) {
            item {
                Section("Paid with · full amounts") {
                    val paid = s.byAccount.sumOf { it.amountPaise }
                    s.byAccount.forEach { share ->
                        ShareRow(accById[share.id]?.name ?: "?", share.amountPaise, paid, MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Section("Spends") {
                    expenses.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider()
                        SpendRow(
                            e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, accById[e.accountId]?.name ?: "?", today,
                            extra = spendExtra(e, personById, potById),
                        ) { onEdit(e) }
                    }
                }
            }
        }
    }
}

/** "₹450 spent today · 3 spends". */
@Composable
private fun SpentHero(s: PeriodSummary, today: LocalDate) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Text(Money.format(s.spentPaise), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
            val what = s.period.spentPhrase(today)
            val detail = when {
                s.count == 0 -> if (s.period.isCurrent(today)) "Nothing spent yet" else "Nothing spent"
                s.count == 1 -> "$what · 1 spend"
                else -> "$what · ${s.count} spends"
            }
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (s.period.span == Span.WEEK) {
                Text(
                    s.period.weekRange(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Seven bars, Monday to Sunday. Tap one to open that day. Days after today are faded. */
@Composable
private fun WeekBars(s: PeriodSummary, today: LocalDate, onDay: (LocalDate) -> Unit) {
    val max = s.perDay.maxOf { it.second }.coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(Modifier.fillMaxWidth().height(140.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        s.perDay.forEach { (day, paise) ->
            val future = day.isAfter(today)
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable(enabled = !future) { onDay(day) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    if (paise > 0) Money.short(paise) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                    val fraction = (paise.toFloat() / max).coerceIn(0f, 1f)
                    Box(
                        Modifier.fillMaxWidth(0.7f).fillMaxHeight(fraction.coerceAtLeast(0.03f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (paise > 0) primary else track),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        day == today -> primary
                        future -> MaterialTheme.colorScheme.outline
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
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
internal fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun CategoryDonut(spent: Long, shares: List<Share>, names: Map<Long, String>, colors: Map<Long, Color>, onCategory: (Long) -> Unit) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.16f
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                val total = spent.toFloat().coerceAtLeast(1f)
                shares.forEach { share ->
                    val sweep = 360f * share.amountPaise / total
                    val gap = if (shares.size > 1) 1.5f else 0f
                    drawArc(colors[share.id] ?: Color.Gray, start, (sweep - gap).coerceAtLeast(0.5f), false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    start += sweep
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Money.format(spent), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            shares.forEach { share ->
                val pct = (100.0 * share.amountPaise / spent.coerceAtLeast(1)).toInt()
                Row(
                    Modifier.clip(RoundedCornerShape(6.dp)).clickable { onCategory(share.id) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
private fun ShareRow(name: String, amount: Long, total: Long, color: Color, onClick: (() -> Unit)? = null) {
    Column(if (onClick != null) Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick) else Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(Money.format(amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            if (onClick != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open card", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
internal fun SpendRow(
    e: ExpenseEntity,
    category: String,
    color: String?,
    account: String,
    today: LocalDate,
    showDate: Boolean = true,
    /** Who it was for or which pot paid, from [spendExtra]. */
    extra: String? = null,
    onClick: () -> Unit,
) {
    val date = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).toLocalDate()
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ColorDot(color?.let(::hexColor) ?: Color.Gray)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(category, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(dayLabel(date, today).takeIf { showDate }, account, extra, e.note.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(Money.format(e.amountPaise), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** "for Sam", "split with Sam (₹200 theirs)", "from Wifi", or null for my own budget spend. */
internal fun spendExtra(e: ExpenseEntity, people: Map<Long, PersonEntity>, pots: Map<Long, PotEntity>): String? {
    val who = e.personId?.let { id ->
        val name = people[id]?.name ?: "?"
        if (e.owedPaise >= e.amountPaise) "for $name" else "split with $name (${Money.format(e.owedPaise)} theirs)"
    }
    val pot = e.potId?.let { "from ${pots[it]?.name ?: "?"}" }
    return listOfNotNull(who, pot).joinToString(" · ").ifEmpty { null }
}

/** "Owed to you ₹X" on the dashboard; opens the Owed screen. Hidden at zero. */
private fun androidx.compose.foundation.lazy.LazyListScope.owedItem(total: Long, onClick: () -> Unit) {
    if (total <= 0) return
    item {
        Card(
            onClick = onClick,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Owed to you", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(Money.format(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
    }
}

/** "Settle November · Leftover ₹X → move to Savings", opening the settlement. */
@Composable
private fun SettleCard(title: String, detail: String, warn: Boolean, quiet: Boolean = false, onClick: () -> Unit) {
    val color = when {
        quiet -> MaterialTheme.colorScheme.surfaceContainer
        warn -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.tertiaryContainer
    }
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = color)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

/** "Move ₹X to card money" on the dashboard, only when a tracked card is short. */
private fun androidx.compose.foundation.lazy.LazyListScope.moveItem(cards: List<CardInfo>, onCards: (Long?) -> Unit) {
    val short = cards.filter { !it.account.archived && it.status?.isShort == true }
    val total = CardTracker.totalToMove(short.mapNotNull { it.status })
    if (total <= 0) return
    item {
        Card(
            onClick = { onCards(short.singleOrNull()?.account?.id) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Move to card money", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Text(Money.format(total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }
        }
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
