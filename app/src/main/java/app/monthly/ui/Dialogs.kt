package app.monthly.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.monthly.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val longDay = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

/** A button showing [date] that opens a date picker. Dates after [latest] can't be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(date: LocalDate, latest: LocalDate?, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier, label: String = "") {
    var picking by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { picking = true }, modifier = modifier) { Text(label + date.format(longDay)) }
    if (picking) {
        // The date picker works in UTC midnights.
        fun utc(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(
            initialSelectedDateMillis = utc(date),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = latest == null || utcTimeMillis <= utc(latest)
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

/**
 * An amount and a date (no later than today). With [onRemove], also offers "Remove", for
 * editing something already saved.
 */
@Composable
internal fun AmountDateDialog(
    title: String,
    initialPaise: Long,
    initialDate: LocalDate,
    hint: String,
    onDismiss: () -> Unit,
    onRemove: (() -> Unit)? = null,
    onSave: (Long, LocalDate) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(if (initialPaise > 0) Money.toInput(initialPaise) else "") }
    var epochDay by rememberSaveable { mutableStateOf(initialDate.toEpochDay()) }
    val paise = Money.parse(text)?.takeIf { it > 0 }
    val today = LocalDate.now()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    text, { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    prefix = { Text("₹") }, singleLine = true, supportingText = { Text(hint) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                DateButton(LocalDate.ofEpochDay(epochDay), today, { epochDay = it.toEpochDay() })
            }
        },
        confirmButton = { TextButton(enabled = paise != null, onClick = { onSave(paise!!, LocalDate.ofEpochDay(epochDay)) }) { Text("Save") } },
        dismissButton = {
            if (onRemove != null) TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
