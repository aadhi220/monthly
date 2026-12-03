package app.monthly.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Money is stored as whole paise in a Long. The app has one currency: INR. */
object Money {
    private val AMOUNT = Regex("""^\d+(\.\d{1,2})?$""")

    /** "₹1,23,456" or "₹1,23,456.50": Indian digit grouping, paise only when not zero. */
    fun format(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = kotlin.math.abs(paise)
        val rupees = groupIndian((abs / 100).toString())
        val rest = abs % 100
        return if (rest == 0L) "$sign₹$rupees" else "$sign₹$rupees.${rest.toString().padStart(2, '0')}"
    }

    /** Plain number for an edit field: "1234.5" → "1234.50", whole rupees without decimals. */
    fun toInput(paise: Long): String {
        val rest = paise % 100
        return if (rest == 0L) (paise / 100).toString() else "${paise / 100}.${rest.toString().padStart(2, '0')}"
    }

    /** Reads "450", "₹1,200", "99.5". Null for anything else, zero or negative. */
    fun parse(text: String): Long? {
        val clean = text.trim().removePrefix("₹").replace(",", "").replace(" ", "")
        if (!AMOUNT.matches(clean)) return null
        val paise = BigDecimal(clean).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        return paise.takeIf { it > 0 }
    }

    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val head = digits.dropLast(3)
        val groups = head.reversed().chunked(2).map { it.reversed() }.reversed()
        return groups.joinToString(",") + "," + last3
    }
}
