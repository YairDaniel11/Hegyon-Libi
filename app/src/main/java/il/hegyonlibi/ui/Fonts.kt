package il.hegyonlibi.ui

import android.content.Context
import android.graphics.Typeface

/**
 * Fonts for the prayer text (all with nikud), bundled in assets/fonts under the SIL Open
 * Font License (הדסים, שופר and כתר of Culmus under the GPL with its font exception), plus the phone's own. Ezra SIL is downloaded at build time.
 */
object Fonts {
    data class Font(val id: String, val label: String, val file: String?)

    val ALL = listOf(
        Font("david", "דוד", "DavidLibre-Regular.ttf"),
        Font("frank", "פרנק רוהל", "FrankRuhlLibre.ttf"),
        Font("noto", "נוטו סריף", "NotoSerifHebrew.ttf"),
        Font("ezra", "עזרא SIL", "EzraSIL.ttf"),
        Font("hadasim", "הדסים", "HadasimCLM-Regular.otf"),
        Font("shofar", "שופר", "ShofarRegular.ttf"),
        Font("keter", "כתר", "KeterYG-Medium.ttf"),
        Font("miriam", "מרים", "MiriamLibre.ttf"),
        Font("arimo", "ארימו (כמו אריאל)", "Arimo.ttf"),
        Font("alef", "אלף", "Alef-Regular.ttf"),
        Font("heebo", "היבו", "Heebo.ttf"),
        Font("assistant", "אסיסטנט", "Assistant.ttf"),
        Font("rubik", "רוביק", "Rubik.ttf"),
        Font("rashi", "כתב רש״י", "NotoRashiHebrew.ttf"),
        Font("system", "של המכשיר", null),
    )

    private val cache = HashMap<String, Typeface>()

    fun available(ctx: Context): List<Font> = ALL.filter { f ->
        f.file == null || runCatching { ctx.assets.open("fonts/" + f.file).close() }.isSuccess
    }

    fun get(ctx: Context, id: String): Typeface = synchronized(cache) {
        cache[id] ?: run {
            val f = ALL.firstOrNull { it.id == id }
            val tf = f?.file?.let { runCatching { Typeface.createFromAsset(ctx.assets, "fonts/$it") }.getOrNull() }
                ?: Typeface.DEFAULT
            cache[id] = tf
            tf
        }
    }

    /** The name of [f], written in its own letters. */
    fun sample(ctx: Context, f: Font): CharSequence = android.text.SpannableString(f.label).apply { setSpan(Letters(get(ctx, f.id)), 0, length, 0) }

    private class Letters(private val face: Typeface) : android.text.style.MetricAffectingSpan() {
        override fun updateMeasureState(p: android.text.TextPaint) { p.typeface = face }
        override fun updateDrawState(p: android.text.TextPaint) { p.typeface = face }
    }

    /**
     * The font for a text with te'amim: [id] if it has them, else the nearest one that does. The
     * others have none, and an old Android shows an empty box in place of each one.
     */
    fun teamim(ctx: Context, id: String): Typeface = get(ctx, when (id) {
        "ezra" -> if (available(ctx).any { it.id == id }) id else "noto"
        "noto", "arimo", "rashi", "shofar", "keter" -> id
        "hadasim" -> "keter"
        "alef", "heebo", "assistant", "rubik", "miriam" -> "arimo"
        else -> "noto"
    })

    /** Wide and joined forms (U+FB21…) that these fonts lack: the same letters, written plainly. */
    private val PLAIN_ONLY = setOf("miriam", "alef", "assistant", "rubik", "rashi")
    private val WIDE = Regex("[\uFB1D-\uFB4F]+")
    fun fit(id: String, s: String): String = if (id !in PLAIN_ONLY || !s.contains(WIDE)) s
        else WIDE.replace(s) { java.text.Normalizer.normalize(it.value, java.text.Normalizer.Form.NFKD) }

    /** The menus: the phone's font, or a Hebrew serif for the classic style. */
    fun ui(ctx: Context, kind: String): Typeface = if (kind == "serif") get(ctx, "frank") else Typeface.DEFAULT
}
