package app.monthly.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import app.monthly.app
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Budgets
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SpendTheme { MainContent() } }
    }

    override fun onResume() {
        super.onResume()
        // Re-post the notification in case it was swiped away or the day changed.
        lifecycleScope.launch(Dispatchers.IO) { app.repo.changed() }
    }
}

/** What the add/edit sheet is showing: a new spend, or an existing one. */
private sealed interface Sheet {
    /** A new spend, starting on [date] (default today) and [accountId] (default account). */
    data class Add(val date: LocalDate?, val accountId: Long? = null) : Sheet
    data class Edit(val expense: ExpenseEntity) : Sheet
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContent() {
    val context = LocalContext.current
    val vm: MainViewModel = viewModel { MainViewModel(context.app.repo) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var analysis by rememberSaveable { mutableStateOf(false) }
    var owed by rememberSaveable { mutableStateOf(false) }
    // Card bills: shown when true; on one card when cardId is set, else on the list.
    var cards by rememberSaveable { mutableStateOf(false) }
    var cardId by rememberSaveable { mutableStateOf<Long?>(null) }
    val openCards: (Long?) -> Unit = { cardId = it; cards = true }
    // The month being settled ("2026-12"), or null.
    var settleMonth by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.settingsChanged {}
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
        vm.updates.quietCheck()
    }

    val budgetAsked by vm.budgetAsked.collectAsStateWithLifecycle()
    if (!budgetAsked) {
        AmountDialog(
            "Your monthly budget",
            Budgets.DEFAULT_PAISE,
            "What you can spend each month. Change it any time in Settings.",
            onDismiss = { vm.answerBudget(null) },
        ) { vm.answerBudget(it) }
    }
    UpdateDialog(vm.updates)

    when {
        cards -> {
            BackHandler { cards = false }
            CardsScreen(
                vm, cardId, onBack = { cards = false }, onEdit = { sheet = Sheet.Edit(it) },
                onAddSpend = { acc, day -> sheet = Sheet.Add(day, acc) },
            )
        }
        settings -> {
            BackHandler { settings = false }
            SettingsScreen(vm, onBack = { settings = false }, onCards = openCards)
        }
        owed -> {
            BackHandler { owed = false }
            OwedScreen(vm, onBack = { owed = false }, onEdit = { sheet = Sheet.Edit(it) })
        }
        settleMonth != null -> {
            BackHandler { settleMonth = null }
            SettlementScreen(vm, YearMonth.parse(settleMonth), onBack = { settleMonth = null }, onOwed = { owed = true }, onCards = openCards)
        }
        analysis -> {
            BackHandler { analysis = false }
            AnalysisScreen(vm, onBack = { analysis = false }, onEdit = { sheet = Sheet.Edit(it) })
        }
        else -> Dashboard(
            vm,
            onSettings = { settings = true },
            onAdd = { sheet = Sheet.Add(it) },
            onEdit = { sheet = Sheet.Edit(it) },
            onAnalysis = { analysis = true },
            onOwed = { owed = true },
            onCards = openCards,
            onSettle = { settleMonth = it.toString() },
        )
    }

    sheet?.let { s ->
        val categories by vm.categories.collectAsStateWithLifecycle()
        val accounts by vm.accounts.collectAsStateWithLifecycle()
        val people by vm.people.collectAsStateWithLifecycle()
        val pots by vm.pots.collectAsStateWithLifecycle()
        val prefs = vm.repo.settings
        ModalBottomSheet(onDismissRequest = { sheet = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            when (s) {
                is Sheet.Add -> SpendForm(
                    categories, accounts, prefs.defaultCategoryId, s.accountId ?: prefs.defaultAccountId,
                    onSave = { vm.save(it); sheet = null },
                    onAddCategory = { vm.repo.addCategory(it) },
                    initialDate = s.date,
                    people = people, pots = pots,
                    onAddPerson = { vm.repo.addPerson(it) }, onAddPot = { vm.repo.addPot(it) },
                )
                is Sheet.Edit -> SpendForm(
                    categories, accounts, s.expense.categoryId, s.expense.accountId,
                    existing = s.expense,
                    onSave = { vm.save(it); sheet = null },
                    onAddCategory = { vm.repo.addCategory(it) },
                    onDelete = { vm.delete(s.expense.id); sheet = null },
                    people = people, pots = pots,
                    onAddPerson = { vm.repo.addPerson(it) }, onAddPot = { vm.repo.addPot(it) },
                )
            }
        }
    }
}
