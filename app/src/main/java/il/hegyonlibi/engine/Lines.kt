package il.hegyonlibi.engine

/**
 * The lines of a passage whose two sides are straight. A screen of 240 pixels has four or five words
 * in a line. Filled one after the other, with all the room that is left put between the words, one
 * line is dense and the next has holes in it. Here
 *  - the words of the whole passage are shared among its lines, so that little is left in each, and
 *    a line may also be a little too long: then its letters are a little narrower;
 *  - what is left goes first into the letters, which become a little wider, as in a printed siddur,
 *    and then between the words, the same in all the line.
 */
object Lines {
    /** How narrow the letters may be, and the spaces between the words with them. */
    const val NARROWEST = 0.93f
    private const val TIGHT = 0.85f
    /** How much wider the letters may be: first, and when the gaps would be holes. */
    private const val WIDER = 0.06f
    private const val WIDEST = 0.16f
    /** Of what is left in a line, the part that goes into the letters. */
    private const val SHARE = 0.6f
    /** Gaps wider than this many spaces are holes. */
    private const val HOLE = 2.5f
    /** And with gaps wider than this, two words at the two sides of the screen, a line stays short. */
    private const val MOST = 5f

    /**
     * Where each line ends: the index after its last word. [w]: the widths of the words,
     * [space]: of a space, [width]: of the line. Every line can be written in [width] ([fill]), but for a word that is wider.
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
                sum += w[j]
                val spaces = space * (j - i)
                if (j > i && sum * NARROWEST + spaces * TIGHT > width) break
                val left = (width - sum - spaces) / width
                val c = when {
                    // narrower letters: a line that is missing a word is worse than a dense one
                    left < 0f -> left * left * 4f
                    // the end of the passage may be short, but not a word alone
                    j == n - 1 -> if (i > 0 && j == i) 0.02f else 0f
                    else -> left * left * left * 8 + left * left * 0.2f + (if (j == i) 0.3f else 0f)
                }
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
        if (sum <= 0f) return Fill(1f, space)
        if (left < 0f) {
            val scale = ((width - space * TIGHT * (n - 1)) / sum).coerceIn(0.5f, 1f)
            return Fill(scale, if (n > 1) (width - sum * scale) / (n - 1) else space)
        }
        if (n < 2) return Fill(1f, space)
        // the end of a passage stays as it is, unless it is nearly a whole line
        if (last && left > width * 0.08f) return Fill(1f, space)
        var scale = 1f + (left * SHARE / sum).coerceAtMost(WIDER)
        var gap = (width - sum * scale) / (n - 1)
        if (gap > space * HOLE) {
            scale = ((width - space * HOLE * (n - 1)) / sum).coerceIn(scale, 1f + WIDEST)
            gap = (width - sum * scale) / (n - 1)
            if (gap > space * MOST) return Fill(1f + WIDER, space * HOLE)
        }
        return Fill(scale, gap)
    }

    /**
     * A line as it is really drawn. Letters are as wide as whole pixels, so that a word in letters 1.06 wider
     * is not 1.06 times as wide: [measure] gives the widths of the words at a scale, and the gap is made of what
     * they leave. So no word runs over the side or into the one before it, and the line begins at its place.
     */
    fun exact(f: Fill, n: Int, space: Float, width: Float, full: Boolean, measure: (Float) -> Float): Fill {
        var scale = f.scale
        for (k in 0 until 40) {
            val sum = measure(scale)
            val gap = if (n > 1) (width - sum) / (n - 1) else width - sum
            if (gap >= (if (n > 1) space * 0.7f else 0f) || scale <= 0.5f) return Fill(scale, if (full && n > 1) gap else minOf(gap, f.gap))
            scale -= 0.01f
        }
        return Fill(scale, f.gap)
    }
}
