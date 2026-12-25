package il.hegyonlibi.ui

/**
 * The look of the app: one of the styles in [Themes.STYLES], each in a light and a dark variant. Menus use bg/surface/text/sub/line; the prayer page uses the reader* colors.
 * Focus: [focusRing] draws a thick ring in the accent over a light fill (נקי); otherwise the
 * focused row is filled with [focusFill] and its text turns [focusText] (לילה, מסורתי).
 */
data class Theme(
    val style: String,
    val dark: Boolean,
    val bg: Int,
    val surface: Int,
    val text: Int,
    val sub: Int,
    val line: Int,
    val accent: Int,
    val onAccent: Int,
    val focusRing: Boolean,
    val focusFill: Int,
    val focusText: Int,
    val barBg: Int,
    val barText: Int,
    val readerBg: Int,
    val readerText: Int,
    val readerInstr: Int,
    val readerAccent: Int,
    /** Home tiles in two columns (מסורתי) instead of a list. */
    val tiles: Boolean = false,
    /** The menus' typeface: "sans" or "serif" (a bundled Hebrew font). */
    val uiFont: String = "sans",
    /** The time that comes next, in the list of the day's times. */
    val soon: Int,
    /** Corners of rows, buttons and cards, in dp. */
    val radius: Int = 12,
    /** Rows without focus: "card" (filled), "outline", or "line" (a line under each). */
    val rows: String = "card",
    /** The card of the present prayer filled with the accent, not only tinted by it. */
    val heroSolid: Boolean = false,
    /** Added to every size of the menus, in sp: a typeface of thin strokes looks smaller than it is. */
    val larger: Float = 0f,
    /** Buttons and the card of the present prayer turn to [focusFill] with [focusText] in focus, instead of keeping the accent. */
    val softFocus: Boolean = false,
) {
    /** Behind the row that is chosen now, in a list to choose from: a plain gray, darker than the other rows (in a dark theme, lighter). */
    val chosen: Int get() = if (dark) 0xFF53575E.toInt() else 0xFFABB0B7.toInt()
    /** The ring around it when it has the focus too. */
    val chosenRing: Int get() = if (Ui.contrast(accent, chosen) >= 3.0) accent else text
}

object Themes {
    private fun c(v: Long) = v.toInt()

    val CLEAN_LIGHT = Theme("clean", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFF1F4F8), text = c(0xFF14213D), sub = c(0xFF4A5568), line = c(0xFFC3CBD8),
        accent = c(0xFF1D4ED8), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFEAF0FF), focusText = c(0xFF14213D),
        barBg = c(0xFF14213D), barText = c(0xFFFFFFFF), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF111111), readerInstr = c(0xFF8A5A00), readerAccent = c(0xFF1D4ED8))
    val CLEAN_DARK = Theme("clean", true,
        bg = c(0xFF0B101B), surface = c(0xFF222D45), text = c(0xFFF4F7FD), sub = c(0xFFC6CFDF), line = c(0xFF4D5C7A),
        accent = c(0xFF8FB6FF), onAccent = c(0xFF0B101B), focusRing = true, focusFill = c(0xFF2C4680), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF000000), barText = c(0xFF8FB6FF), soon = c(0xFFFF9A90),
        readerBg = c(0xFF0B101B), readerText = c(0xFFF4F7FD), readerInstr = c(0xFFF2C67E), readerAccent = c(0xFF8FB6FF))

    val NIGHT_LIGHT = Theme("night", false,
        bg = c(0xFFFFF8EC), surface = c(0xFFF6EAD2), text = c(0xFF1C1C1C), sub = c(0xFF5A4E3C), line = c(0xFFCDB98F),
        accent = c(0xFF8A5200), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFFF2B33D), focusText = c(0xFF121212),
        barBg = c(0xFF1C1C1C), barText = c(0xFFF2B33D), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFF8EC), readerText = c(0xFF1C1C1C), readerInstr = c(0xFF8A5200), readerAccent = c(0xFF8A5200))
    val NIGHT_DARK = Theme("night", true,
        bg = c(0xFF0E0E0E), surface = c(0xFF2B2B2B), text = c(0xFFFFFFFF), sub = c(0xFFD2D2D2), line = c(0xFF5E5E5E),
        accent = c(0xFFF7BE50), onAccent = c(0xFF121212), focusRing = false, focusFill = c(0xFFF7BE50), focusText = c(0xFF121212),
        barBg = c(0xFF000000), barText = c(0xFFF7BE50), soon = c(0xFFFF9A90),
        readerBg = c(0xFF0E0E0E), readerText = c(0xFFF7F1E4), readerInstr = c(0xFFF7BE50), readerAccent = c(0xFFF7BE50))

    val CLASSIC_LIGHT = Theme("classic", false,
        bg = c(0xFFF6EFE0), surface = c(0xFFEDE3CC), text = c(0xFF2B1B12), sub = c(0xFF5C4632), line = c(0xFFC3B189),
        accent = c(0xFF7A1F2B), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFF7A1F2B), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF7A1F2B), barText = c(0xFFFFFFFF), soon = c(0xFFB3001B),
        readerBg = c(0xFFFBF6EA), readerText = c(0xFF2B1B12), readerInstr = c(0xFF7A1F2B), readerAccent = c(0xFF7A1F2B),
        tiles = true, uiFont = "serif")
    val CLASSIC_DARK = Theme("classic", true,
        bg = c(0xFF17100B), surface = c(0xFF38291F), text = c(0xFFF8EDD9), sub = c(0xFFD9C8AE), line = c(0xFF6E5847),
        accent = c(0xFFF3B3B9), onAccent = c(0xFF17100B), focusRing = false, focusFill = c(0xFFF3B3B9), focusText = c(0xFF17100B),
        barBg = c(0xFF4A0F18), barText = c(0xFFFFFFFF), soon = c(0xFFFF8A80),
        readerBg = c(0xFF17100B), readerText = c(0xFFF8EDD9), readerInstr = c(0xFFF3B3B9), readerAccent = c(0xFFF3B3B9),
        tiles = true, uiFont = "serif")

    // דיו
    val DYO_LIGHT = Theme("dyo", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFFFFFFF), text = c(0xFF000000), sub = c(0xFF3D3D3D), line = c(0xFF9A9A9A),
        accent = c(0xFF000000), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFDADADA), focusText = c(0xFF000000),
        barBg = c(0xFF000000), barText = c(0xFFFFFFFF), soon = c(0xFFB00012),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF000000), readerInstr = c(0xFF555555), readerAccent = c(0xFF000000), uiFont = "serif", radius = 0, rows = "line", heroSolid = true, larger = 3f, softFocus = true)
    val DYO_DARK = Theme("dyo", true,
        bg = c(0xFF000000), surface = c(0xFF000000), text = c(0xFFFFFFFF), sub = c(0xFFD0D0D0), line = c(0xFF6E6E6E),
        accent = c(0xFFFFFFFF), onAccent = c(0xFF000000), focusRing = true, focusFill = c(0xFF3A3A3A), focusText = c(0xFFFFFFFF),
        barBg = c(0xFFFFFFFF), barText = c(0xFF000000), soon = c(0xFFFF8A80),
        readerBg = c(0xFF000000), readerText = c(0xFFFFFFFF), readerInstr = c(0xFFC8C8C8), readerAccent = c(0xFFFFFFFF), uiFont = "serif", radius = 0, rows = "line", heroSolid = true, larger = 3f, softFocus = true)
    // ים
    val YAM_LIGHT = Theme("yam", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFE3F4F4), text = c(0xFF06302F), sub = c(0xFF2C5553), line = c(0xFFA9D3D1),
        accent = c(0xFF006B68), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFC5ECEA), focusText = c(0xFF06302F),
        barBg = c(0xFF006B68), barText = c(0xFFFFFFFF), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF0B2423), readerInstr = c(0xFF006B68), readerAccent = c(0xFF006B68), radius = 22, heroSolid = true)
    val YAM_DARK = Theme("yam", true,
        bg = c(0xFF061C1E), surface = c(0xFF16383B), text = c(0xFFEAFBFA), sub = c(0xFFB5D9D7), line = c(0xFF3A676A),
        accent = c(0xFF5FE0D6), onAccent = c(0xFF04211F), focusRing = true, focusFill = c(0xFF1F5558), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF02100F), barText = c(0xFF5FE0D6), soon = c(0xFFFF9A90),
        readerBg = c(0xFF061C1E), readerText = c(0xFFEAFBFA), readerInstr = c(0xFF5FE0D6), readerAccent = c(0xFF5FE0D6), radius = 22, heroSolid = true)
    // זית
    val ZAYIT_LIGHT = Theme("zayit", false,
        bg = c(0xFFF7F8EE), surface = c(0xFFE6EAD2), text = c(0xFF222A12), sub = c(0xFF4A5530), line = c(0xFFBFC7A0),
        accent = c(0xFF4B5E1A), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFF4B5E1A), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF3A4914), barText = c(0xFFFFFFFF), soon = c(0xFFA81820),
        readerBg = c(0xFFFBFCF4), readerText = c(0xFF1D230F), readerInstr = c(0xFF4B5E1A), readerAccent = c(0xFF4B5E1A), uiFont = "serif", radius = 8)
    val ZAYIT_DARK = Theme("zayit", true,
        bg = c(0xFF14180C), surface = c(0xFF2A321A), text = c(0xFFF1F4E2), sub = c(0xFFCBD3AE), line = c(0xFF56633A),
        accent = c(0xFFBBD46A), onAccent = c(0xFF14180C), focusRing = false, focusFill = c(0xFFBBD46A), focusText = c(0xFF14180C),
        barBg = c(0xFF0B0E06), barText = c(0xFFBBD46A), soon = c(0xFFFF9C8C),
        readerBg = c(0xFF14180C), readerText = c(0xFFF1F4E2), readerInstr = c(0xFFBBD46A), readerAccent = c(0xFFBBD46A), uiFont = "serif", radius = 8)
    // חרס
    val HERES_LIGHT = Theme("heres", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFFBE7DB), text = c(0xFF33170A), sub = c(0xFF67402C), line = c(0xFFE2B79D),
        accent = c(0xFFA83E0B), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFFFD3B8), focusText = c(0xFF33170A),
        barBg = c(0xFF7A2B05), barText = c(0xFFFFFFFF), soon = c(0xFFA3001B),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF26110A), readerInstr = c(0xFFA83E0B), readerAccent = c(0xFFA83E0B), radius = 14)
    val HERES_DARK = Theme("heres", true,
        bg = c(0xFF1C0F08), surface = c(0xFF3D2416), text = c(0xFFFFF0E6), sub = c(0xFFE6C6B3), line = c(0xFF74492F),
        accent = c(0xFFFFA36B), onAccent = c(0xFF1C0F08), focusRing = true, focusFill = c(0xFF62351B), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF100703), barText = c(0xFFFFA36B), soon = c(0xFFFF9D9D),
        readerBg = c(0xFF1C0F08), readerText = c(0xFFFFF0E6), readerInstr = c(0xFFFFA36B), readerAccent = c(0xFFFFA36B), radius = 14)
    // פחם
    val PEHHAM_LIGHT = Theme("pehham", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFFFFFFF), text = c(0xFF111111), sub = c(0xFF444444), line = c(0xFF8C8C8C),
        accent = c(0xFF3D3D00), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFFFFE600), focusText = c(0xFF111111),
        barBg = c(0xFF111111), barText = c(0xFFFFE600), soon = c(0xFFB00012),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF000000), readerInstr = c(0xFF555000), readerAccent = c(0xFF3D3D00), radius = 4, rows = "outline", heroSolid = true)
    val PEHHAM_DARK = Theme("pehham", true,
        bg = c(0xFF000000), surface = c(0xFF000000), text = c(0xFFFFFFFF), sub = c(0xFFD6D6D6), line = c(0xFF707070),
        accent = c(0xFFFFE600), onAccent = c(0xFF000000), focusRing = false, focusFill = c(0xFFFFE600), focusText = c(0xFF000000),
        barBg = c(0xFF1C1C1C), barText = c(0xFFFFE600), soon = c(0xFFFF8A80),
        readerBg = c(0xFF000000), readerText = c(0xFFFFFFFF), readerInstr = c(0xFFFFE600), readerAccent = c(0xFFFFE600), radius = 4, rows = "outline", heroSolid = true)
    // חצות
    val HATZOT_LIGHT = Theme("hatzot", false,
        bg = c(0xFFF4F6FC), surface = c(0xFFDDE4F5), text = c(0xFF111B3D), sub = c(0xFF3F4B73), line = c(0xFFAEBBDD),
        accent = c(0xFF24408E), onAccent = c(0xFFFFFFFF), focusRing = false, focusFill = c(0xFF24408E), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF16275C), barText = c(0xFFFFFFFF), soon = c(0xFFB3121D),
        readerBg = c(0xFFFAFBFE), readerText = c(0xFF0E1633), readerInstr = c(0xFF24408E), readerAccent = c(0xFF24408E), uiFont = "serif")
    val HATZOT_DARK = Theme("hatzot", true,
        bg = c(0xFF0A1128), surface = c(0xFF1F2D5A), text = c(0xFFF3F6FF), sub = c(0xFFC5D0EE), line = c(0xFF4A5C95),
        accent = c(0xFFA9C7FF), onAccent = c(0xFF0A1128), focusRing = false, focusFill = c(0xFFA9C7FF), focusText = c(0xFF0A1128),
        barBg = c(0xFF050917), barText = c(0xFFA9C7FF), soon = c(0xFFFF9A90),
        readerBg = c(0xFF0A1128), readerText = c(0xFFF3F6FF), readerInstr = c(0xFFA9C7FF), readerAccent = c(0xFFA9C7FF), uiFont = "serif")
    // יער
    val YAAR_LIGHT = Theme("yaar", false,
        bg = c(0xFFFFFFFF), surface = c(0xFFE0F2E6), text = c(0xFF0B2A18), sub = c(0xFF335440), line = c(0xFFA6CFB4),
        accent = c(0xFF0A6B3A), onAccent = c(0xFFFFFFFF), focusRing = true, focusFill = c(0xFFBFE8CD), focusText = c(0xFF0B2A18),
        barBg = c(0xFF07502B), barText = c(0xFFFFFFFF), soon = c(0xFFB3121D),
        readerBg = c(0xFFFFFFFF), readerText = c(0xFF0A2114), readerInstr = c(0xFF0A6B3A), readerAccent = c(0xFF0A6B3A), radius = 20, heroSolid = true)
    val YAAR_DARK = Theme("yaar", true,
        bg = c(0xFF07170E), surface = c(0xFF1A3A28), text = c(0xFFEFFBF3), sub = c(0xFFBBDCC7), line = c(0xFF40694F),
        accent = c(0xFF7BE8A4), onAccent = c(0xFF06180D), focusRing = true, focusFill = c(0xFF24593B), focusText = c(0xFFFFFFFF),
        barBg = c(0xFF030B06), barText = c(0xFF7BE8A4), soon = c(0xFFFF9A90),
        readerBg = c(0xFF07170E), readerText = c(0xFFEFFBF3), readerInstr = c(0xFF7BE8A4), readerAccent = c(0xFF7BE8A4), radius = 20, heroSolid = true)

    /** Each style, light and dark, in the order of the settings. */
    private val ALL by lazy { listOf(
        Triple("נקי", CLEAN_LIGHT, CLEAN_DARK), Triple("לילה", NIGHT_LIGHT, NIGHT_DARK), Triple("מסורתי", CLASSIC_LIGHT, CLASSIC_DARK),
        Triple("דיו", DYO_LIGHT, DYO_DARK), Triple("ים", YAM_LIGHT, YAM_DARK), Triple("זית", ZAYIT_LIGHT, ZAYIT_DARK),
        Triple("חרס", HERES_LIGHT, HERES_DARK), Triple("פחם", PEHHAM_LIGHT, PEHHAM_DARK), Triple("חצות", HATZOT_LIGHT, HATZOT_DARK),
        Triple("יער", YAAR_LIGHT, YAAR_DARK)) }
    val STYLES: List<Pair<String, String>> by lazy { ALL.map { (name, light, _) -> light.style to name } }
    /** [style], or the first theme when there is none of that name. */
    fun known(style: String): String = (ALL.firstOrNull { it.second.style == style } ?: ALL[0]).second.style
    fun name(style: String): String = (ALL.firstOrNull { it.second.style == style } ?: ALL[0]).first
    val MODES = listOf("system" to "לפי המכשיר", "light" to "בהיר", "dark" to "כהה", "sun" to "בהיר ביום, כהה בלילה")

    /** [night]: it is between sunset and dawn (for mode "sun"); [systemDark]: the device is in dark mode. */
    fun resolve(style: String, mode: String, night: Boolean, systemDark: Boolean): Theme {
        val dark = when (mode) { "dark" -> true; "light" -> false; "sun" -> night; else -> systemDark }
        val (_, l, d) = ALL.firstOrNull { it.second.style == style } ?: ALL[0]
        return if (dark) d else l
    }
}
