package app.monthly.data

import app.monthly.domain.CardCycle
import app.monthly.domain.CardCycles
import app.monthly.domain.CardMove
import app.monthly.domain.CardMoveKind
import app.monthly.domain.CardSpend
import app.monthly.domain.CardStatus
import app.monthly.domain.CardTracker
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A card account as the card screen shows it. Every total is at full amounts (paid-with
 * maths): the bill includes spends for others and from pots.
 */
data class CardInfo(
    val account: AccountEntity,
    /** All spends on the card, newest first. */
    val spends: List<ExpenseEntity>,
    /** All set-aside moves and bills paid, newest first. */
    val moves: List<CardMoveEntity>,
    /** The open cycle (today is in it). Null until the statement days are set. */
    val current: CardCycle?,
    val currentSpends: List<ExpenseEntity>,
    /** The last closed cycle. */
    val previous: CardCycle?,
    val previousTotal: Long,
    /** The bill paid for [previous], or null while it is unpaid. */
    val previousPaid: CardMoveEntity?,
    /** Set-aside status. Null when tracking is off. */
    val status: CardStatus?,
    val trackFrom: LocalDate?,
    /** Closed cycles to check against statements, newest first (the last one first). */
    val closed: List<CardCycle> = emptyList(),
) {
    val currentTotal: Long get() = currentSpends.sumOf { it.amountPaise }

    companion object {
        fun of(a: AccountEntity, spends: List<ExpenseEntity>, moves: List<CardMoveEntity>, today: LocalDate, zone: ZoneId): CardInfo {
            fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            val cardSpends = spends.map { CardSpend(day(it.at), it.amountPaise) }
            val cardMoves = moves.mapNotNull { m -> CardMoveKind.entries.firstOrNull { it.name == m.kind }?.let { CardMove(it, m.amountPaise, day(m.at)) } }
            val close = a.closeDay
            val due = a.dueDay
            val current = if (close != null && due != null) CardCycles.cycleOn(today, close, due) else null
            val previous = if (current != null) CardCycles.previous(current, close!!, due!!) else null
            val paid = previous?.let { CardTracker.billPaidFor(it, cardMoves) }
            val trackFrom = a.trackFrom?.let(::day)
            return CardInfo(
                account = a,
                spends = spends,
                moves = moves,
                current = current,
                currentSpends = current?.let { c -> spends.filter { day(it.at) in c } }.orEmpty(),
                previous = previous,
                previousTotal = previous?.let { CardCycles.total(it, cardSpends) } ?: 0,
                previousPaid = paid?.let { p -> moves.firstOrNull { it.kind == CardMoveKind.BILL_PAID.name && day(it.at) == p.date && it.amountPaise == p.amountPaise } },
                status = trackFrom?.let { CardTracker.status(it, cardSpends, cardMoves) },
                trackFrom = trackFrom,
                closed = if (close != null && due != null) {
                    CardCycles.closedCycles(today, close, due, since = cardSpends.minOfOrNull { it.date })
                } else emptyList(),
            )
        }
    }
}
