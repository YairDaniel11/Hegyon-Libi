package il.hegyonlibi.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Prayers and passages the user adds (files/mine.json). */
object Mine {
    data class Entry(val id: String, val title: String, val text: String)

    private fun file(ctx: Context) = File(ctx.filesDir, "mine.json")

    fun all(ctx: Context): List<Entry> = runCatching {
        val a = JSONArray(file(ctx).readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getString("id"), it.getString("title"), it.getString("text")) } }
    }.getOrDefault(emptyList())

    fun get(ctx: Context, id: String) = all(ctx).firstOrNull { it.id == id }

    private fun save(ctx: Context, list: List<Entry>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("text", it.text)) }
        val f = file(ctx)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(f)
    }

    fun put(ctx: Context, e: Entry) {
        val list = all(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == e.id }
        if (i >= 0) list[i] = e else list += e
        save(ctx, list)
    }

    /** Puts the prayer [id] at place [to] among the others (0 = first). */
    fun move(ctx: Context, id: String, to: Int) {
        val list = all(ctx).toMutableList()
        val e = list.firstOrNull { it.id == id } ?: return
        list.remove(e)
        list.add(to.coerceIn(0, list.size), e)
        save(ctx, list)
    }

    fun remove(ctx: Context, id: String) = save(ctx, all(ctx).filter { it.id != id })

    fun newId() = System.currentTimeMillis().toString(36)
}
