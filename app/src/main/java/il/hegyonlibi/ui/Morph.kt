package il.hegyonlibi.ui

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import il.hegyonlibi.R

/**
 * Brings a page that is on the screen to a newer build of itself, by changing only what differs:
 * the words of a row, a row that was added, a row that is gone. Everything else stays where it
 * is, with the scroll and the focus, so a press on "+" does not make the whole screen blink.
 *
 * Views are the same when they are of one class, with the same tag (the key of a row) and the
 * same kind (R.id.kind, for what cannot be copied, such as the background of the "on" mark).
 */
object Morph {
    private fun same(a: View, b: View) = a.javaClass === b.javaClass && a.tag == b.tag && a.getTag(R.id.kind) == b.getTag(R.id.kind)

    /** [old] can become [new] without being replaced. */
    fun can(old: View, new: View) = same(old, new)

    /** Returns how many views changed. Views of [new] that were missing move into [old]. */
    fun apply(old: View, new: View): Int {
        var n = 0
        old.setTag(R.id.act, new.getTag(R.id.act))
        if (old.isSelected != new.isSelected) { old.isSelected = new.isSelected; n++ }
        if (old.contentDescription != new.contentDescription) old.contentDescription = new.contentDescription
        if (old is TextView && new is TextView) {
            if (old.textColors.defaultColor != new.textColors.defaultColor) { old.setTextColor(new.textColors); n++ }
            if (old.text.toString() != new.text.toString()) { old.text = new.text; n++ }
        }
        if (old is ViewGroup && new is ViewGroup) n += children(old, new)
        return n
    }

    private fun children(old: ViewGroup, new: ViewGroup): Int {
        var n = 0
        val incoming = List(new.childCount) { new.getChildAt(it) }
        for ((i, v) in incoming.withIndex()) {
            val at = find(old, i, v)
            if (at < 0) { new.removeView(v); old.addView(v, i); n++ }
            else {
                if (at > i) { old.removeViews(i, at - i); n += at - i }
                n += apply(old.getChildAt(i), v)
            }
        }
        val over = old.childCount - incoming.size
        if (over > 0) { old.removeViews(incoming.size, over); n += over }
        return n
    }

    /** Where [v] is among the children of [old] from [from] on, or -1. */
    private fun find(old: ViewGroup, from: Int, v: View): Int {
        for (k in from until old.childCount) {
            val o = old.getChildAt(k)
            if (!same(o, v)) continue
            // without a key: the one in the same place, or (a heading, a note) the same words
            if (v.tag != null || k == from || (v is TextView && (o as TextView).text.toString() == v.text.toString())) return k
        }
        return -1
    }
}
