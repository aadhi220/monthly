package app.monthly.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.data.ThemeMode
import app.monthly.domain.Money
import app.monthly.update.Updater
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** One row of an editable list (category or account). */
private data class Item(val id: Long, val name: String, val archived: Boolean, val color: Color?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings = vm.repo.settings
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val pots by vm.pots.collectAsStateWithLifecycle()
    val people by vm.people.collectAsStateWithLifecycle()
    val budget by vm.currentBudget.collectAsStateWithLifecycle()
    var showNotif by remember { mutableStateOf(settings.showNotification) }
    var reminderOn by remember { mutableStateOf(settings.reminderOn) }
    var reminderMin by remember { mutableStateOf(settings.reminderMinutes) }
    var defCat by remember { mutableStateOf(settings.defaultCategoryId) }
    var defAcc by remember { mutableStateOf(settings.defaultAccountId) }
    var editingBudget by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Pair<String, Item?>?>(null) } // ("category"|"account"|"pot"|"person", item or null for new)
    var confirmImport by remember { mutableStateOf(false) }
    var pickingTheme by remember { mutableStateOf(false) }
    val theme by settings.theme.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val toast: (String) -> Unit = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(it, toast) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.import(it, toast) }
    }
    val catItems = categories.map { Item(it.id, it.name, it.archived, hexColor(it.color)) }
    val accItems = accounts.map { Item(it.id, it.name, it.archived, null) }
    val activeCats = catItems.filter { !it.archived }
    val activeAccs = accItems.filter { !it.archived }
    val effCat = activeCats.firstOrNull { it.id == defCat }?.id ?: activeCats.firstOrNull { it.name == "Others" }?.id ?: activeCats.lastOrNull()?.id
    val effAcc = activeAccs.firstOrNull { it.id == defAcc }?.id ?: activeAccs.firstOrNull()?.id
    val timeText = LocalTime.of(reminderMin / 60, reminderMin % 60).format(DateTimeFormatter.ofPattern("h:mm a"))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 32.dp)) {
            item {
                ListItem(
                    headlineContent = { Text("Monthly budget") },
                    supportingContent = { Text("Resets on the 1st. Leftover goes to Savings, overspend comes from Emergency.") },
                    trailingContent = { Text(budget?.let { Money.format(it) } ?: "", style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.clickable { editingBudget = true },
                )
                HorizontalDivider()
                ListItem(
                    headlineContent = { Text("Quick add in notification shade") },
                    supportingContent = { Text("Type an amount right in the notification") },
                    trailingContent = { Switch(showNotif, { on -> showNotif = on; vm.settingsChanged { settings.showNotification = on } }) },
                )
                ListItem(
                    headlineContent = { Text("Daily reminder") },
                    supportingContent = { Text("\"Anything spent today?\" once a day") },
                    trailingContent = { Switch(reminderOn, { on -> reminderOn = on; vm.settingsChanged { settings.reminderOn = on } }) },
                )
                if (reminderOn) {
                    ListItem(
                        headlineContent = { Text("Reminder time") },
                        trailingContent = { Text(timeText, style = MaterialTheme.typography.titleMedium) },
                        modifier = Modifier.clickable { pickingTime = true },
                    )
                }
                HorizontalDivider()
            }
            listSection(
                "Categories", "The marked one is used when the notification text names no category.",
                catItems, effCat,
                onDefault = { id -> defCat = id; vm.settingsChanged { settings.defaultCategoryId = id } },
                onMove = { id, d -> vm.moveCategory(id, d) },
                onEdit = { editing = "category" to it },
                onAdd = { editing = "category" to null },
            )
            listSection(
                "Paid with", "The marked one is used when no account is picked.",
                accItems, effAcc,
                onDefault = { id -> defAcc = id; vm.settingsChanged { settings.defaultAccountId = id } },
                onMove = { id, d -> vm.moveAccount(id, d) },
                onEdit = { editing = "account" to it },
                onAdd = { editing = "account" to null },
            )
            nameSection(
                "Savings pots", "Spends paid from a pot don't count against the monthly budget.",
                pots.map { Item(it.id, it.name, it.archived, null) },
                onEdit = { editing = "pot" to it },
                onAdd = { editing = "pot" to null },
            )
            nameSection(
                "People", "People you spend for. What they owe is under \"Owed to you\".",
                people.map { Item(it.id, it.name, it.archived, null) },
                onEdit = { editing = "person" to it },
                onAdd = { editing = "person" to null },
            )
            item {
                SectionTitle("Appearance")
                ListItem(
                    headlineContent = { Text("Theme") },
                    supportingContent = { Text(themeLabel(theme.mode)) },
                    modifier = Modifier.clickable { pickingTheme = true },
                )
                ListItem(
                    headlineContent = { Text("Pure black") },
                    supportingContent = {
                        Text(if (theme.mode == ThemeMode.LIGHT) "Only used with a dark theme" else "Black background when dark, for AMOLED screens")
                    },
                    trailingContent = {
                        Switch(
                            checked = theme.pureBlack,
                            onCheckedChange = { vm.settingsChanged { settings.setTheme(theme.copy(pureBlack = it)) } },
                            enabled = theme.mode != ThemeMode.LIGHT,
                        )
                    },
                )
                SectionTitle("Backup")
                ListItem(
                    headlineContent = { Text("Export backup") },
                    supportingContent = { Text("Save everything to a JSON file") },
                    modifier = Modifier.clickable { exportLauncher.launch("monthly-backup-${LocalDate.now()}.json") },
                )
                ListItem(
                    headlineContent = { Text("Import backup") },
                    supportingContent = { Text("Replace everything in the app with a backup file") },
                    modifier = Modifier.clickable { confirmImport = true },
                )
                SectionTitle("About")
                ListItem(
                    headlineContent = { Text("Check for updates") },
                    supportingContent = { Text("Monthly ${Updater.currentVersion} · asks GitHub for a newer release") },
                    modifier = Modifier.clickable { vm.updates.checkNow() },
                )
            }
        }
    }

    if (editingBudget) {
        AmountDialog("Monthly budget", budget ?: 0, "Applies from this month on. Past months keep theirs.", onDismiss = { editingBudget = false }) {
            vm.setBudget(it)
            editingBudget = false
        }
    }
    if (pickingTime) {
        val state = rememberTimePickerState(initialHour = reminderMin / 60, initialMinute = reminderMin % 60)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    val m = state.hour * 60 + state.minute
                    reminderMin = m
                    vm.settingsChanged { settings.reminderMinutes = m }
                    pickingTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Cancel") } },
        )
    }
    editing?.let { (kind, item) ->
        NameDialog(
            title = if (item == null) "New $kind" else "Edit $kind",
            item = item,
            onDismiss = { editing = null },
        ) { name, archived ->
            when {
                kind == "pot" && item == null -> vm.addPot(name)
                kind == "pot" -> pots.firstOrNull { it.id == item!!.id }?.let { vm.updatePot(it.copy(name = name, archived = archived)) }
                kind == "person" && item == null -> vm.addPerson(name)
                kind == "person" -> people.firstOrNull { it.id == item!!.id }?.let { vm.updatePerson(it.copy(name = name, archived = archived)) }
                kind == "category" && item == null -> vm.addCategory(name)
                kind == "category" -> categories.firstOrNull { it.id == item!!.id }?.let { vm.updateCategory(it.copy(name = name, archived = archived)) }
                item == null -> vm.addAccount(name)
                else -> accounts.firstOrNull { it.id == item.id }?.let { vm.updateAccount(it.copy(name = name, archived = archived)) }
            }
            editing = null
        }
    }
    if (pickingTheme) {
        AlertDialog(
            onDismissRequest = { pickingTheme = false },
            title = { Text("Theme") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.settingsChanged { settings.setTheme(theme.copy(mode = mode)) }; pickingTheme = false }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = theme.mode == mode, onClick = { vm.settingsChanged { settings.setTheme(theme.copy(mode = mode)) }; pickingTheme = false })
                            Text(themeLabel(mode))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingTheme = false }) { Text("Close") } },
        )
    }
    if (confirmImport) {
        AlertDialog(
            onDismissRequest = { confirmImport = false },
            title = { Text("Replace all data?") },
            text = { Text("Importing deletes the spends, categories and accounts in the app now and puts the backup's in their place. Export first if you want to keep them.") },
            confirmButton = { TextButton(onClick = { confirmImport = false; importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) { Text("Choose file") } },
            dismissButton = { TextButton(onClick = { confirmImport = false }) { Text("Cancel") } },
        )
    }
}

private fun LazyListScope.listSection(
    title: String,
    hint: String,
    items: List<Item>,
    defaultId: Long?,
    onDefault: (Long) -> Unit,
    onMove: (Long, Int) -> Unit,
    onEdit: (Item) -> Unit,
    onAdd: () -> Unit,
) {
    val active = items.filter { !it.archived }
    val archived = items.filter { it.archived }
    item {
        SectionTitle(title)
        Text(hint, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    items(active, key = { "$title-${it.id}" }) { c ->
        val i = active.indexOf(c)
        ListItem(
            leadingContent = { RadioButton(selected = c.id == defaultId, onClick = { onDefault(c.id) }) },
            headlineContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    c.color?.let { ColorDot(it); Spacer(Modifier.width(8.dp)) }
                    Text(c.name)
                }
            },
            trailingContent = {
                Row {
                    IconButton(onClick = { onMove(c.id, -1) }, enabled = i > 0) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                    IconButton(onClick = { onMove(c.id, 1) }, enabled = i < active.lastIndex) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                }
            },
            modifier = Modifier.clickable { onEdit(c) },
        )
    }
    item {
        TextButton(onClick = onAdd, modifier = Modifier.padding(horizontal = 8.dp)) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Add")
        }
    }
    items(archived, key = { "$title-a-${it.id}" }) { c ->
        ListItem(
            headlineContent = { Text(c.name, color = MaterialTheme.colorScheme.onSurfaceVariant) },
            supportingContent = { Text("Archived · tap to edit") },
            modifier = Modifier.clickable { onEdit(c) },
        )
    }
}

/** A plain list of names (pots, people): tap to rename or archive, plus Add. */
private fun LazyListScope.nameSection(title: String, hint: String, items: List<Item>, onEdit: (Item) -> Unit, onAdd: () -> Unit) {
    item {
        SectionTitle(title)
        Text(hint, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    items(items, key = { "$title-${it.id}" }) { c ->
        ListItem(
            headlineContent = { Text(c.name, color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) },
            supportingContent = if (c.archived) ({ Text("Archived · tap to edit") }) else null,
            modifier = Modifier.clickable { onEdit(c) },
        )
    }
    item {
        TextButton(onClick = onAdd, modifier = Modifier.padding(horizontal = 8.dp)) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Add")
        }
    }
}

private fun themeLabel(mode: ThemeMode) = when (mode) {
    ThemeMode.SYSTEM -> "System default"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.DARK -> "Dark"
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
internal fun AmountDialog(title: String, initial: Long, hint: String, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf(if (initial > 0) Money.toInput(initial) else "") }
    val paise = Money.parse(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                text, { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                prefix = { Text("₹") }, singleLine = true, supportingText = { Text(hint) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = { TextButton(enabled = paise != null, onClick = { onSave(paise!!) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NameDialog(title: String, item: Item?, onDismiss: () -> Unit, onSave: (String, Boolean) -> Unit) {
    var name by rememberSaveable { mutableStateOf(item?.name ?: "") }
    var archived by rememberSaveable { mutableStateOf(item?.archived ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Name") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                if (item != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Archived")
                            Text("Hidden from pickers; past spends keep it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(archived, { archived = it })
                    }
                }
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name, archived) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
