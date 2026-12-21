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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import app.monthly.data.PersonEntity
import app.monthly.data.PotEntity
import app.monthly.domain.ForChoice
import app.monthly.domain.Money
import app.monthly.domain.Owed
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
    /**
     * People and pots for the "For" and "Budget" choices. With no [onAddPerson] / [onAddPot]
     * the choices are hidden and a spend keeps what it had (a new one: me, monthly budget).
     */
    people: List<PersonEntity> = emptyList(),
    pots: List<PotEntity> = emptyList(),
    onAddPerson: (suspend (String) -> Long?)? = null,
    onAddPot: (suspend (String) -> Long?)? = null,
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
    val showFor = onAddPerson != null
    val showBudget = onAddPot != null
    var forChoice by rememberSaveable {
        mutableStateOf(existing?.let { Owed.choiceOf(it.personId, it.owedPaise, it.amountPaise) } ?: ForChoice.ME)
    }
    var pickedPerson by rememberSaveable { mutableLongStateOf(existing?.personId ?: 0L) }
    var share by rememberSaveable {
        mutableStateOf(existing?.takeIf { forChoice == ForChoice.SPLIT }?.let { Money.toInput(it.owedPaise) } ?: "")
    }
    var pickedPot by rememberSaveable { mutableLongStateOf(existing?.potId ?: 0L) }
    var newPerson by rememberSaveable { mutableStateOf<String?>(null) }
    var newPot by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // The lists can arrive after the first frame, so defaults are worked out on every pass.
    // With no default set, "Others" (not the newest category, which now sorts after it).
    val catId = listOf(pickedCat, initialCategoryId).firstOrNull { id -> cats.any { it.id == id } }
        ?: (cats.firstOrNull { it.name == "Others" } ?: cats.lastOrNull())?.id ?: 0L
    val accId = listOf(pickedAcc, initialAccountId).firstOrNull { id -> accs.any { it.id == id } } ?: accs.firstOrNull()?.id ?: 0L
    val date = LocalDate.ofEpochDay(epochDay)
    val focus = remember { FocusRequester() }
    val paise = Money.parse(amount)
    val ppl = people.filter { !it.archived || it.id == existing?.personId }
    val pts = pots.filter { !it.archived || it.id == existing?.potId }
    val personId = pickedPerson.takeIf { id -> ppl.any { it.id == id } }
    val potId = pickedPot.takeIf { id -> pts.any { it.id == id } }
    val sharePaise = Money.parse(share)
    val forOk = !showFor || when (forChoice) {
        ForChoice.ME -> true
        ForChoice.SOMEONE_ELSE -> personId != null
        ForChoice.SPLIT -> personId != null && sharePaise != null && (paise == null || sharePaise <= paise)
    }
    val canSave = paise != null && catId != 0L && accId != 0L && forOk

    fun save() {
        if (!canSave) return
        val at = if (existing != null && date == originalDate) existing.at
        else MonthTotals.atMillisFor(date, today, System.currentTimeMillis(), zone)
        val base = ExpenseEntity(existing?.id ?: 0, paise!!, at, catId, accId, note)
        val who = if (showFor) {
            val owed = Owed.owedFor(forChoice, paise, sharePaise ?: 0)
            base.copy(personId = if (forChoice == ForChoice.ME) null else personId, owedPaise = owed)
        } else {
            // Hidden choices: keep what the spend had, with the owed part no larger than the amount.
            base.copy(personId = existing?.personId, owedPaise = (existing?.owedPaise ?: 0).coerceAtMost(paise))
        }
        onSave(who.copy(potId = if (showBudget) potId else existing?.potId))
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
            if (onAddCategory != null && newCategory == null) AddChip { newCategory = "" }
        }
        if (onAddCategory != null) newCategory?.let { text ->
            NewNameField("New category", text, { newCategory = it }, onDone = { name ->
                newCategory = null
                if (name.isNotBlank()) scope.launch { onAddCategory(name)?.let { pickedCat = it } }
            })
        }

        Text("Paid with", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accs.forEach { a -> FilterChip(selected = a.id == accId, onClick = { pickedAcc = a.id }, label = { Text(a.name) }) }
        }

        if (showFor) {
            Text("For", style = MaterialTheme.typography.labelLarge)
            val choices = listOf(ForChoice.ME to "Me", ForChoice.SOMEONE_ELSE to "Someone else", ForChoice.SPLIT to "Split")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                choices.forEachIndexed { i, (c, label) ->
                    SegmentedButton(
                        selected = forChoice == c,
                        onClick = { forChoice = c },
                        shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                    ) { Text(label, maxLines = 1) }
                }
            }
            if (forChoice != ForChoice.ME) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ppl.forEach { p -> FilterChip(selected = p.id == personId, onClick = { pickedPerson = p.id }, label = { Text(p.name) }) }
                    if (newPerson == null) AddChip(if (ppl.isEmpty()) "Add person" else "Add") { newPerson = "" }
                }
                newPerson?.let { text ->
                    NewNameField("Name", text, { newPerson = it }, onDone = { name ->
                        newPerson = null
                        if (name.isNotBlank()) scope.launch { onAddPerson!!(name)?.let { pickedPerson = it } }
                    })
                }
                if (forChoice == ForChoice.SPLIT) {
                    OutlinedTextField(
                        value = share,
                        onValueChange = { v -> share = v.filter { it.isDigit() || it == '.' || it == ',' } },
                        label = { Text("Their share") },
                        prefix = { Text("₹") },
                        singleLine = true,
                        isError = share.isNotBlank() && (sharePaise == null || (paise != null && sharePaise > paise)),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (paise != null) {
                    val owed = Owed.owedFor(forChoice, paise, sharePaise ?: 0)
                    val who = ppl.firstOrNull { it.id == personId }?.name ?: "They"
                    Text(
                        "$who owe${if (who == "They") "" else "s"} you ${Money.format(owed)} · ${Money.format(paise - owed)} is yours",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (showBudget) {
            Text("Budget", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = potId == null, onClick = { pickedPot = 0L }, label = { Text("Monthly budget") })
                pts.forEach { p -> FilterChip(selected = p.id == potId, onClick = { pickedPot = p.id }, label = { Text(p.name) }) }
                if (newPot == null) AddChip(if (pts.isEmpty()) "Add pot" else "Add") { newPot = "" }
            }
            newPot?.let { text ->
                NewNameField("Pot name", text, { newPot = it }, onDone = { name ->
                    newPot = null
                    if (name.isNotBlank()) scope.launch { onAddPot!!(name)?.let { pickedPot = it } }
                })
            }
            if (potId != null) {
                Text(
                    "Paid from the pot: not counted in the monthly budget",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

@Composable
private fun AddChip(label: String = "Add", onClick: () -> Unit) {
    AssistChip(onClick = onClick, label = { Text(label) }, leadingIcon = { Icon(Icons.Default.Add, null) })
}

/** A one-line name field that adds on Done; a blank name cancels. */
@Composable
private fun NewNameField(label: String, text: String, onChange: (String) -> Unit, onDone: (String) -> Unit) {
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { nameFocus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = text,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone(text) }),
            modifier = Modifier.weight(1f).focusRequester(nameFocus),
        )
        TextButton(onClick = { onDone(text) }) { Text(if (text.isBlank()) "Cancel" else "Add") }
    }
}
