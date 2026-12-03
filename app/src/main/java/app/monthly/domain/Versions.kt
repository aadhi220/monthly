package app.monthly.domain

/** Compares release tags like "v1.2.0" with the app's version name "1.1.3". */
object Versions {
    /** Numbers of a version: "v1.2.3" → [1, 2, 3]. Anything after a "-" or "+" is ignored. */
    fun parts(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }

    /** True when [tag] is a later version than [current]. Missing parts count as 0. */
    fun isNewer(tag: String, current: String): Boolean {
        val a = parts(tag)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
