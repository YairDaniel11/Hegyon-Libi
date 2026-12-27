package il.hegyonlibi.engine

import il.hegyonlibi.prayer.HomeOrder
import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** What the user found on a Friday: תחנון in מנחה, and קבלת שבת, which has a page of its own now. */
class ShabbatEveTest {
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 40)
    private val services = Services(lib)
    private val table by lazy { FlagTable(File(data, "flags.bin").inputStream()) }
    private val rites = listOf("ashkenaz", Rites.HAGRA, "sfard", "edot_mizrach", Rites.BALADI)
    private val friday = LocalDate.of(2026, 12, 25)

    @Before fun texts() = assumeTrue("run tools/data/build.js first", data.exists())

    private fun flags(n: String, d: LocalDate, minyan: Boolean = true) = table.flagsFor(d, Profile(n, false, true, minyan, "fourteenth"))!!
    private fun Rendered.words() = items.map { Text.plain(it.lines.joinToString(" ").replace(Regex("<[^>]*>"), "")) }
    private fun shown(n: String, service: String, d: LocalDate, minyan: Boolean = true) = services.render(n, service, flags(n, d, minyan))!!.words()

    @Test fun noTachanunInMinchaOfFriday() {
        val tachanun = Regex("^תחנון|^תחנונים$|נפילת אפי|בבית האבל אין אומרים|^שומר ישראל|ואנחנו לא נדע")
        for (n in rites) for (minyan in listOf(true, false)) {
            val s = shown(n, "mincha", friday, minyan)
            assertEquals(n, emptyList<String>(), s.filter { tachanun.containsMatchIn(it) })
            assertTrue(n, s.any { it.startsWith(if (n == Rites.BALADI) "יהיו לרצון" else "עלינו לשבח") })
            // on the Thursday before it, and in שחרית of Friday itself, there is
            assertTrue(n, shown(n, "mincha", friday.minusDays(1), minyan).any { tachanun.containsMatchIn(it) })
            assertTrue(n, shown(n, "shacharit", friday, minyan).any { tachanun.containsMatchIn(it) })
        }
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard")) assertTrue(n, shown(n, "mincha", friday).any { it.startsWith("תתקבל צלותהון") })
    }

    @Test fun everyFriday() {
        var d = LocalDate.of(2026, 1, 2)
        repeat(1500) { assertTrue("$d", flags("sfard", d).has("skip_tachanun_mincha")); d = d.plusDays(7) }
    }

    /** מנחה before a day with no תחנון has none either, in every rite; the day itself is as it was in שחרית. */
    @Test fun noTachanunInMinchaBeforeADayWithNone() {
        val eves = mapOf("ראש חודש" to LocalDate.of(2027, 3, 8), "תשעה באב" to LocalDate.of(2027, 8, 11), "טו באב" to LocalDate.of(2027, 8, 17),
            "לג בעומר" to LocalDate.of(2027, 5, 24), "פסח שני" to LocalDate.of(2027, 5, 20))
        val tachanun = Regex("^תחנון|^תחנונים$|נפילת אפי|בבית האבל אין אומרים|^שומר ישראל|ואנחנו לא נדע")
        for (n in rites) for ((name, d) in eves) {
            assertEquals("$n $name", emptyList<String>(), shown(n, "mincha", d).filter { tachanun.containsMatchIn(it) })
            assertTrue("$n $name", shown(n, "shacharit", d).any { tachanun.containsMatchIn(it) })
        }
        // every such day of the calendar, but for ערב יום כיפור and תענית אסתר
        var d = LocalDate.of(2026, 1, 1)
        repeat(9000) {
            val f = flags("sfard", d); val next = flags("sfard", d.plusDays(1))
            if (!f.has("shabbat")) {
                val none = next.has("skip_tachanun") && !next.has("erev_yom_kippur") && !next.has("fast_esther")
                assertEquals("$d", f.has("skip_tachanun") || f.has("day_friday") || none, f.has("skip_tachanun_mincha"))
            }
            d = d.plusDays(1)
        }
    }

    /** The very end of ערבית of מוצאי שבת, after הבדלה and what is said in some days; not on another night. */
    @Test fun vayitenLechaIsLast() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard")) {
            for (sunday in listOf(LocalDate.of(2026, 12, 27), LocalDate.of(2027, 5, 2), LocalDate.of(2027, 9, 12))) {
                val r = services.render(n, "maariv", flags(n, sunday))!!
                assertEquals("$n $sunday", "ויתן לך", Text.plain(r.sections.last()))
                assertEquals("$n $sunday", 1, r.sections.count { Text.plain(it) == "ויתן לך" })
                assertTrue(n, r.sections.map { Text.plain(it) }.let { it.indexOf("עלינו לשבח") in 0 until it.indexOf("הבדלה") })
            }
            assertFalse(shown(n, "maariv", LocalDate.of(2026, 12, 28)).any { it.startsWith("ויתן לך") })
        }
    }

    /** בורא מאורי האש is in הבדלה at the end of ערבית; on תשעה באב of מוצאי שבת once, before איכה, and on another night of it not at all. */
    @Test fun theBlessingOnFire() {
        fun fires(n: String, d: LocalDate) = shown(n, "maariv", d).withIndex().filter { "בורא מאורי האש" in it.value }.map { it.index }
        for (n in rites - Rites.BALADI) {
            val s = shown(n, "maariv", LocalDate.of(2026, 12, 27))
            val at = fires(n, LocalDate.of(2026, 12, 27)).single()
            assertTrue(n, at > s.indexOf("הבדלה") && s.drop(at + 1).any { "המבדיל בין קדש לחול" in it })
            assertEquals(n, emptyList<Int>(), fires(n, LocalDate.of(2026, 12, 28)))
            assertEquals(n, emptyList<Int>(), fires(n, LocalDate.of(2027, 8, 12)))
            val av = LocalDate.of(2029, 7, 22)
            assertTrue(n, fires(n, av).single() < shown(n, "maariv", av).indexOf("מגילת איכה"))
        }
    }

    /** In מוסף of ראש חודש of a leap year, in the עמידה and in the חזרה: אשכנז and ספרד until ניסן, עדות המזרח until אלול. */
    @Test fun forLeapYears() {
        fun times(n: String, d: LocalDate) = shown(n, "shacharit", d).count { "ולכפרת פשע" in it }
        for (n in rites - Rites.BALADI) {
            for (d in listOf(LocalDate.of(2026, 10, 11), LocalDate.of(2026, 10, 12), LocalDate.of(2026, 12, 10), LocalDate.of(2027, 2, 8), LocalDate.of(2027, 3, 10), LocalDate.of(2027, 4, 8))) {
                assertTrue("$d", flags(n, d).has("rosh_chodesh")); assertEquals("$n $d", 2, times(n, d))
            }
            val iyar = LocalDate.of(2027, 5, 7); assertTrue(flags(n, iyar).has("rosh_chodesh"))
            assertEquals(n, if (n == "edot_mizrach") 2 else 0, times(n, iyar))
            // 5788 is not a leap year
            val plain = LocalDate.of(2027, 11, 30); assertTrue(flags(n, plain).has("rosh_chodesh")); assertEquals(n, 0, times(n, plain))
        }
    }

    /** The whole of תחנון in מנחה of a plain weekday, under a title of its own, and the קדיש after it; also where אבינו מלכנו is said. */
    @Test fun tachanunInMinchaOfAWeekday() {
        fun part(n: String, d: LocalDate): List<String> {
            val r = services.render(n, "mincha", flags(n, d))!!
            val title = if (n == Rites.BALADI) "תחנונים" else "תחנון"
            val k = r.sections.indexOfFirst { Text.plain(it) == title }
            assertTrue("$n $d", k >= 0)
            val end = (k + 1 until r.nav.size).first { Text.plain(r.sections[it]) !in listOf("נפילת אפים", "אבינו מלכנו", "קדיש תתקבל") }
            return r.words().subList(r.nav[k], r.nav[end])
        }
        // a Sunday to a Thursday, a fast day and one of עשרת ימי תשובה
        val days = (10..14).map { LocalDate.of(2027, 1, it) } + LocalDate.of(2026, 12, 20) + LocalDate.of(2026, 9, 15)
        for (d in days) {
            for (n in listOf("ashkenaz", "sfard")) part(n, d).joinToString("\n").let { s ->
                for (x in listOf("ויאמר דוד אל גד", "רחום וחנון חטאתי", "אל באפך תוכיחני", "שומר ישראל שמר", "ואנחנו לא נדע", "יתגדל ויתקדש", "תתקבל צלותהון")) assertTrue("$n $d $x", x in s) }
            part("edot_mizrach", d).joinToString("\n").let { s ->
                for (x in listOf("אשמנו בגדנו", "אל ארך אפים", "רחום וחנון חטאנו", "לדוד אליך יהוה נפשי", "ואנחנו לא נדע", "יתגדל ויתקדש")) assertTrue("$d $x", x in s) }
            part(Rites.BALADI, d).joinToString("\n").let { s ->
                for (x in listOf("לפניך אני כורע", "ואנחנו לא נדע", "יתגדל ויתקדש", "תתקבל צלותכון")) assertTrue("$d $x", x in s) }
        }
        // in אשכנז it is after אבינו מלכנו, as in שחרית
        val fast = services.render("ashkenaz", "mincha", flags("ashkenaz", LocalDate.of(2026, 12, 20)))!!
        val names = fast.sections.map { Text.plain(it) }
        assertEquals(names.indexOf("אבינו מלכנו") + 1, names.indexOf("תחנון"))
        assertTrue(fast.words().subList(fast.nav[names.indexOf("אבינו מלכנו")], fast.nav[names.indexOf("תחנון")]).none { it.startsWith("נפילת") })
    }

    /** No title is alone: every one has words, an instruction, a note or another title under it. On a day with no תחנון there is no title of it. */
    @Test fun noTitleIsAlone() {
        for (n in rites) for (minyan in listOf(true, false)) for (svc in listOf("shacharit", "mincha", "maariv")) {
            // titles of a whole part, that have others in it
            var d = LocalDate.of(2026, 9, 12)
            repeat(400) {
                val f = flags(n, d, minyan)
                val r = services.render(n, svc, f)
                if (r != null) {
                    val names = r.sections.map { Text.plain(it) }
                    for (k in names.indices) if (r.nav.getOrNull(k + 1) == r.nav[k] + 1) assertTrue("$n $svc $d ${names[k]}", names[k] in PARTS)
                    if (svc == "mincha" && services.route(svc, f) == "weekday")
                        assertEquals("$n $d", !f.has("skip_tachanun_mincha"), names.any { it.startsWith("תחנון") || it == "תחנונים" })
                }
                d = d.plusDays(1)
            }
        }
    }
    private val PARTS = setOf("השלמת שחרית", "קרבנות", "תחנונים", "תחנון לשני וחמישי", "קינות לליל תשעה באב", "קריאת שמע וברכותיה", "תוספת בליל ראש חודש", "סדר הושענות",
        "סדר השכמת הבוקר", "תפילת שחרית לימי החול", "השכמת הבוקר", "זמירות", "סדר היום", "סדר התיקון", "שיר של יום")

    /** אל מלך נאמן is only for one who prays alone; שמע itself is always there. */
    @Test fun oneWhoPraysAlone() {
        for (n in listOf("ashkenaz", Rites.HAGRA, "sfard")) for (svc in listOf("shacharit", "maariv")) for (d in listOf(LocalDate.of(2027, 1, 13), LocalDate.of(2027, 1, 16), LocalDate.of(2027, 4, 22))) {
            fun faithful(minyan: Boolean) = shown(n, svc, d, minyan).count { Regex("^(יחיד אומר )?אל מלך נאמן$").matches(it) }
            assertEquals("$n $svc $d", 0, faithful(true)); assertEquals("$n $svc $d", 1, faithful(false))
            for (minyan in listOf(true, false)) {
                val s = shown(n, svc, d, minyan)
                assertTrue("$n $svc $d", s.any { it.startsWith("שמע ישראל") || it.endsWith("שמע ישראל") })
                if (minyan) assertFalse("$n $svc $d", s.any { "יחיד אומר" in it && it.length < 40 })
            }
        }
    }

    /** As the user wrote them; the chapter is small, under the name. */
    @Test fun theTitlesOfKabbalatShabbat() {
        val r = services.renderSegs(lib.segs("extras/kabbalat_shabbat/ashkenaz")!!, flags("ashkenaz", LocalDate.of(2026, 12, 26)), null)
        assertEquals(listOf("ידיד נפש", "לכו נרננה", "שירו לה' שיר חדש", "ה' מלך תגל הארץ", "מזמור שירו לה' שיר חדש", "ה' מלך ירגזו עמים",
            "מזמור לדוד", "אנא בכח", "לכה דודי", "מזמור שיר ליום השבת", "ה' מלך גאות לבש", "קדיש", "במה מדליקין", "קדיש דרבנן"), r.sections)
        assertEquals(listOf(null, "פרק צה", "פרק צו", "פרק צז", "פרק צח", "פרק צט", "פרק כט", null, null, "פרק צב", "פרק צג", null, null, null), r.subs)
        // each is over its own psalm
        val s = r.words()
        for ((title, first) in listOf("לכו נרננה" to "לכו נרננה", "מזמור לדוד" to "מזמור לדוד הבו", "ה מלך גאות לבש" to "יהוה מלך גאות", "ה מלך תגל" to "יהוה מלך תגל",
            "ה מלך ירגזו" to "יהוה מלך ירגזו", "שירו לה שיר" to "שירו ליהוה שיר חדש", "מזמור שירו לה" to "מזמור שירו ליהוה", "מזמור שיר ליום" to "מזמור שיר ליום השבת טוב"))
            assertTrue(title, s.withIndex().any { (i, x) -> r.items[i].type == Item.HEADER && x.startsWith(title) && s.drop(i + 1).take(2).any { it.replace(Regex(" +"), " ").startsWith(first) } })
        // the Name in a title stays as it was written, and in the psalm it is as in the settings
        val shown = il.hegyonlibi.Catalog.withName(Passages.arrange(r, true), "yy")
        assertTrue("ה' מלך תגל הארץ" in shown.sections)
        assertEquals("פרק צז", shown.subs[3])
        assertTrue(shown.items.none { it.type != Item.HEADER && "יהוה" in Text.plain(it.text) })
    }

    @Test fun arvitOfAshkenazBeginsWithBarchu() {
        val night = LocalDate.of(2026, 12, 26)
        val s = shown("ashkenaz", "maariv", night)
        assertEquals("ברכו", s.first())
        assertFalse(s.any { it.startsWith("לכה דודי") || it.startsWith("ידיד נפש") || it.startsWith("תהילים צה") })
        for (x in listOf("המעריב ערבים", "שמע", "ושמרו", "ויכולו", "עלינו לשבח")) assertTrue(x, s.any { it.startsWith(x) })
        // the other rites are as they were
        for (n in rites - "ashkenaz" - Rites.HAGRA) assertTrue(n, shown(n, "maariv", night).any { "לכה דודי" in it })
    }

    @Test fun thePageOfKabbalatShabbat() {
        val f = flags("ashkenaz", LocalDate.of(2026, 12, 26))
        val stanzas = listOf("שמור וזכור", "לקראת שבת", "מקדש מלך", "התנערי", "התעוררי", "ולא תכלמי", "והיו למשסה", "ימין ושמאל", "אי בשלום")
        assertEquals("not in this rite", null, lib.segs("extras/kabbalat_shabbat/${Rites.HAGRA}"))
        for (n in rites - Rites.HAGRA) {
            val s = services.renderSegs(lib.segs("extras/kabbalat_shabbat/$n")!!, f, null).words().joinToString(" \n")
            var at = 0
            for (x in stanzas) { at = s.indexOf(x, at); assertTrue("$n: $x", at >= 0) }
            assertTrue(n, "נרננה" in s && (n == Rites.BALADI || "שיר ליום השבת" in s))
        }
        val s = services.renderSegs(lib.segs("extras/kabbalat_shabbat/ashkenaz")!!, f, null).words()
        assertTrue(s.any { it.startsWith("אנא בכח") && it.endsWith("לעולם ועד") })
        // without a minyan there is no קדיש, as in the prayers
        val alone = services.renderSegs(lib.segs("extras/kabbalat_shabbat/ashkenaz")!!, flags("ashkenaz", LocalDate.of(2026, 12, 26), false), null).words()
        assertFalse(alone.any { it.startsWith("יתגדל ויתקדש") })
        assertTrue(alone.any { it.startsWith("במה מדליקין") })
    }

    @Test fun theKinotAreSections() {
        val r = Extras(src, lib).render("kinot_tisha_beav", "ashkenaz", flags("ashkenaz", LocalDate.of(2027, 8, 12)))!!
        assertEquals(listOf("קינות לליל תשעה באב", "קינה א", "קינה ג", "קינה ד", "קינה ה"), r.sections.map { Text.plain(DivineName.apply(it, "yy")) })
        // on a Saturday night there is one more
        val sunday = Extras(src, lib).render("kinot_tisha_beav", "ashkenaz", flags("ashkenaz", LocalDate.of(2029, 7, 22)))!!
        assertEquals(6, sunday.sections.size)
        for (n in listOf("ashkenaz", "sfard")) assertEquals(n, listOf("א", "ג", "ד", "ה"),
            services.render(n, "maariv", flags(n, LocalDate.of(2027, 8, 12)))!!.sections.map { Text.plain(it) }.filter { it.startsWith("קינה ") }.map { it.removePrefix("קינה ") })
    }

    /** On its place between מנחה and ערבית, also for an order that was saved before there was such a row. */
    @Test fun theRow() {
        fun next(o: List<String>) = o.indexOf("x:kabbalat_shabbat").let { listOf(o[it - 1], o[it + 1]) }
        assertEquals(listOf("mincha", "maariv"), next(HomeOrder.of("")))
        assertEquals(listOf("mincha", "maariv"), next(HomeOrder.of("page:tehillim,shacharit,mincha,maariv,omer")))
        assertEquals(setOf("x:kabbalat_shabbat"), HomeOrder.hidden("x:kabbalat_shabbat"))
    }
}
