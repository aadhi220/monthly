package app.monthly.data

import androidx.room3.withWriteTransaction
import org.json.JSONArray
import org.json.JSONObject

/** Everything in the app, as read from or written to a backup file. */
data class BackupData(
    val budgets: List<BudgetEntity>,
    val categories: List<CategoryEntity>,
    val accounts: List<AccountEntity>,
    val expenses: List<ExpenseEntity>,
    val legacy: LegacyData,
    val people: List<PersonEntity> = emptyList(),
    val pots: List<PotEntity> = emptyList(),
    val repayments: List<RepaymentEntity> = emptyList(),
)

/** The version 1 card tables, kept as they were. */
data class LegacyData(
    val cards: List<CardEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val spends: List<SpendEntity> = emptyList(),
    val spendTags: List<SpendTagEntity> = emptyList(),
)

/**
 * JSON backup. Version 2: {"app":"monthly","version":2,"budgets","categories","accounts",
 * "expenses","people","pots","repayments","legacy":{cards,tags,spends}}. People, pots,
 * repayments and the spend fields personId, owedPaise and potId came later and are optional,
 * so older version 2 files still import. Version 1 files (cards only) import into the legacy
 * tables. Import replaces everything in the app.
 */
object Backup {
    const val VERSION = 2

    suspend fun read(db: AppDatabase): BackupData = db.backup().run {
        BackupData(
            budgets(), categories(), accounts(), expenses(), LegacyData(cards(), tags(), spends(), spendTags()),
            people(), pots(), repayments(),
        )
    }

    suspend fun replaceAll(db: AppDatabase, d: BackupData) {
        db.withWriteTransaction {
            db.backup().run {
                clearExpenses(); clearBudgets(); clearCategories(); clearAccounts()
                clearRepayments(); clearPeople(); clearPots()
                clearSpendTags(); clearSpends(); clearTags(); clearCards()
                insertBudgets(d.budgets); insertCategories(d.categories); insertAccounts(d.accounts)
                insertPeople(d.people); insertPots(d.pots); insertExpenses(d.expenses); insertRepayments(d.repayments)
                insertCards(d.legacy.cards); insertTags(d.legacy.tags); insertSpends(d.legacy.spends); insertSpendTags(d.legacy.spendTags)
            }
        }
    }

    fun toJson(d: BackupData, exportedAt: Long): String {
        val tagsBySpend = d.legacy.spendTags.groupBy({ it.spendId }, { it.tagId })
        val legacy = JSONObject()
            .put("cards", JSONArray(d.legacy.cards.map {
                JSONObject().put("id", it.id).put("name", it.name).put("limitPaise", it.limitPaise ?: JSONObject.NULL)
                    .put("sortOrder", it.sortOrder).put("archived", it.archived)
            }))
            .put("tags", JSONArray(d.legacy.tags.map {
                JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("sortOrder", it.sortOrder)
            }))
            .put("spends", JSONArray(d.legacy.spends.map {
                JSONObject().put("id", it.id).put("cardId", it.cardId).put("amountPaise", it.amountPaise)
                    .put("note", it.note).put("at", it.at).put("tagIds", JSONArray(tagsBySpend[it.id].orEmpty()))
            }))
        return JSONObject()
            .put("app", "monthly")
            .put("version", VERSION)
            .put("exportedAt", exportedAt)
            .put("budgets", JSONArray(d.budgets.map { JSONObject().put("fromMonth", it.fromMonth).put("amountPaise", it.amountPaise) }))
            .put("categories", JSONArray(d.categories.map {
                JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("sortOrder", it.sortOrder).put("archived", it.archived)
            }))
            .put("accounts", JSONArray(d.accounts.map {
                JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder).put("archived", it.archived)
            }))
            .put("people", JSONArray(d.people.map {
                JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder).put("archived", it.archived)
            }))
            .put("pots", JSONArray(d.pots.map {
                JSONObject().put("id", it.id).put("name", it.name).put("sortOrder", it.sortOrder).put("archived", it.archived)
            }))
            .put("expenses", JSONArray(d.expenses.map {
                JSONObject().put("id", it.id).put("amountPaise", it.amountPaise).put("at", it.at)
                    .put("categoryId", it.categoryId).put("accountId", it.accountId).put("note", it.note)
                    .put("personId", it.personId ?: JSONObject.NULL).put("owedPaise", it.owedPaise)
                    .put("potId", it.potId ?: JSONObject.NULL)
            }))
            .put("repayments", JSONArray(d.repayments.map {
                JSONObject().put("id", it.id).put("personId", it.personId).put("amountPaise", it.amountPaise)
                    .put("at", it.at).put("note", it.note).put("writeOff", it.writeOff)
            }))
            .put("legacy", legacy)
            .toString(2)
    }

    /** Parses and checks a backup. Throws [IllegalArgumentException] with a readable message when it is not valid. */
    fun fromJson(text: String): BackupData {
        val root = try { JSONObject(text) } catch (e: Exception) { throw IllegalArgumentException("Not a JSON file") }
        require(root.optString("app") == "monthly") { "Not a Monthly backup" }
        val version = root.optInt("version")
        require(version in 1..VERSION) { "Backup is from a newer app version" }
        val legacy = parseLegacy(if (version == 1) root else root.optJSONObject("legacy") ?: JSONObject())
        if (version == 1) return BackupData(emptyList(), emptyList(), emptyList(), emptyList(), legacy)

        val budgets = root.getJSONArray("budgets").objects().map { BudgetEntity(it.getString("fromMonth"), it.getLong("amountPaise")) }
        val categories = root.getJSONArray("categories").objects().map {
            CategoryEntity(it.getLong("id"), it.getString("name"), it.optString("color", "#9E9E9E"), it.optInt("sortOrder"), it.optBoolean("archived"))
        }
        val accounts = root.getJSONArray("accounts").objects().map {
            AccountEntity(it.getLong("id"), it.getString("name"), it.optInt("sortOrder"), it.optBoolean("archived"))
        }
        val people = root.optJSONArray("people")?.objects().orEmpty().map {
            PersonEntity(it.getLong("id"), it.getString("name"), it.optInt("sortOrder"), it.optBoolean("archived"))
        }
        val pots = root.optJSONArray("pots")?.objects().orEmpty().map {
            PotEntity(it.getLong("id"), it.getString("name"), it.optInt("sortOrder"), it.optBoolean("archived"))
        }
        val expenses = root.getJSONArray("expenses").objects().map {
            ExpenseEntity(
                it.getLong("id"), it.getLong("amountPaise"), it.getLong("at"), it.getLong("categoryId"), it.getLong("accountId"), it.optString("note"),
                personId = it.optLongOrNull("personId"),
                owedPaise = it.optLong("owedPaise", 0),
                potId = it.optLongOrNull("potId"),
            )
        }
        val repayments = root.optJSONArray("repayments")?.objects().orEmpty().map {
            RepaymentEntity(it.getLong("id"), it.getLong("personId"), it.getLong("amountPaise"), it.getLong("at"), it.optString("note"), it.optBoolean("writeOff"))
        }
        val catIds = categories.mapTo(HashSet()) { it.id }
        val accIds = accounts.mapTo(HashSet()) { it.id }
        val personIds = people.mapTo(HashSet()) { it.id }
        val potIds = pots.mapTo(HashSet()) { it.id }
        require(expenses.all { it.categoryId in catIds }) { "A spend points at a missing category" }
        require(expenses.all { it.accountId in accIds }) { "A spend points at a missing account" }
        require(expenses.all { it.personId == null || it.personId in personIds }) { "A spend points at a missing person" }
        require(expenses.all { it.potId == null || it.potId in potIds }) { "A spend points at a missing pot" }
        require(expenses.all { it.owedPaise in 0..it.amountPaise && (it.owedPaise == 0L || it.personId != null) }) { "A spend has a wrong owed amount" }
        require(repayments.all { it.personId in personIds }) { "A repayment points at a missing person" }
        return BackupData(budgets, categories, accounts, expenses, legacy, people, pots, repayments)
    }

    private fun parseLegacy(o: JSONObject): LegacyData {
        val cards = o.optJSONArray("cards")?.objects().orEmpty().map {
            CardEntity(
                id = it.getLong("id"), name = it.getString("name"),
                limitPaise = if (it.isNull("limitPaise")) null else it.getLong("limitPaise"),
                sortOrder = it.optInt("sortOrder"), archived = it.optBoolean("archived"),
            )
        }
        val tags = o.optJSONArray("tags")?.objects().orEmpty().map {
            TagEntity(id = it.getLong("id"), name = it.getString("name"), color = it.optString("color", "#757575"), sortOrder = it.optInt("sortOrder"))
        }
        val links = mutableListOf<SpendTagEntity>()
        val spends = o.optJSONArray("spends")?.objects().orEmpty().map {
            val s = SpendEntity(id = it.getLong("id"), cardId = it.getLong("cardId"), amountPaise = it.getLong("amountPaise"), note = it.optString("note"), at = it.getLong("at"))
            it.optJSONArray("tagIds")?.let { ids -> for (i in 0 until ids.length()) links += SpendTagEntity(s.id, ids.getLong(i)) }
            s
        }
        val cardIds = cards.mapTo(HashSet()) { it.id }
        val tagIds = tags.mapTo(HashSet()) { it.id }
        require(spends.all { it.cardId in cardIds }) { "An old spend points at a missing card" }
        require(links.all { it.tagId in tagIds }) { "An old spend points at a missing tag" }
        return LegacyData(cards, tags, spends, links.distinct())
    }

    private fun JSONObject.optLongOrNull(key: String): Long? = if (has(key) && !isNull(key)) getLong(key) else null

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
