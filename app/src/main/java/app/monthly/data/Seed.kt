package app.monthly.data

/** Starting categories and accounts. The user edits them in Settings. */
object Seed {
    /** "Others" stays last: notification quick add falls back to it. */
    val categories: List<Pair<String, String>> = listOf(
        "Food & Dining" to "#FC8019",
        "Groceries" to "#5AC85A",
        "Personal & Pocket money" to "#8E6CC8",
        "Fuel & Transport" to "#607D8B",
        "Bills" to "#2E9E5B",
        "Healthcare" to "#10847E",
        "Shopping" to "#FF9900",
        "Entertainment" to "#E50914",
        "Others" to "#9E9E9E",
    )

    val accounts: List<String> = listOf("Bank", "Credit card", "Cash")
}
