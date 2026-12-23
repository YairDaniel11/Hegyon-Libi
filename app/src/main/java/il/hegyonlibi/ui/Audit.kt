package il.hegyonlibi.ui

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/**
 * For the emulator test only (adb shell setprop log.tag.hegyon.audit DEBUG): writes to the log
 * every text of a page that does not have room for all its words.
 */
object Audit {
    val on: Boolean by lazy { Log.isLoggable("hegyon.audit", Log.DEBUG) }

    /** The whole of a page, once it has settled. */
    fun page(where: String, v: View) { v.postDelayed({ if (v.isShown) Log.i("hegyon", "[hegyon] audit $where: ${cut(where, v)}") }, 400) }

    fun cut(where: String, v: View): Int {
        var n = 0
        if (v is TextView && v.visibility == View.VISIBLE && v.text.isNotEmpty()) {
            val l = v.layout
            if (l != null) {
                val last = l.lineCount - 1
                val room = v.width - v.compoundPaddingLeft - v.compoundPaddingRight
                val why = when {
                    (0..last).any { l.getEllipsisCount(it) > 0 } -> "…"
                    v.maxLines in 1 until l.lineCount -> "lines ${l.lineCount}/${v.maxLines}"
                    (0..last).any { l.getLineMax(it) > room + 1 } -> "width"
                    l.height > v.height - v.extendedPaddingTop - v.extendedPaddingBottom + 1 && v.maxLines != 1 -> "height"
                    // a word broken in its middle
                    (0 until last).any { i -> l.getLineEnd(i).let { e -> e in 1 until v.text.length && v.text[e - 1].isLetter() && v.text[e].isLetter() } } -> "broken word"
                    else -> null
                }
                if (why != null) { n++; Log.i("hegyon", "[hegyon] cut ($why) $where: ${v.text}") }
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) n += cut(where, v.getChildAt(i))
        return n
    }
}
