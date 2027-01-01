package il.hegyonlibi.ui

import android.content.Context
import android.widget.ListAdapter
import android.widget.ListView

/**
 * The list of a prayer's passages. A ListView that is laid out again (one of its texts was written anew,
 * an accessibility service read the screen, its size changed) goes back to the item that is selected in it, and that
 * is where the prayer was opened or the last section gone to: the reader lost their place. This one stays
 * where it is, unless it was asked to go somewhere.
 */
class TextList(ctx: Context) : ListView(ctx) {
    private var asked = true
    private var keeping = false

    override fun setSelection(position: Int) { asked = true; super.setSelection(position) }
    override fun setSelectionFromTop(position: Int, y: Int) { asked = true; super.setSelectionFromTop(position, y) }
    override fun setAdapter(adapter: ListAdapter?) { asked = true; super.setAdapter(adapter) }

    override fun requestLayout() { if (!keeping) super.requestLayout() }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val first = getChildAt(0)
        if (!asked && first != null && firstVisiblePosition < count) {
            keeping = true
            try { super.setSelectionFromTop(firstVisiblePosition, first.top - paddingTop) } finally { keeping = false }
        }
        asked = false
        super.onLayout(changed, l, t, r, b)
    }
}
