package app.monthly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Analysis
import app.monthly.domain.AnalysisFilter
import app.monthly.domain.DateSpan
import app.monthly.domain.ForWhom
import app.monthly.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

/**
 * Spending for any filter: a date span (month, months or custom range), categories,
 * accounts, who it was for and which budget paid. Shows the total (and, for a whole month,
 * how much counts against the budget), a bar per
 * category, a 6-month trend for the same filter, and the matching spends by date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(vm: MainViewModel, onBack: () -> Unit, onEdit: (ExpenseEntity) -> Unit) {
    val filter by vm.analysisFilter.collectAsStateWithLifecycle()
    val data by vm.analysis.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val catById = categories.associateBy { it.id }
    val accById = accounts.associateBy { it.id }
    val personById = people.associateBy { it.id }
    val potById = pots.associateBy { it.id }
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    var pickingCategories by remember { mutableStateOf(false) }
    var pickingAccounts by remember { mutableStateOf(false) }
    var pickingRange by remember { mutableStateOf(false) }
    var pickingBudgets by remember { mutableStateOf(false) }
    fun update(f: AnalysisFilter) { vm.analysisFilter.value = f }

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    TopAppBar(
                        title = { Text("Analysis") },
                        navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                    )
                    Filters(
                        filter, today,
                        categoryLabel = when (filter.categoryIds.size) {
                            0 -> "All categories"
                            1 -> catById[filter.categoryIds.first()]?.name ?: "1 category"
                            else -> "${filter.categoryIds.size} categories"
                        },
                        accountLabel = when (filter.accountIds.size) {
                            0 -> "All accounts"
                            1 -> accById[filter.accountIds.first()]?.name ?: "1 account"
                            else -> "${filter.accountIds.size} accounts"
                        },
                        budgetLabel = when {
                            filter.budgetIds.isEmpty() -> "All budgets"
                            filter.budgetIds.size > 1 -> "${filter.budgetIds.size} budgets"
                            filter.budgetIds.first() == AnalysisFilter.MONTHLY_BUDGET -> "Monthly budget"
                            else -> potById[filter.budgetIds.first()]?.name ?: "1 pot"
                        },
                        // The budget filter only matters once there is a pot to tell apart.
                        showBudgets = pots.isNotEmpty() || filter.budgetIds.isNotEmpty(),
                        onSpan = { update(filter.copy(span = it)) },
                        onCustomRange = { pickingRange = true },
                        onCategories = { pickingCategories = true },
                        onAccounts = { pickingAccounts = true },
                        onForWhom = { update(filter.copy(forWhom = it)) },
                        onBudgets = { pickingBudgets = true },
                        onClear = { update(AnalysisFilter(filter.span)) },
                    )
                }
            }
        },
    ) { pad ->
        val (r, spends) = data?.takeIf { it.first.filter == filter } ?: return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text(Money.format(r.spentPaise), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                        val what = when (filter.forWhom) {
                            null -> "paid"
                            ForWhom.ME -> "my part"
                            ForWhom.OTHERS -> "spent for others"
                        }
                        Text(
                            "$what · " + if (r.count == 1) "1 spend" else "${r.count} spends",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // The budget share counts only what is against the budget: not pots, not others' parts.
                        r.budgetPaise?.takeIf { it > 0 }?.let { b ->
                            val pct = 100.0 * r.budgetCountedPaise / b
                            val shown = if (pct > 0 && pct < 1) "under 1%" else "${pct.toInt()}%"
                            Text(
                                if (r.budgetCountedPaise == r.spentPaise) "$shown of the ${Money.format(b)} budget"
                                else "${Money.format(r.budgetCountedPaise)} of it counts against the ${Money.format(b)} budget ($shown)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { (r.budgetCountedPaise.toFloat() / b).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                drawStopIndicator = {},
                            )
                        }
                    }
                }
            }
            if (r.byCategory.isNotEmpty()) {
                item {
                    Section("By category · tap to filter") {
                        val max = r.byCategory.first().amountPaise.coerceAtLeast(1)
                        r.byCategory.forEach { share ->
                            val c = catById[share.id]
                            val selected = share.id in filter.categoryIds
                            val dimmed = filter.categoryIds.isNotEmpty() && !selected
                            CategoryBar(
                                name = c?.name ?: "?",
                                color = c?.color?.let(::hexColor) ?: Color.Gray,
                                amount = share.amountPaise,
                                fraction = share.amountPaise.toFloat() / max,
                                selected = selected,
                                dimmed = dimmed,
                            ) {
                                // Tap shows only this category; tapping it again shows all.
                                update(filter.copy(categoryIds = if (filter.categoryIds == setOf(share.id)) emptySet() else setOf(share.id)))
                            }
                        }
                    }
                }
            }
            item {
                Section("Last ${Analysis.TREND_MONTHS} months") {
                    TrendBars(r.trend, filter.span.wholeMonth, today) { m -> update(filter.copy(span = DateSpan.month(m))) }
                }
            }
            item {
                Section(if (spends.isEmpty()) "No spends match" else "Spends") {
                    var lastDay: LocalDate? = null
                    spends.forEachIndexed { i, e ->
                        val day = Analysis.dayOf(e.at, zone)
                        if (day != lastDay) {
                            if (i > 0) Spacer(Modifier.height(4.dp))
                            Text(
                                dayLabel(day, today),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            lastDay = day
                        } else {
                            HorizontalDivider()
                        }
                        SpendRow(
                            e, catById[e.categoryId]?.name ?: "?", catById[e.categoryId]?.color, accById[e.accountId]?.name ?: "?", today,
                            showDate = false, extra = spendExtra(e, personById, potById),
                        ) { onEdit(e) }
                    }
                }
            }
        }
    }

    if (pickingCategories) {
        PickSheet(
            title = "Categories",
            items = categories.filter { !it.archived || it.id in filter.categoryIds }.map { Triple(it.id, it.name, hexColor(it.color)) },
            selected = filter.categoryIds,
            onDone = { update(filter.copy(categoryIds = it)); pickingCategories = false },
            onDismiss = { pickingCategories = false },
        )
    }
    if (pickingAccounts) {
        PickSheet(
            title = "Paid with",
            items = accounts.filter { !it.archived || it.id in filter.accountIds }.map { Triple(it.id, it.name, null) },
            selected = filter.accountIds,
            onDone = { update(filter.copy(accountIds = it)); pickingAccounts = false },
            onDismiss = { pickingAccounts = false },
        )
    }
    if (pickingBudgets) {
        PickSheet(
            title = "Budget",
            items = listOf(Triple(AnalysisFilter.MONTHLY_BUDGET, "Monthly budget", null)) +
                pots.filter { !it.archived || it.id in filter.budgetIds }.map { Triple(it.id, it.name, null) },
            selected = filter.budgetIds,
            onDone = { update(filter.copy(budgetIds = it)); pickingBudgets = false },
            onDismiss = { pickingBudgets = false },
        )
    }
    if (pickingRange) {
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        fun date(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = utc(minOf(filter.span.start, today)),
            initialSelectedEndDateMillis = utc(minOf(filter.span.end, today)),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingRange = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val start = date(state.selectedStartDateMillis!!)
                        val end = state.selectedEndDateMillis?.let(::date) ?: start
                        update(filter.copy(span = DateSpan(start, end)))
                        pickingRange = false
                    },
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingRange = false }) { Text("Cancel") } },
        ) {
            DateRangePicker(state, Modifier.weight(1f), title = { Text("Pick dates", Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

/** Period · Categories · Paid with · For · Budget, as chips, plus Clear when any filter is set. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(
    filter: AnalysisFilter,
    today: LocalDate,
    categoryLabel: String,
    accountLabel: String,
    budgetLabel: String,
    showBudgets: Boolean,
    onSpan: (DateSpan) -> Unit,
    onCustomRange: () -> Unit,
    onCategories: () -> Unit,
    onAccounts: () -> Unit,
    onForWhom: (ForWhom?) -> Unit,
    onBudgets: () -> Unit,
    onClear: () -> Unit,
) {
    var periodMenu by remember { mutableStateOf(false) }
    var forMenu by remember { mutableStateOf(false) }
    val now = YearMonth.from(today)
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            FilterChip(
                selected = true,
                onClick = { periodMenu = true },
                label = { Text(filter.span.label(today)) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
            DropdownMenu(expanded = periodMenu, onDismissRequest = { periodMenu = false }) {
                val options = listOf(
                    "This month" to DateSpan.month(now),
                    "Last month" to DateSpan.month(now.minusMonths(1)),
                    "Last 3 months" to DateSpan.months(now, 3),
                    "Last 6 months" to DateSpan.months(now, 6),
                ) + (2L..6L).map { n -> now.minusMonths(n).let { m -> DateSpan.month(m).label(today) to DateSpan.month(m) } }
                options.forEach { (text, span) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = { onSpan(span); periodMenu = false })
                }
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Pick dates…") }, onClick = { onCustomRange(); periodMenu = false })
            }
        }
        FilterChip(
            selected = filter.categoryIds.isNotEmpty(),
            onClick = onCategories,
            label = { Text(categoryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        FilterChip(
            selected = filter.accountIds.isNotEmpty(),
            onClick = onAccounts,
            label = { Text(accountLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
        )
        Box {
            FilterChip(
                selected = filter.forWhom != null,
                onClick = { forMenu = true },
                label = {
                    Text(
                        when (filter.forWhom) {
                            null -> "Anyone"
                            ForWhom.ME -> "For me"
                            ForWhom.OTHERS -> "For others"
                        },
                    )
                },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
            DropdownMenu(expanded = forMenu, onDismissRequest = { forMenu = false }) {
                listOf(null to "Anyone (full amounts)", ForWhom.ME to "For me (my part)", ForWhom.OTHERS to "For others (their part)").forEach { (w, text) ->
                    DropdownMenuItem(text = { Text(text) }, onClick = { onForWhom(w); forMenu = false })
                }
            }
        }
        if (showBudgets) {
            FilterChip(
                selected = filter.budgetIds.isNotEmpty(),
                onClick = onBudgets,
                label = { Text(budgetLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, null) },
            )
        }
        if (filter.isFiltered) {
            TextButton(onClick = onClear) { Text("Clear") }
        }
    }
}

@Composable
private fun CategoryBar(name: String, color: Color, amount: Long, fraction: Float, selected: Boolean, dimmed: Boolean, onClick: () -> Unit) {
    val alpha = if (dimmed) 0.45f else 1f
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(color.copy(alpha = alpha))
            Spacer(Modifier.width(8.dp))
            Text(
                name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            Text(
                Money.format(amount), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = alpha)))
        }
    }
}

/** One bar per month. The month being viewed is highlighted; tap a bar to view that month. */
@Composable
private fun TrendBars(trend: List<Pair<YearMonth, Long>>, viewed: YearMonth?, today: LocalDate, onMonth: (YearMonth) -> Unit) {
    val max = trend.maxOf { it.second }.coerceAtLeast(1)
    val primary = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        trend.forEach { (m, paise) ->
            val here = m == viewed
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onMonth(m) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(if (paise > 0) Money.short(paise) else "", style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth(0.7f).fillMaxHeight((paise.toFloat() / max).coerceIn(0.03f, 1f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(if (here) primary else primary.copy(alpha = 0.4f)),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + if (m.year != today.year) " ${m.year % 100}" else "",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (here) FontWeight.Bold else FontWeight.Normal,
                    color = if (here) primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A checklist in a bottom sheet. Nothing ticked means "all". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickSheet(
    title: String,
    items: List<Triple<Long, String, Color?>>,
    selected: Set<Long>,
    onDone: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember { mutableStateOf(selected) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { picked = emptySet() }) { Text("All") }
            }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(items, key = { it.first }) { (id, name, color) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { picked = if (id in picked) picked - id else picked + id }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = id in picked, onCheckedChange = { picked = if (it) picked + id else picked - id })
                        color?.let { ColorDot(it); Spacer(Modifier.width(8.dp)) }
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = { onDone(picked) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (picked.isEmpty()) "Show all" else "Show ${picked.size}")
            }
        }
    }
}
