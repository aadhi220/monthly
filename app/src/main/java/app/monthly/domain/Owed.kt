package app.monthly.domain

/** Money paid back by someone, or written off (counted as paid back). */
data class RepaymentAmount(val personId: Long, val amountPaise: Long, val writeOff: Boolean = false)

/** What one person owes: lent on their spends, less what they paid back or was written off. */
data class PersonOwed(val personId: Long, val lentPaise: Long, val repaidPaise: Long, val writtenOffPaise: Long) {
    /** Still owed. Negative when they paid back more than they owed. */
    val leftPaise: Long get() = lentPaise - repaidPaise - writtenOffPaise
}

object Owed {
    /** One row per person with a spend or a repayment, most owed first. */
    fun compute(spends: List<ExpenseAmount>, repayments: List<RepaymentAmount>): List<PersonOwed> {
        val lent = spends.filter { it.personId != null }.groupBy { it.personId!! }.mapValues { (_, l) -> l.sumOf { it.owedPaise } }
        val paid = repayments.groupBy { it.personId }
        return (lent.keys + paid.keys).map { id ->
            val r = paid[id].orEmpty()
            PersonOwed(id, lent[id] ?: 0, r.filter { !it.writeOff }.sumOf { it.amountPaise }, r.filter { it.writeOff }.sumOf { it.amountPaise })
        }.sortedWith(compareByDescending<PersonOwed> { it.leftPaise }.thenBy { it.personId })
    }

    /** Total still owed to me. People who overpaid don't reduce what others owe. */
    fun total(rows: List<PersonOwed>): Long = rows.sumOf { it.leftPaise.coerceAtLeast(0) }

    /**
     * The owed part of a spend for the "For" choice: nothing for me, the whole amount for
     * someone else, and their share (at most the amount) for a split.
     */
    fun owedFor(choice: ForChoice, amountPaise: Long, theirSharePaise: Long): Long = when (choice) {
        ForChoice.ME -> 0
        ForChoice.SOMEONE_ELSE -> amountPaise
        ForChoice.SPLIT -> theirSharePaise.coerceIn(0, amountPaise)
    }

    /** The "For" choice an existing spend was saved with. */
    fun choiceOf(personId: Long?, owedPaise: Long, amountPaise: Long): ForChoice = when {
        personId == null -> ForChoice.ME
        owedPaise >= amountPaise -> ForChoice.SOMEONE_ELSE
        else -> ForChoice.SPLIT
    }
}

/** Who a spend was for, as picked in the add/edit sheet. */
enum class ForChoice { ME, SOMEONE_ELSE, SPLIT }
