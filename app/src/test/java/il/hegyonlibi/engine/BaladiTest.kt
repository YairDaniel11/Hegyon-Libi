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
        check(shown("shacharit", flags(2026, 12, 28)), "תחינה לשני", "יי איה חסדיך", "והוא רחום", "קריאת התורה", "הטקסט חסר במקור", no = listOf("תחינה לחמישי"))
        check(shown("shacharit", flags(2026, 12, 31)), "תחינה לחמישי", "יי שארית פליטת אריאל", no = listOf("תחינה לשני"))
    }

    @Test fun additionsOfTheDay() {
        // ראש חודש שבט (a Shabbat) is no weekday; ראש חודש אדר א': 7 and 8 February 2027
        val rc = flags(2027, 2, 8)
        check(shown("shacharit", rc), "יעלה ויבוא", "ביום ראש החדש הזה", "כאן אומרים הלל", "תפילת מוסף חסרה", "לראש חודש",
            no = listOf("חג המצות", "חג הסכות", "תחנונים", "ואנחנו לא נדע"))
        check(shown("maariv", rc), "שער הרחמים", "ברכי נפשי", "ביום ראש החדש הזה")
        // חול המועד
        check(shown("mincha", flags(2027, 4, 25)), "ביום מועד חג המצות הזה", "מוריד הטל", no = listOf("חג הסכות", "ראש החדש"))
        check(shown("mincha", flags(2027, 10, 19)), "ביום מועד חג הסכות הזה", "מוריד הטל", no = listOf("חג המצות"))
        // חנוכה and פורים
        check(shown("shacharit", flags(2027, 12, 28)), "בימי מתתיה", "לחנוכה", "מזמור שיר חנכת הבית", no = listOf("מרדכי ואסתר", "תחנונים"))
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

    @Test fun afterShabbat() = check(shown("maariv", flags(2026, 12, 27)), "ואתה הבדלת בין קדש לחול")

    @Test fun withoutTen() {
        for (day in listOf(flags(2026, 12, 23, false), flags(2027, 3, 22, false), flags(2026, 12, 28, false))) for (s in listOf("shacharit", "mincha", "maariv")) {
            val t = shown(s, day)
            check(t, "נאמר", no = listOf("יתגדל ויתקדש", "ברכו את יי המברך", "נקדישך ונעריצך", "ברוך אל ההודאות", "הכהנים אומרים בלחש", "העונה בעת צרה",
                "עליכון ועלנא", "ויענו הקהל והוא עמהם"))
        }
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
        assertEquals("the three other rites are as they were", "ashkenaz", extras.nusachFor(extras.item("vayiten_lecha")!!, "edot_mizrach"))
        fun meal(f: DayFlags) = extras.render("birkat_hamazon", n, f)!!.items.joinToString("\n") { Text.plain(it.lines.joinToString(" ")) }
        check(meal(f), "הזן את העולם כלו", "רצה והחליצנו", no = listOf("מתתיה", "יעלה ויבא", "פורים"))
        check(meal(flags(2027, 12, 28)), "מתתיה")
        check(meal(flags(2027, 2, 8)), "יעלה ויבא")
        check(meal(flags(2027, 3, 23)), "על הנסים של פורים", no = listOf("מתתיה"))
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
