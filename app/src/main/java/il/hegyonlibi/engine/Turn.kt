package il.hegyonlibi.engine

/**
 * How far to scroll for a page, by the lines of the text themselves: the last line that was seen
 * whole is the first of the next page (and going up, the first is the last of the page before), so
 * the eye finds its place, and no line is lost, in every font, size and spacing. [tops] and
 * [bottoms] are those of the lines that are laid out, in order, in pixels from the top of the list;
 * the text is seen from an edge (under the bar, if it is shown) down to [height].
 */
object Turn {
    /** A line may miss a pixel or two of its place at the top, where there is nothing of it but air. At the bottom are its marks: there it is whole, or cut. */
    const val SLACK = 2

    /**
     * Pixels to go down. [now]: the edge before the turn, [then]: after it (the bar goes away).
     * [below]: where the text that is not laid out yet begins, or null when there is none.
     * 0: everything has been seen.
     */
    fun down(tops: IntArray, bottoms: IntArray, now: Int, then: Int, height: Int, below: Int?): Int {
        val i = bottoms.indexOfFirst { it > height }
        val cut = if (i >= 0) i else if (below != null) tops.size else return 0
        // the line before the one that is cut: seen again, unless there is only one on the screen
        if (cut > 0 && tops[cut - 1] > now + SLACK) return tops[cut - 1] - then
        val target = if (cut < tops.size) tops[cut] else below!!
        // a line higher than the screen: on by most of a screen
        if (target <= now + SLACK) return ((height - now) * 9 / 10).coerceAtLeast(1)
        return target - then
    }

    /**
     * A prayer does not end on the edge of the screen: after a turn of [px] its last line, whose bottom is
     * at [end] now, has [blank] pixels under it. If there is no room for them, the turn is a little shorter,
     * so that the last line is still cut, and the next turn brings it with the empty lines.
     */
    fun room(tops: IntArray, bottoms: IntArray, px: Int, then: Int, height: Int, end: Int, blank: Int): Int {
        if (end - px > height || end - px + blank <= height) return px
        tops.map { it - then }.filter { it in 1 until px && end - it > height + blank / 6 }.maxOrNull()?.let { return it }
        // no place for that: without the line that is seen again
        val next = bottoms.indexOfFirst { it > height }.let { if (it >= 0) tops[it] - then else px }
        return if (next > px && end - next + blank <= height) next else px
    }

    /** When everything has been seen: down to empty lines of height [blank] after the last one, whose bottom is at [end]; 0 if they are there already. */
    fun after(end: Int, blank: Int, height: Int): Int = (end + blank - height).coerceAtLeast(0)

    /**
     * Pixels to go up so that the first line that is seen whole becomes the last one of the page
     * before. [then]: the edge after the turn, [above]: the bottom of the text over the lines that are laid out.
     * With [again] false that line is not seen again: for a page that has room for one line, when nothing came of the turn.
     */
    fun up(tops: IntArray, bottoms: IntArray, now: Int, then: Int, height: Int, above: Int, again: Boolean = true): Int {
        val i = tops.indexOfLast { it < now - SLACK }
        // a line higher than the screen
        if (i >= 0 && bottoms[i] >= height) return ((height - now) * 9 / 10).coerceAtLeast(1)
        val end = if (i >= 0) bottoms[i] else above
        // seen again, if there is room over it for one more line at least
        val last = bottoms.getOrNull(i + 1)?.takeIf { b -> again && (i < 0 || b - tops[i] <= height - then) }
        return (height - (last ?: end)).coerceAtLeast(1)
    }

    /** After going up: how much to give back so that no line is cut at [edge], the top of the page. */
    fun trim(tops: IntArray, edge: Int): Int = tops.firstOrNull { it >= edge - SLACK }?.let { (it - edge).coerceAtLeast(0) } ?: 0
}
