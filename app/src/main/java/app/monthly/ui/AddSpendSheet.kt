package app.monthly.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monthly.data.AccountEntity
import app.monthly.data.CategoryEntity
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Money
import app.monthly.domain.MonthTotals
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

fun hexColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)

private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM")

fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(dayFormat)
}

@Composable
fun ColorDot(color: Color, size: Int = 10) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}

/** The add/edit spend form. Used in the app's sheet and in the quick-add window. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SpendForm(
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    initialCategoryId: Long,
    initialAccountId: Long,
    existing: ExpenseEntity? = null,
    onSave: (ExpenseEntity) -> Unit,
    onDelete: (() -> Unit)? = null,
    /** Creates a category from the form and returns its id; null hides the "Add" chip. */
    onAddCategory: (suspend (String) -> Long?)? = null,
    /** Date a new spend starts on, e.g. the past day being viewed. Default today. */
    initialDate: LocalDate? = null,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val originalDate = existing?.let { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
    val cats = categories.filter { !it.archived || it.id == existing?.categoryId }
    val accs = accounts.filter { !it.archived || it.id == existing?.accountId }

    var amount by rememberSaveable { mutableStateOf(existing?.let { Money.toInput(it.amountPaise) } ?: "") }
    var epochDay by rememberSaveable { mutableLongStateOf((originalDate ?: initialDate?.takeIf { !it.isAfter(today) } ?: today).toEpochDay()) }
    var pickedCat by rememberSaveable { mutableLongStateOf(existing?.categoryId ?: 0L) }
    var pickedAcc by rememberSaveable { mutableLongStateOf(existing?.accountId ?: 0L) }
    var note by rememberSaveable { mutableStateOf(existing?.note ?: "") }
    var pickingDate by remember { mutableStateOf(false) }
    var newCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // The lists can arrive after the first frame, so defaults are worked out on every pass.
    // With no default set, "Others" (not the newest category, which now sorts after it).
    val catId = listOf(pickedCat, initialCategoryId).firstOrNull { id -> cats.any { it.id == id } }
        ?: (cats.firstOrNull { it.name == "Others" } ?: cats.lastOrNull())?.id ?: 0L
    val accId = listOf(pickedAcc, initialAccountId).firstOrNull { id -> accs.any { it.id == id } } ?: accs.firstOrNull()?.id ?: 0L
    val date = LocalDate.ofEpochDay(epochDay)
    val focus = remember { FocusRequester() }
    val paise = Money.parse(amount)
    val canSave = paise != null && catId != 0L && accId != 0L

    fun save() {
        if (!canSave) return
        val at = if (existing != null && date == originalDate) existing.at
        else MonthTotals.atMillisFor(date, today, System.currentTimeMillis(), zone)
        onSave(ExpenseEntity(existing?.id ?: 0, paise!!, at, catId, accId, note))
    }
    LaunchedEffect(Unit) { if (existing == null) focus.requestFocus() }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (existing == null) "Add spend" else "Edit spend", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            AssistChip(
                onClick = { pickingDate = true },
                label = { Text(dayLabel(date, today)) },
                leadingIcon = { Icon(Icons.Default.DateRange, null) },
            )
        }
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' } },
            label = { Text("Amount") },
            prefix = { Text("₹") },
            singleLine = true,
            isError = amount.isNotBlank() && paise == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            textStyle = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )

        Text("Category", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cats.forEach { c ->
                FilterChip(
                    selected = c.id == catId,
                    onClick = { pickedCat = c.id },
                    label = { Text(c.name) },
                    leadingIcon = { ColorDot(hexColor(c.color)) },
                )
            }
            if (onAddCategory != null && newCategory == null) {
                AssistChip(onClick = { newCategory = "" }, label = { Text("Add") }, leadingIcon = { Icon(Icons.Default.Add, null) })
            }
        }
        if (onAddCategory != null) newCategory?.let { text ->
            val nameFocus = remember { FocusRequester() }
            fun add() = scope.launch {
                onAddCategory(text)?.let { pickedCat = it }
                newCategory = null
            }
            LaunchedEffect(Unit) { nameFocus.requestFocus() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { newCategory = it },
                    label = { Text("New category") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) add() else newCategory = null }),
                    modifier = Modifier.weight(1f).focusRequester(nameFocus),
                )
                TextButton(onClick = { if (text.isNotBlank()) add() else newCategory = null }) { Text(if (text.isBlank()) "Cancel" else "Add") }
            }
        }

        Text("Paid with", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accs.forEach { a -> FilterChip(selected = a.id == accId, onClick = { pickedAcc = a.id }, label = { Text(a.name) }) }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Note (optional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            onDelete?.let { TextButton(onClick = it) { Text("Delete", color = MaterialTheme.colorScheme.error) } }
            Spacer(Modifier.weight(1f))
            Button(onClick = { save() }, enabled = canSave) { Text("Save") }
        }
        Spacer(Modifier.height(16.dp))
    }

    if (pickingDate) {
        // The date picker works in UTC midnights.
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { epochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}
