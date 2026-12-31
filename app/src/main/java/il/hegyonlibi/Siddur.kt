package il.hegyonlibi

import android.content.Context
import il.hegyonlibi.data.Prefs
import il.hegyonlibi.engine.DataSource
import il.hegyonlibi.engine.DayFlags
import il.hegyonlibi.engine.DivineName
import il.hegyonlibi.engine.Extras
import il.hegyonlibi.engine.FlagTable
import il.hegyonlibi.engine.Item
import il.hegyonlibi.engine.Library
import il.hegyonlibi.engine.Passages
import il.hegyonlibi.engine.Profile
import il.hegyonlibi.engine.Rendered
import il.hegyonlibi.engine.Rites
import il.hegyonlibi.engine.Services
import il.hegyonlibi.engine.Sections
import il.hegyonlibi.engine.Sick
import il.hegyonlibi.prayer.OnShabbat
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.util.LocalDate
import il.hegyonlibi.zmanim.NextTime
import il.hegyonlibi.zmanim.Place
import il.hegyonlibi.zmanim.ZmanKey
import il.hegyonlibi.zmanim.ZmanimCalc
import il.hegyonlibi.zmanim.todayAt
import java.util.Date

/** The prayer engine and its data (assets/data, made by tools/data/build.js), loaded once. */
object Siddur {
    @Volatile private var ready = false
    lateinit var lib: Library; private set
    lateinit var services: Services; private set
    lateinit var extras: Extras; private set
    lateinit var table: FlagTable; private set

    fun init(ctx: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val am = ctx.applicationContext.assets
            val src = DataSource { p -> runCatching { am.open("data/$p") }.getOrNull() }
            lib = Library(src, keep = 3)
            services = Services(lib)
            extras = Extras(src, lib)
            table = FlagTable(am.open("data/flags.bin"))
            ready = true
        }
    }

    fun profile(p: Prefs, place: Place) = Profile(p.nusach, p.female, place.israel, p.withMinyan, p.purimDate)

    const val SHACHARIT = "shacharit"
    const val MINCHA = "mincha"
    const val MAARIV = "maariv"
    val SERVICE_NAMES = mapOf(SHACHARIT to "שחרית", MINCHA to "מנחה", MAARIV to "ערבית")
}

/**
 * Where we are in the halachic day. The day turns at sunset: from then the flags are those of
 * tomorrow, and ערבית is the ערבית of the night that has begun. After midnight and before dawn
 * it is still that night.
 */
class Day(
    val place: Place,
    val civil: LocalDate,
    /** The day whose שחרית and מנחה are next. */
    val day: LocalDate,
    /** The day whose night ערבית belongs to. */
    val night: LocalDate,
    /** shacharit, mincha or maariv: the prayer of this hour. */
    val current: String,
    val flags: DayFlags?,
    val nightFlags: DayFlags?,
    /** The time that comes next for this prayer: "שקיעת החמה ב-16:41", or "". */
    val untilLabel: String,
    /** When [untilLabel] or [current] changes (milliseconds). */
    val nextAt: Long,
) {
    fun flagsFor(service: String) = if (service == Siddur.MAARIV) nightFlags else flags

    companion object {
        fun now(p: Prefs, at: Date = Date()): Day {
            val place = Place.from(p)
            val civil = todayAt(place, at)
            val z = ZmanimCalc.zmanim(civil, place).associate { it.key to it.time.time }
            val now = at.time
            val alot = z[ZmanKey.ALOS] ?: (civil.startMillis(place.timeZone) + 5 * 3600_000L)
            val chatzot = z[ZmanKey.CHATZOS] ?: (civil.startMillis(place.timeZone) + 12 * 3600_000L)
            val sunset = z[ZmanKey.SUNSET] ?: (civil.startMillis(place.timeZone) + 17 * 3600_000L)
            val afterSunset = now >= sunset - 5 * 60_000L
            val beforeDawn = now < alot
            val day = if (afterSunset) civil.plusDays(1) else civil
            val advanced = afterSunset || beforeDawn
            val night = if (advanced) day else day.plusDays(1)
            val current = when {
                beforeDawn || afterSunset -> Siddur.MAARIV
                now < chatzot -> Siddur.SHACHARIT
                else -> Siddur.MINCHA
            }
            fun hm(t: Long) = java.text.SimpleDateFormat("H:mm", java.util.Locale.US).apply { timeZone = place.timeZone }.format(Date(t))
            fun around(n: Int) = ZmanimCalc.zmanim(civil.plusDays(n), place).associate { it.key to it.time.time }
            val next = NextTime.of(current, now, beforeDawn, if (beforeDawn) around(-1) else emptyMap(), z,
                if (current == Siddur.MAARIV && !beforeDawn) around(1) else emptyMap())
            val until = next?.let { (label, t) -> "$label ב-${hm(t)}" } ?: ""
            val nextAt = listOfNotNull(next?.second, (sunset - 5 * 60_000L).takeIf { current == Siddur.MINCHA }, chatzot.takeIf { current == Siddur.SHACHARIT })
                .filter { it > now }.minOrNull() ?: (now + 3600_000L)
            val prof = Siddur.profile(p, place)
            return Day(place, civil, day, night, current,
                Siddur.table.flagsFor(day, prof), Siddur.table.flagsFor(night, prof), until, nextAt)
        }
    }
}

/** Everything the app can open, and how it is shown. */
object Catalog {
    class Opened(val key: String, val title: String, val rendered: Rendered, val sectionHint: String? = null)

    /** The name of the night for ערבית: "ליל שבת", "מוצאי שבת" … or "". */
    fun nightLabel(f: DayFlags?): String {
        if (f == null) return ""
        return when {
            f.has("yom_kippur") -> "ליל יום כיפור"
            f.has("rosh_hashanah") -> "ליל ראש השנה"
            f.has("shabbat") -> "ליל שבת"
            f.has("pesach") && !f.has("chol_hamoed_pesach") -> "ליל פסח"
            f.has("shavuot") -> "ליל שבועות"
            f.has("sukkot") && !f.has("chol_hamoed_sukkot") -> "ליל סוכות"
            f.has("shemini_atzeret") -> "ליל שמיני עצרת"
            f.has("simchat_torah") -> "ליל שמחת תורה"
            f.has("motzaei_shabbat") -> "מוצאי שבת"
            else -> ""
        }
    }

    fun omerDay(day: Day): Int = day.nightFlags?.omerDay?.takeIf { it > 0 } ?: day.flags?.omerDay ?: 0

    /** The page of the [n]th day of the Omer, and the nusach it is of. */
    fun omerPage(nusach: String, n: Int): Pair<String, List<il.hegyonlibi.engine.Seg>?> =
        Siddur.lib.segs("omer/$nusach/$n")?.let { nusach to it } ?: ("edot_mizrach" to Siddur.lib.segs("omer/edot_mizrach/$n"))

    const val KABBALAT_SHABBAT = "x:kabbalat_shabbat"

    /** From Friday morning to the end of the night of שבת, also after sunset, when the day is already שבת. */
    fun isKabbalatShabbat(nusach: String, day: Day): Boolean = Rites.has(nusach, "kabbalat_shabbat") && day.nightFlags?.has("shabbat") == true

    /** The extra prayers that the rite has. */
    fun extras(nusach: String) = Siddur.extras.items.filter { Rites.has(nusach, it.id) }

    /** The extra prayers of this very day, for the top of their page. */
    fun forToday(nusach: String, day: Day): List<String> {
        fun holy(d: LocalDate) = ZmanimCalc.jewishCalendar(d, day.place.israel).isAssurBemelacha
        val eve = if (isKabbalatShabbat(nusach, day)) listOf("kabbalat_shabbat") else emptyList()
        return eve + il.hegyonlibi.prayer.ForToday.ids(day.flags, day.nightFlags, day.current, holy(day.night.minusDays(1)) && !holy(day.night))
    }

    fun slichotKey(p: Prefs, day: Day): String? = day.flags?.let { Siddur.services.slichotKey(p.nusach, it) }

    /**
     * Builds what [id] shows: shacharit, mincha, maariv, omer, slichot, x:<extra>,
     * teh:month, teh:week, teh:books:<n>, teh:ch:<n>. Null if there is nothing to show.
     */
    fun open(ctx: Context, p: Prefs, day: Day, id: String): Opened? {
        Siddur.init(ctx)
        val dn = p.divineName
        Siddur.services.teamim = p.teamim
        Siddur.extras.teamim = p.teamim
        val sick = Sick.names(p.sickNames)
        Siddur.services.sick = if (p.sickOn) sick else emptyList()
        Siddur.extras.sick = sick
        val r: Rendered?
        val title: String
        // the blessings of a weekday's עמידה are written as in the printed siddur, each in one go
        var weekday = false
        when {
            id in Siddur.SERVICE_NAMES -> {
                val f = day.flagsFor(id) ?: return null
                r = Siddur.services.render(p.nusach, id, f)
                weekday = Siddur.services.route(id, f) == "weekday"
                val night = if (id == Siddur.MAARIV) nightLabel(f) else ""
                title = Siddur.SERVICE_NAMES[id]!! + if (night.isNotEmpty()) " · $night" else ""
            }
            id == "omer" -> {
                val d = omerDay(day)
                if (d <= 0) return null
                val (shown, page) = omerPage(p.nusach, d)
                r = page?.let { segs ->
                    Siddur.services.renderSegs(segs, day.nightFlags ?: return null, null)
                }?.let { if (shown != p.nusach) Rites.inOther(it, p.nusach, shown) else it }
                title = "ספירת העומר · יום ${Tehillim.hebNum(d)}"
            }
            id == "slichot" -> {
                r = day.flags?.let { Siddur.services.renderSlichot(p.nusach, it) }
                title = "סליחות"
            }
            id == KABBALAT_SHABBAT -> {
                r = kabbalatShabbat(p, day.nightFlags ?: return null)
                title = titleOf(ctx, id)
            }
            id.startsWith(OnShabbat.PREFIX) -> {
                val service = id.removePrefix(OnShabbat.PREFIX)
                val f = OnShabbat.next(day.day) { Siddur.table.flagsFor(it, Siddur.profile(p, day.place)) } ?: return null
                r = if (service == KABBALAT_SHABBAT) kabbalatShabbat(p, f) else Siddur.services.render(p.nusach, service, f)
                // "שבת" first: at the end of the title it would be cut on a small screen
                title = if (service == KABBALAT_SHABBAT) titleOf(ctx, id) else "שבת · ${titleOf(ctx, service)}"
            }
            id.startsWith("x:") -> {
                val x = id.removePrefix("x:")
                r = day.flags?.let { Siddur.extras.render(x, p.nusach, it) }
                title = Siddur.extras.item(x)?.title ?: return null
            }
            id.startsWith("mine:") -> {
                val e = il.hegyonlibi.data.Mine.get(ctx, id.removePrefix("mine:")) ?: return null
                return Opened(id, e.title, Sections.withStart(mineRendered(e.text)))
            }
            id.startsWith("teh:") -> {
                val t = Tehillim.open(ctx, p, day, id) ?: return null
                return Opened(id, t.first, t.second)
            }
            else -> return null
        }
        if (r == null || r.items.isEmpty()) return null
        return Opened(id, title, Sections.withStart(withName(Passages.arrange(r, weekday), dn)))
    }

    /** A part of ערבית: by the flags of the night, and what needs ten is left out without a minyan. */
    private fun kabbalatShabbat(p: Prefs, night: DayFlags): Rendered? {
        if (!Rites.has(p.nusach, "kabbalat_shabbat")) return null
        val item = Siddur.extras.item("kabbalat_shabbat") ?: return null
        return Siddur.lib.segs("extras/${item.id}/${Siddur.extras.nusachFor(item, p.nusach)}")?.let { Siddur.services.renderSegs(it, night, null) }
    }

    /** A passage the user wrote: a line that starts with "#" is a heading. */
    fun mineRendered(text: String): Rendered {
        val items = ArrayList<Item>(); val nav = ArrayList<Int>()
        val para = ArrayList<String>()
        fun flush() {
            if (para.isEmpty()) return
            val gap = if (items.lastOrNull()?.type == Item.PRAYER) Item.PARAGRAPH else Item.NO_GAP
            items += Item(Item.PRAYER, para.map { esc(it) }, gap); para.clear()
        }
        for (raw in text.split('\n')) {
            val l = raw.trim()
            when {
                l.startsWith("#") -> { flush(); nav += items.size; items += Item(Item.HEADER, listOf(esc(l.trimStart('#').trim()))) }
                l.isEmpty() -> flush()
                else -> para += l
            }
        }
        flush()
        return Rendered(items, nav)
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** What [id] is called, for menus and widgets. */
    fun titleOf(ctx: Context, id: String): String = when {
        id in Siddur.SERVICE_NAMES -> Siddur.SERVICE_NAMES[id]!!
        id == OnShabbat.PREFIX + KABBALAT_SHABBAT -> titleOf(ctx, KABBALAT_SHABBAT)
        id.startsWith(OnShabbat.PREFIX) -> titleOf(ctx, id.removePrefix(OnShabbat.PREFIX)) + " של שבת"
        id == "now" -> "התפילה עכשיו"
        id == "omer" -> "ספירת העומר"
        id == "slichot" -> "סליחות"
        id.startsWith("x:") -> Siddur.extras.item(id.removePrefix("x:"))?.title?.substringBefore(" (") ?: id
        id.startsWith("sec:") -> id.removePrefix("sec:")
        id.startsWith("mine:") -> il.hegyonlibi.data.Mine.get(ctx, id.removePrefix("mine:"))?.title ?: "תפילה שלי"
        id == "teh:today" -> "תהילים יומי"
        id == "teh:all" -> "ספר תהילים"
        id.startsWith("teh:ch:") -> "תהילים פרק " + Tehillim.hebNum(id.removePrefix("teh:ch:").toIntOrNull() ?: 0)
        id.startsWith("teh:book:") -> "תהילים ספר " + id.removePrefix("teh:book:")
        id == "page:tehillim" -> "תהילים"
        id == "page:more" -> "עוד תפילות וברכות"
        id == "page:mine" -> "התפילות שלי"
        id == "page:zmanim" -> "זמני היום"
        id == "page:calendar" -> "לוח שנה"
        id == "page:settings" -> "הגדרות"
        else -> id
    }

    /** Everything a key, a widget or a shortcut can open: id and name. */
    fun choices(ctx: Context): List<Pair<String, String>> {
        val l = ArrayList<String>()
        l += listOf("now", Siddur.SHACHARIT, Siddur.MINCHA, Siddur.MAARIV, "omer", "slichot",
            "sec:עלינו לשבח", "page:tehillim", "teh:today", "teh:all")
        extras(Prefs.get(ctx).nusach).forEach { l += "x:" + it.id }
        il.hegyonlibi.data.Mine.all(ctx).forEach { l += "mine:" + it.id }
        l += listOf("page:more", "page:mine", "page:zmanim", "page:calendar", "page:settings")
        return l.map { it to titleOf(ctx, it) }
    }

    /** The Name as the user wants it, in every line. A title stays as it is written ("ה' מלך"). */
    fun withName(r: Rendered, mode: String): Rendered =
        if (mode == DivineName.SOURCE) r
        else Rendered(r.items.map { if (it.type == Item.HEADER && !DivineName.isWritten(it.text)) it else it.with(it.lines.map { l -> DivineName.apply(l, mode) }) }, r.nav, r.start)
}
