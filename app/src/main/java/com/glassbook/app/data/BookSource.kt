package com.glassbook.app.data

/**
 * One audio file inside a book. Single-file M4Bs have exactly one; a folder of
 * MP3s has as many as there are parts.
 */
data class BookSource(
    val uri: String,
    val durationMs: Long,
    val label: String
)

/**
 * Natural sort, not lexicographic — otherwise "Chapter 10" files before
 * "Chapter 2", which is wrong in the one place ordering actually matters.
 * Digit runs compare numerically, everything else compares as text.
 */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var si = i
                var sj = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0').ifEmpty { "0" }
                val nb = b.substring(sj, j).trimStart('0').ifEmpty { "0" }
                if (na.length != nb.length) return na.length - nb.length
                val cmp = na.compareTo(nb)
                if (cmp != 0) return cmp
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
