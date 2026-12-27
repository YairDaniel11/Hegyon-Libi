package il.hegyonlibi.engine

/**
 * The lines of a passage whose two sides are straight. A screen of 240 pixels has four or five words
 * in a line. Filled one after the other, with all the room that is left put between the words, one
 * line is dense and the next has holes in it. Here
 *  - the words of the whole passage are shared among its lines, so that little is left in each;
 *  - what is left goes first into the letters, which become a little wider, as in a printed siddur,
 *    and then between the words, the same in all the line.
 */
object Lines {
    /** How much wider the letters may be: first, and when the gaps would be holes. */
    private const val WIDER = 0.08f
    private const val WIDEST = 0.2f
    /** Of what is left in a line, the part that goes into the letters. */
    private const val SHARE = 0.6f
    /** Gaps wider than this many spaces are holes. */
    private const val HOLE = 3f

    /**
     * Where each line ends: the index after its last word. [w]: the widths of the words,
     * [space]: of a space, [width]: of the line. No line is wider than [width], but for a word that is.
     */
    fun ends(w: FloatArray, space: Float, width: Float): IntArray {
        val n = w.size
        if (n == 0) return IntArray(0)
        // cost[i]: the best that the words from i on can be
        val cost = FloatArray(n + 1)
        val next = IntArray(n + 1)
        for (i in n - 1 downTo 0) {
            cost[i] = Float.MAX_VALUE
            var sum = 0f
            for (j in i until n) {
                sum += w[j] + if (j > i) space else 0f
                if (j > i && sum > width) break
                val left = ((width - sum) / width).coerceAtLeast(0f)
                val c = if (j == n - 1) {
                    // the end of the passage may be short, but not a word alone
                    if (i > 0 && j == i) 0.02f else 0f
                } else left * left * left * 8 + left * left * 0.2f + (if (j == i) 0.3f else 0f)
                val all = c + cost[j + 1]
                if (all < cost[i]) { cost[i] = all; next[i] = j + 1 }
            }
        }
        val out = ArrayList<Int>()
        var i = 0
        while (i < n) { i = next[i]; out.add(i) }
        return out.toIntArray()
    }

    /** How a line is filled: [scale] of the letters, and [gap] between the words. */
    class Fill(val scale: Float, val gap: Float)

    /** [sum]: the widths of the [n] words of the line. [last]: the passage ends in it. */
    fun fill(sum: Float, n: Int, space: Float, width: Float, last: Boolean): Fill {
        val left = width - sum - space * (n - 1)
        if (n < 2 || left <= 0f || sum <= 0f) return Fill(1f, space)
        // the end of a passage stays as it is, unless it is nearly a whole line
        if (last && left > width * 0.08f) return Fill(1f, space)
        var scale = 1f + (left * SHARE / sum).coerceAtMost(WIDER)
        var gap = (width - sum * scale) / (n - 1)
        if (gap > space * HOLE) {
            scale = ((width - space * HOLE * (n - 1)) / sum).coerceIn(scale, 1f + WIDEST)
            gap = (width - sum * scale) / (n - 1)
        }
        return Fill(scale, gap)
    }
}
