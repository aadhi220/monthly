package app.monthly.domain

import java.time.LocalDate
import java.time.YearMonth

/** What an account is. Only a [CARD] has a statement cycle and a bill to cover. */
enum class AccountKind(val label: String) {
    BANK("Bank"), CARD("Card"), CASH("Cash"), BALANCE("Balance");

    companion object {
        fun of(name: String?): AccountKind = entries.firstOrNull { it.name == name } ?: BANK
    }
}

/**
 * One statement cycle of a card: spends from [start] to [close], both days included,
 * billed on [close] and due on [due].
 */
data class CardCycle(val start: LocalDate, val close: LocalDate, val due: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in start..close
}

object CardCycles {
    /** The close date in [month]: [closeDay], or the month's last day when the month is shorter. */
    fun closeIn(month: YearMonth, closeDay: Int): LocalDate = month.atDay(closeDay.coerceIn(1, month.lengthOfMonth()))

    /** The due date: the first [dueDay] (clamped to the month length) after [close]. */
    fun dueAfter(close: LocalDate, dueDay: Int): LocalDate {
        val month = YearMonth.from(close)
        val same = month.atDay(dueDay.coerceIn(1, month.lengthOfMonth()))
        return if (same.isAfter(close)) same else month.plusMonths(1).let { it.atDay(dueDay.coerceIn(1, it.lengthOfMonth())) }
    }

    /** The cycle [date] falls in. A spend on the close day belongs to the cycle that closes that day. */
    fun cycleOn(date: LocalDate, closeDay: Int, dueDay: Int): CardCycle {
        val month = YearMonth.from(date)
        val thisClose = closeIn(month, closeDay)
        val close = if (date.isAfter(thisClose)) closeIn(month.plusMonths(1), closeDay) else thisClose
        return cycleClosing(close, closeDay, dueDay)
    }

    /** The cycle before [cycle]. */
    fun previous(cycle: CardCycle, closeDay: Int, dueDay: Int): CardCycle =
        cycleClosing(closeIn(YearMonth.from(cycle.close).minusMonths(1), closeDay), closeDay, dueDay)

    private fun cycleClosing(close: LocalDate, closeDay: Int, dueDay: Int): CardCycle {
        val start = closeIn(YearMonth.from(close).minusMonths(1), closeDay).plusDays(1)
        return CardCycle(start, close, dueAfter(close, dueDay))
    }

    /**
     * Closed cycles before [today], newest first: up to [max], and none that closed before
     * [since] (e.g. the first spend on the card). Always at least the last closed one.
     */
    fun closedCycles(today: LocalDate, closeDay: Int, dueDay: Int, since: LocalDate?, max: Int = 6): List<CardCycle> {
        var c = previous(cycleOn(today, closeDay, dueDay), closeDay, dueDay)
        val out = mutableListOf(c)
        while (out.size < max) {
            c = previous(c, closeDay, dueDay)
            if (since == null || c.close.isBefore(since)) break
            out += c
        }
        return out
    }

    /** Full amounts of [spends] (on any date) that fall in [cycle]. */
    fun total(cycle: CardCycle, spends: List<CardSpend>): Long = spends.filter { it.date in cycle }.sumOf { it.amountPaise }
}

/** A spend on a card, at its full amount: the bill includes spends for others and from pots. */
data class CardSpend(val date: LocalDate, val amountPaise: Long)

enum class CardMoveKind { SET_ASIDE, BILL_PAID }

/** Money set aside for a card's bill, or the bill paid from it. */
data class CardMove(val kind: CardMoveKind, val amountPaise: Long, val date: LocalDate)

/**
 * Where a tracked card stands. Spends count from [trackFrom] on.
 * - owed on the card = spends − bills paid
 * - set aside = moved aside − bills paid
 * - to move now = owed − set aside (negative: that much extra is set aside)
 */
data class CardStatus(val spentPaise: Long, val setAsideTotalPaise: Long, val billsPaidPaise: Long) {
    val owedPaise: Long get() = spentPaise - billsPaidPaise
    val heldPaise: Long get() = setAsideTotalPaise - billsPaidPaise
    val moveNowPaise: Long get() = owedPaise - heldPaise
    val isShort: Boolean get() = moveNowPaise > 0
}

object CardTracker {
    /**
     * The status from [trackFrom] on: spends and moves before that day don't count, so
     * starting again from a later day starts clean.
     */
    fun status(trackFrom: LocalDate, spends: List<CardSpend>, moves: List<CardMove>): CardStatus {
        val m = moves.filter { !it.date.isBefore(trackFrom) }
        return CardStatus(
            spentPaise = spends.filter { !it.date.isBefore(trackFrom) }.sumOf { it.amountPaise },
            setAsideTotalPaise = m.filter { it.kind == CardMoveKind.SET_ASIDE }.sumOf { it.amountPaise },
            billsPaidPaise = m.filter { it.kind == CardMoveKind.BILL_PAID }.sumOf { it.amountPaise },
        )
    }

    /** What to move across all tracked cards: only cards that are short count. */
    fun totalToMove(statuses: List<CardStatus>): Long = statuses.sumOf { it.moveNowPaise.coerceAtLeast(0) }

    /** A bill paid on or after [cycle]'s close day, or null while it is unpaid. */
    fun billPaidFor(cycle: CardCycle, moves: List<CardMove>): CardMove? =
        moves.filter { it.kind == CardMoveKind.BILL_PAID && !it.date.isBefore(cycle.close) }.minByOrNull { it.date }
}

/**
 * A typed-in statement against what was logged on the card in the same cycle (full amounts).
 * Use the statement's spends line, not the amount due: the due amount also nets off last
 * cycle's payment, refunds and cashback.
 */
data class StatementCheck(val statementPaise: Long, val loggedPaise: Long) {
    /** Positive: the statement has more than was logged (a spend is probably missing). */
    val differencePaise: Long get() = statementPaise - loggedPaise
    val matches: Boolean get() = differencePaise == 0L

    /** "Matches", "Statement ₹X more than logged" or "Statement ₹X less than logged". */
    fun text(): String = when {
        matches -> "Matches"
        differencePaise > 0 -> "Statement ${Money.format(differencePaise)} more than logged"
        else -> "Statement ${Money.format(-differencePaise)} less than logged"
    }
}
