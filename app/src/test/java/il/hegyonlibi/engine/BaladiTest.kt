package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Yemenite rite (בלדי): what is said on each day, and that what its source lacks is said to be missing. */
class BaladiTest {
    private val n = Rites.BALADI
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 20)
    private val services = Services(lib)
    private val extras = Extras(src, lib)
    private val table = FlagTable(File(data, "flags.bin").inputStream())

    private fun flags(y: Int, m: Int, d: Int, minyan: Boolean = true) =
        table.flagsFor(LocalDate.of(y, m, d), Profile(n, false, true, minyan, "fourteenth"))!!

    /** Everything on the screen, without vowels, an item a line. */
    private fun shown(service: String, f: DayFlags) =
        services.render(n, service, f)!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }

    private fun check(s: String, vararg yes: String, no: List<String> = emptyList()) {
        for (x in yes) assertTrue("missing: $x", Text.plain(x) in s)
        for (x in no) assertFalse("not today: $x", Text.plain(x) in s)
    }

    private val ayt = listOf("זכרנו לחיים", "מי כמוך אב הרחמן", "המלך הקדוש", "המלך המשפט", "ובספר חיים")

    /** A Wednesday in the winter, with nothing added. */
    @Test fun aPlainDay() {
        val f = flags(2026, 12, 23)
        for (s in listOf("shacharit", "mincha", "maariv")) check(shown(s, f), "משיב הרוח מוריד הגשם", "ותן טל ומטר", "האל הקדוש",
            "מלך אוהב צדקה ומשפט", "תשכן בתוך ירושלים", no = ayt + listOf("מוריד הטל", "יעלה ויבוא", "על הנסים", "עננו יי", "רחם יי אלהינו עלינו"))
        check(shown("shacharit", f), "תחנונים", "שיר של יום", "אל נקמות יי", "קדוש קדוש קדוש", "יתגדל ויתקדש", "ברכו את יי המברך",
            no = listOf("כאן אומרים הלל", "תפילת מוסף", "קריאת התורה", "תחינה לשני", "אבינו מלכנו חטאנו", "מזמור לאסף", "למועדים"))
        check(shown("maariv", f), no = listOf("ואתה הבדלת", "שער הרחמים", "ספירת העומר"))
    }

    @Test fun mondayAndThursday() {
        // 28 and 31 December 2026
        check(shown("shacharit", flags(2026, 12, 28)), "תחינה לשני", "יי איה חסדיך", "והוא רחום", "קריאת התורה", "אל ארך אפים", "ויהי בנסע הארן", "אשר בחר בנו מכל העמים",
            "שובה למעונך", no = listOf("תחינה לחמישי", "הטקסט חסר במקור", "יהי יי אלהינו עמנו", "תפילת מוסף"))
        check(shown("shacharit", flags(2026, 12, 31)), "תחינה לחמישי", "יי שארית פליטת אריאל", no = listOf("תחינה לשני"))
    }

    @Test fun additionsOfTheDay() {
        // ראש חודש שבט (a Shabbat) is no weekday; ראש חודש אדר א': 7 and 8 February 2027
        val rc = flags(2027, 2, 8)
        check(shown("shacharit", rc), "יעלה ויבוא", "ביום ראש החדש הזה", "קריאת ההלל בדילוג", "תפילת מוסף לראש חודש", "כתר יתנו לך", "ראשי חדשים לעמך",
            "לראש חודש", "יהי יי אלהינו עמנו", no = listOf("חג המצות", "חג הסכות", "תחנונים", "ואנחנו לא נדע", "חסר במקור", "לגמור את ההלל", "לולב", "אתה בחרתנו", "מתתיה", "לא לנו יי", "אל ארך אפים"))
        inOrder(shown("shacharit", rc), "קריאת ההלל בדילוג", "תתקבל צלותכון", "הוצאת ספר תורה", "קריאת התורה", "הכנסת ספר תורה", "סדר היום", "שיר של יום",
            "תפילת מוסף לראש חודש", "תתקבל צלותכון", "פטום הקטורת")
        check(shown("maariv", rc), "שער הרחמים", "ברכי נפשי", "ביום ראש החדש הזה")
        // חול המועד
        check(shown("mincha", flags(2027, 4, 25)), "ביום מועד חג המצות הזה", "מוריד הטל", no = listOf("חג הסכות", "ראש החדש"))
        check(shown("mincha", flags(2027, 10, 19)), "ביום מועד חג הסכות הזה", "מוריד הטל", no = listOf("חג המצות"))
        // the הלל and the מוסף of חול המועד: all of the הלל with the לולב in סוכות, and a part of it in פסח
        val sukkot = shown("shacharit", flags(2027, 10, 19))
        check(sukkot, "על נטילת לולב", "לגמור את ההלל", "מנענעים הלולב", "לא לנו יי", "יהללוך יי אלהינו", "תפילת מוסף לחול המועד סוכות", "אתה בחרתנו", "זמן שמחתנו",
            "מוריד הטל", no = listOf("בדילוג", "זמן חרותנו", "ראשי חדשים", "תפילת מוסף לראש", "תפילת מוסף לחול המועד פסח", "חסר במקור"))
        inOrder(sukkot, "על נטילת לולב", "לגמור את ההלל", "חצי קדיש", "הוצאת ספר תורה", "סדר היום", "חצי קדיש", "תפילת מוסף", "קדיש תתקבל")
        check(shown("shacharit", flags(2027, 4, 25)), "קריאת ההלל בדילוג", "תפילת מוסף לחול המועד פסח", "אתה בחרתנו", "זמן חרותנו",
            no = listOf("לולב", "זמן שמחתנו", "מועד חג הסכות", "לגמור את ההלל", "ראשי חדשים", "חסר במקור"))
        // ראש חודש טבת, 31 December 2027, in חנוכה: על הנסים also in מוסף
        val tevet = shown("shacharit", flags(2027, 12, 31))
        check(tevet, "לגמור את ההלל", "ראשי חדשים לעמך", no = listOf("לולב", "בדילוג", "חסר במקור"))
        assertEquals(2, Regex("בימי מתתיה").findAll(tevet).count())
        // חנוכה and פורים
        check(shown("shacharit", flags(2027, 12, 28)), "בימי מתתיה", "לחנוכה", "מזמור שיר חנכת הבית", "לגמור את ההלל", no = listOf("מרדכי ואסתר", "תחנונים", "לולב", "תפילת מוסף", "חסר במקור"))
        check(shown("shacharit", flags(2027, 3, 23)), "בימי מרדכי ואסתר", "לתעניות ולפורים", no = listOf("מתתיה", "לתענית אסתר"))
    }

    @Test fun fasts() {
        // תענית אסתר, 22 March 2027 (a Monday)
        val f = flags(2027, 3, 22)
        check(shown("shacharit", f), "בחזרת הש״ץ בתענית ציבור", "העונה בעת צרה", "עננו יי אלהינו ביום צום", "לתענית אסתר", "אילת השחר", "לתעניות ולפורים")
        check(shown("mincha", f), "הכהנים אומרים בלחש", "עננו יי אלהינו")
        check(shown("mincha", flags(2026, 12, 23)), no = listOf("הכהנים אומרים בלחש", "כשאין כהנים"))
        // the night has the words of the source, with its own label
        check(shown("maariv", f), "בתענית ציבור", "עננו יי אלהינו")
        // תשעה באב, 12 August 2027
        val av = flags(2027, 8, 12)
        for (s in listOf("shacharit", "mincha", "maariv")) check(shown(s, av), "רחם יי אלהינו עלינו", "העיר האבלה", no = listOf("תשכן בתוך ירושלים"))
        check(shown("shacharit", av), "בתשעה באב מדלגים על הברכה הבאה")
        check(shown("shacharit", flags(2026, 12, 23)), no = listOf("מדלגים"))
    }

    @Test fun tenDays() {
        // 5 October 2027: ד' בתשרי
        val f = flags(2027, 10, 5)
        for (s in listOf("shacharit", "mincha", "maariv")) check(shown(s, f), *ayt.toTypedArray(), "וכתב לחיים", "ובכן יתקדש",
            no = listOf("ברוך אתה יי האל הקדוש", "מלך אוהב צדקה ומשפט"))
        check(shown("shacharit", f), "אבינו מלכנו חטאנו לפניך", "אבינו מלכנו זכרנו בזכרון טוב")
        check(shown("mincha", f), "אבינו מלכנו חטאנו לפניך")
    }

    /** That each is there, and after the one before it. */
    private fun inOrder(s: String, vararg x: String) {
        var from = 0
        for (k in x) {
            val at = s.indexOf(Text.plain(k), from)
            assertTrue("not in its place: $k", at >= 0)
            from = at + 1
        }
    }

    @Test fun afterShabbat() {
        val s = shown("maariv", flags(2026, 12, 27))
        check(s, "ואתה הבדלת בין קדש לחול", "סדר מוצאי שבת", "ישב בסתר עליון", "ומקבלין דין מדין")
        inOrder(s, "המברך את עמו ישראל בשלום", "נעם אדני אלהינו עלינו", "ישב בסתר", "ואתה קדוש", "למנצח על הגתית")
        check(shown("maariv", flags(2026, 12, 23)), no = listOf("סדר מוצאי שבת", "נעם אדני אלהינו עלינו"))
    }

    @Test fun omer() {
        // the night of 2 May 2027 is of 25 בניסן: ten days
        for (d in 1..49) {
            val page = lib.segs("omer/$n/$d")!!.map { Text.plain(it.text) }
            assertEquals("$d", 1, page.count { it.startsWith("האידנא") })
            assertTrue("$d", page.any { "וצונו על ספירת העמר" in it })
            val weeks = listOf("", "חד שבועא", "תרין שבועי", "תלתא שבועי", "ארבעא שבועי", "חמשא שבועי", "שתא שבועי", "שבעא שבועי שלמי")[d / 7]
            val rest = listOf("", "חד יומא", "תרין יומי", "תלתא יומי", "ארבעא יומי", "חמשא יומי", "שתא יומי")[d % 7]
            val count = page.first { it.startsWith("האידנא") }
            if (d > 6) assertTrue("$d $count", count.substringAfter("דאנון ").let { it.startsWith(weeks) && (if (rest.isEmpty()) it.trim(':', ' ') == weeks else rest in it) })
        }
        val f = flags(2027, 5, 3)
        assertTrue(f.omerDay in 1..49)
        val s = shown("maariv", f)
        val count = lib.segs("omer/$n/${f.omerDay}")!!.map { Text.plain(it.text) }.first { it.startsWith("האידנא") }
        inOrder(s, "המברך את עמו ישראל בשלום", "וצונו על ספירת העמר", count, "הרחמן יחזיר", "למנצח על הגתית")
        services.countOmer = false
        try {
            check(shown("maariv", f), "כאן סופרים את העומר", no = listOf(count))
        } finally {
            services.countOmer = true
        }
    }

    @Test fun withoutTen() {
        for (day in listOf(flags(2026, 12, 23, false), flags(2027, 3, 22, false), flags(2026, 12, 28, false))) for (s in listOf("shacharit", "mincha", "maariv")) {
            val t = shown(s, day)
            check(t, "נאמר", no = listOf("יתגדל ויתקדש", "ברכו את יי המברך", "נקדישך ונעריצך", "ברוך אל ההודאות", "הכהנים אומרים בלחש", "העונה בעת צרה",
                "עליכון ועלנא", "ויענו הקהל והוא עמהם"))
        }
        val rc = shown("shacharit", flags(2027, 2, 8, false))
        check(rc, "תפילת מוסף לראש חודש", "ראשי חדשים לעמך", "קריאת ההלל בדילוג", no = listOf("כתר יתנו לך", "ברוך אל ההודאות", "וזאת התורה אשר שם משה לפני בני ישראל", "ואחר הקריאה מברך", "יתגדל ויתקדש", "והכהנים מברכים"))
        // what is said alone stays
        check(shown("shacharit", flags(2027, 3, 22, false)), "עננו יי אלהינו ביום צום", "ובא לציון גואל", "עשה שלום במרומיו", "מודים אנחנו לך")
    }

    /** On שבת and the festivals: the source's own pages, or a page that says there is none, and never a weekday's prayer. */
    @Test fun whatIsMissingIsSaid() {
        var missing = 0
        var d = LocalDate.of(2026, 12, 20)
        for (k in 0 until 760) {
            val f = table.flagsFor(d, Profile(n, false, k % 2 == 0, k % 3 != 0, "fourteenth"))!!
            val high = f.has("rosh_hashanah") || f.has("yom_kippur")
            for (s in listOf("shacharit", "mincha", "maariv")) {
                val r = services.render(n, s, f)!!
                assertTrue("$d $s", r.items.isNotEmpty())
                val route = if (high) "yomtov" else services.route(s, f)
                val t = r.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
                if (route == "weekday") assertTrue("$d $s", "אתה חונן לאדם דעת" in t)
                else {
                    assertFalse("$d $s: a weekday's prayer", "אתה חונן לאדם דעת" in t)
                    assertTrue("$d $s: nothing said", "חסרה במקור" in t || "עוד לא נמצאת בסידור בנוסח תימן" in t)
                    if (r.items.size < 3) missing++
                }
            }
            d = d.plusDays(1)
        }
        assertTrue("$missing", missing > 100)
        check(shown("maariv", flags(2026, 12, 26)), "לכה דודי", "במה מדליקין", "תפילת ערבית של שבת חסרה", no = listOf("שירו לאל"))
        check(shown("maariv", flags(2027, 1, 9)), "שירו לאל")
    }

    /** What one who knows the rite answered: docs/baladi-questions.md. */
    @Test fun answers() {
        val yaanach = "יענך יי ביום צרה"; val tzitzit = "להתעטף בציצית"; val tefillin = listOf("להניח תפלין", "על מצות תפלין")
        // יענך only on a day with תחנון: a Monday; ראש חודש, חנוכה, פורים, ערב פסח
        check(shown("shacharit", flags(2026, 12, 28)), yaanach, tzitzit, *tefillin.toTypedArray(), "ברכות ציצית ותפילין")
        for (f in listOf(flags(2027, 2, 8), flags(2027, 12, 28), flags(2027, 3, 23), flags(2027, 4, 21)))
            check(shown("shacharit", f), tzitzit, *tefillin.toTypedArray(), "מזמור לתודה", "ובא לציון גואל", no = listOf(yaanach))
        // תשעה באב: neither blessing; חול המועד: ציצית without תפילין
        check(shown("shacharit", flags(2027, 8, 12)), "מזמור לתודה", no = tefillin + listOf(tzitzit, yaanach, "ברכות ציצית ותפילין", "ברכת ציצית"))
        for (f in listOf(flags(2027, 4, 25), flags(2027, 10, 18)))
            check(shown("shacharit", f), "ברכת ציצית", tzitzit, no = tefillin + listOf(yaanach, "ברכות ציצית ותפילין"))
        // the psalm of the day of the week, and then the one of the day
        for ((f, day) in listOf(flags(2026, 12, 20) to "יום ראשון", flags(2027, 3, 22) to "יום שני", flags(2027, 3, 23) to "יום שלישי"))
            inOrder(shown("shacharit", f), "שיר של יום", day, "למועדים", "לתעניות ולפורים")
        // סדר מוצאי שבת: not when a יום טוב comes in the same week; a flag is of the Sunday
        val seder = listOf("סדר מוצאי שבת", "ישב בסתר", "ומקבלין דין מדין")
        for (f in listOf(flags(2027, 1, 17), flags(2027, 10, 17), flags(2026, 9, 27))) check(shown("maariv", f), "ואתה הבדלת", *seder.toTypedArray())
        for (f in listOf(flags(2027, 4, 18), flags(2027, 4, 25), flags(2027, 6, 6), flags(2027, 10, 10)))
            check(shown("maariv", f), "ואתה הבדלת", no = seder)
        check(shown("maariv", flags(2027, 1, 18)), no = seder)
        // misprints of the קינות
        val kinot = extras.render("kinot_tisha_beav", n, flags(2027, 8, 12))!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
        check(kinot, "איך נתמלאה", "ותוגה לעדינה: ולא אשא", "רבי חנינא בן חכינאי", "מעי מעי אוחילה", "ונסו יגון ואנחה",
            no = listOf("נתמלאה א", "לעדינה: א ", "חנינא א ", "א וחילה", "עד ענה", "והנחה"))
    }

    /** ערב פסח is a weekday, in every rite: no יעלה ויבוא, no מוסף and nothing of יום טוב, in the night before it too. */
    @Test fun eveOfPesach() {
        for (x in listOf("ashkenaz", "sfard", "edot_mizrach", n)) {
            val f = table.flagsFor(LocalDate.of(2027, 4, 21), Profile(x, false, true, true, "fourteenth"))!!
            assertEquals("weekday", services.route("shacharit", f))
            assertTrue(f.has("erev_pesach") && f.has("skip_tachanun") && (x == "edot_mizrach" || f.has("skip_mizmor_letodah")))
            for (no in listOf("pesach", "yaaleh_veyavo", "musaf_day", "kriat_hatorah", "half_hallel", "full_hallel")) assertFalse(no, f.has(no))
            for (s in listOf("shacharit", "mincha", "maariv")) {
                val t = services.render(x, s, f)!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
                check(t, "רפאנו", no = listOf("יעלה ויבא", "יעלה ויבוא", "אתה בחרתנו", "תפילת מוסף"))
            }
        }
        // ערב פסח on a Friday and פסח on שבת: סדר מוצאי שבת is said on the מוצאי שבת before
        check(shown("maariv", flags(2029, 3, 25)), "ואתה הבדלת")
    }

    /** A blessing that the source does not have is in another rite, and the first line says so. */
    @Test fun extrasOfAnotherRite() {
        val f = flags(2026, 12, 23)
        for (x in extras.items) {
            val r = extras.render(x.id, n, f)!!
            val own = n in x.nusachim
            val first = Text.plain(r.items[0].lines[0])
            assertEquals(x.id, !own, first.startsWith("נוסח תימן בלדי לא נמצא במקור"))
            assertEquals(x.id, r.sections.size, r.nav.size)
        }
        fun page(id: String) = extras.render(id, n, f)!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
        inOrder(page("brit_milah"), "זה כסא לאליהו", "על המילה", "להכניסו בבריתו", "בוא בברית", "בורא פרי הגפן", "כורת הברית", "ואלהי אבותינו, קים", "דעתיד לחדתא")
        inOrder(page("kinot_tisha_beav"), "למי אבכה", "מה נשתנה הלילה הזה", "אז בבית שביינו", "עורה נא ימינך", "וארץ שפל רומי", "צאתי מירושלים", "נחשבנו כצאן טבחה", "אלה אזכרה", "אללי לי")
        assertEquals("the three other rites are as they were", "ashkenaz", extras.nusachFor(extras.item("vayiten_lecha")!!, "edot_mizrach"))
        fun meal(f: DayFlags) = extras.render("birkat_hamazon", n, f)!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
        check(meal(f), "הזן את העולם כלו", "רצה והחליצנו", no = listOf("מתתיה", "יעלה ויבא", "מרדכי"))
        check(meal(flags(2027, 12, 28)), "מתתיה")
        check(meal(flags(2027, 2, 8)), "יעלה ויבא")
        check(meal(flags(2027, 3, 23)), "על הנסים", "בימי מרדכי ואסתר", no = listOf("מתתיה", "על הנסים של פורים"))
    }

    /** The blessings of the עמידה are each a passage of its own, as in the other rites. */
    @Test fun amidah() {
        val r = Passages.arrange(services.render(n, "mincha", flags(2026, 12, 23, false))!!, true)
        val from = r.items.indexOfFirst { "שפתי תפתח" in Text.plain(it.text) }
        for (b in listOf("אתה חונן", "השיבנו אבינו", "סלח לנו", "ראה בענינו", "רפאנו יי", "תקע בשופר", "השיבה שופטינו", "למשמדים", "על הצדיקים",
            "תשכן בתוך", "את צמח", "שמע קולנו", "רצה יי", "שים שלום")) {
            val x = r.items.drop(from).firstOrNull { Text.plain(it.text).startsWith(b) }
            assertTrue(b, x != null && x.gap == Item.PARAGRAPH)
        }
    }
}
