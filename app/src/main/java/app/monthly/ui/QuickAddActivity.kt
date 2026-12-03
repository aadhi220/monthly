package app.monthly.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.monthly.app
import app.monthly.data.ExpenseEntity
import app.monthly.domain.Money
import kotlinx.coroutines.launch

/**
 * A see-through window with just the add-spend sheet. Opened from the Quick Settings
 * tile, the widget and the notifications ("Add…", and "Fix it" with a spend to edit).
 */
class QuickAddActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repo = app.repo
        val expenseId = intent.getLongExtra(EXTRA_EXPENSE_ID, 0L)
        val categoryId = intent.getLongExtra(EXTRA_CATEGORY_ID, 0L).takeIf { it != 0L } ?: repo.settings.defaultCategoryId
        setContent {
            SpendTheme {
                val categories by repo.categories.collectAsStateWithLifecycle(initialValue = null)
                val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue = null)
                // Null while loading; for a new spend it stays a placeholder with id -1.
                val existing by produceState<ExpenseEntity?>(null, expenseId) {
                    value = if (expenseId != 0L) repo.expense(expenseId) else ExpenseEntity(-1, 0, 0, 0, 0)
                }
                val cats = categories ?: return@SpendTheme
                val accs = accounts ?: return@SpendTheme
                val loaded = existing ?: return@SpendTheme
                val editing = loaded.takeIf { it.id > 0 }
                ModalBottomSheet(onDismissRequest = { finish() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    SpendForm(
                        cats, accs,
                        initialCategoryId = editing?.categoryId ?: categoryId,
                        initialAccountId = editing?.accountId ?: repo.settings.defaultAccountId,
                        existing = editing,
                        onSave = { e ->
                            app.scope.launch { repo.saveExpense(e) }
                            val name = cats.firstOrNull { it.id == e.categoryId }?.name.orEmpty()
                            Toast.makeText(this@QuickAddActivity, "Saved ${Money.format(e.amountPaise)} · $name", Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        onDelete = editing?.let { e -> { app.scope.launch { repo.deleteExpense(e.id) }; finish() } },
                        onAddCategory = { repo.addCategory(it) },
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_EXPENSE_ID = "expense_id"
        const val EXTRA_CATEGORY_ID = "category_id"
    }
}
