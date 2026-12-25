package il.hegyonlibi.engine

/**
 * How far to scroll for a page, by the lines of the text themselves: the first line that was not
 * seen whole becomes the first of the next page, so none is lost and none is read twice, in every
 * font, size and spacing. [tops] and [bottoms] are those of the lines that are laid out, in order,
 * in pixels from the top of the list; the text is seen from an edge (under the bar, if it is
 * shown) down to [height].
 */
object Turn {
    /** A line may miss a pixel or two of its place after rounding. */
    const val SLACK = 2

    /**
     * Pixels to go down. [now]: the edge before the turn, [then]: after it (the bar goes away).
     * [below]: where the text that is not laid out yet begins, or null when there is none.
     * 0: everything has been seen.
     */
    fun down(tops: IntArray, bottoms: IntArray, now: Int, then: Int, height: Int, below: Int?): Int {
        val i = bottoms.indexOfFirst { it > height + SLACK }
        val target = if (i >= 0) tops[i] else below ?: return 0
        // a line higher than the screen: on by most of a screen
        if (target <= now + SLACK) return ((height - now) * 9 / 10).coerceAtLeast(1)
        return target - then
    }

    /** When everything has been seen: down to an empty line of height [blank] after the last one, whose bottom is at [end]; 0 if it is there already. */
    fun after(end: Int, blank: Int, height: Int): Int = (end + blank - height).coerceAtLeast(0)

    /**
     * Pixels to go up so that the last line that is hidden (or cut) above becomes the last one of
     * the page before. [above]: the bottom of the text over the lines that are laid out.
     */
    fun up(tops: IntArray, bottoms: IntArray, now: Int, height: Int, above: Int): Int {
        val i = tops.indexOfLast { it < now - SLACK }
        val end = if (i >= 0) bottoms[i] else above
        // a line higher than the screen
        if (i >= 0 && end >= height) return ((height - now) * 9 / 10).coerceAtLeast(1)
        return (height - end).coerceAtLeast(1)
    }

    /** After going up: how much to give back so that no line is cut at [edge], the top of the page. */
    fun trim(tops: IntArray, edge: Int): Int = tops.firstOrNull { it >= edge - SLACK }?.let { (it - edge).coerceAtLeast(0) } ?: 0

    /** When a held key is let go: on in [dir] to the next line that can stand at [edge], at least [least] pixels away; 0 if none is laid out. */
    fun rest(tops: IntArray, edge: Int, dir: Int, least: Int): Int =
        if (dir > 0) tops.firstOrNull { it - edge >= least }?.let { it - edge } ?: 0
        else tops.lastOrNull { edge - it >= least }?.let { it - edge } ?: 0
}
