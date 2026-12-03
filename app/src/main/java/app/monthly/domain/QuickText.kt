package app.monthly.domain

/** A category or account, for matching typed words. */
data class Named(val id: Long, val name: String)

data class QuickEntry(val amountPaise: Long, val categoryId: Long, val accountId: Long, val note: String)

/**
 * Reads what was typed in the notification: "450", "450 food", "450 food card biryani".
 * The first word is the amount. The next words may pick a category and an account
 * (in either order) when they start a word of exactly one name; the rest is the note.
 */
object QuickText {
    fun parse(text: String, categories: List<Named>, accounts: List<Named>, defaultCategoryId: Long, defaultAccountId: Long): QuickEntry? {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val amount = Money.parse(words[0]) ?: return null
        var category: Named? = null
        var account: Named? = null
        var i = 1
        while (i < words.size && i <= 2) {
            val w = words[i]
            if (category == null) match(w, categories)?.let { category = it; i++; continue }
            if (account == null) match(w, accounts)?.let { account = it; i++; continue }
            break
        }
        val cat = category?.id ?: categories.firstOrNull { it.id == defaultCategoryId }?.id ?: categories.lastOrNull()?.id ?: return null
        val acc = account?.id ?: accounts.firstOrNull { it.id == defaultAccountId }?.id ?: accounts.firstOrNull()?.id ?: return null
        return QuickEntry(amount, cat, acc, words.drop(i).joinToString(" "))
    }

    /** The one item with a name word starting with [word]; null when none or several match. */
    fun match(word: String, items: List<Named>): Named? {
        val w = word.lowercase()
        if (w.length < 2) return null
        val hits = items.filter { n -> n.name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).any { it.startsWith(w) } }
        return hits.singleOrNull()
    }
}
