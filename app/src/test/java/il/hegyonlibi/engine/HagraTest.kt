package il.hegyonlibi.engine

import il.hegyonlibi.util.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * נוסח הגר"א beside אשכנז, that it is based on. The numbers are those of the list of the 54 changes, as in
 * tools/data/hagra.js. What goes out is looked for in אשכנז of the same day too, so that a word that was
 * mistyped here does not pass for one that is not said.
 */
class HagraTest {
    private val h = Rites.HAGRA
    private val a = "ashkenaz"
    private val data = File("build/siddur/data")
    private val src = DataSource { p -> File(data, p).takeIf { it.exists() }?.inputStream() }
    private val lib = Library(src, keep = 30)
    private val services = Services(lib)
    private val extras = Extras(src, lib)
    private val table = FlagTable(File(data, "flags.bin").inputStream())

    private fun flags(n: String, d: LocalDate, minyan: Boolean = true, israel: Boolean = true) =
        table.flagsFor(d, Profile(n, false, israel, minyan, "fourteenth"))!!
    private fun day(m: Int, d: Int, y: Int = 2027) = LocalDate.of(y, m, d)

    private val seen = HashMap<String, Pair<String, String>>()
    /** Everything on the screen with its vowels, and without them: an item a line. */
    private fun both(n: String, svc: String, d: LocalDate, minyan: Boolean = true, israel: Boolean = true) = seen.getOrPut("$n $svc $d $minyan $israel") {
        val items = services.render(n, svc, flags(n, d, minyan, israel))!!.items.map { it.lines.joinToString(" ").replace(TAG, "") }
        nfd(items.joinToString("\n")) to items.joinToString("\n") { Text.plain(it) }
    }
    private fun raw(n: String, svc: String, d: LocalDate) = both(n, svc, d).first
    private fun words(n: String, svc: String, d: LocalDate, minyan: Boolean = true, israel: Boolean = true) = both(n, svc, d, minyan, israel).second

    private fun gone(svc: String, d: LocalDate, vararg w: String, israel: Boolean = true) = w.forEach {
        val x = Text.plain(it)
        assertTrue("in אשכנז, $svc $d: $it", x in words(a, svc, d, israel = israel))
        assertFalse("still there, $svc $d: $it", x in words(h, svc, d, israel = israel))
    }
    private fun new(svc: String, d: LocalDate, vararg w: String) = w.forEach {
        val x = Text.plain(it)
        assertFalse("in אשכנז too, $svc $d: $it", x in words(a, svc, d))
        assertTrue("missing, $svc $d: $it", x in words(h, svc, d))
    }
    private fun stays(svc: String, d: LocalDate, vararg w: String) = w.forEach {
        for (n in listOf(a, h)) assertTrue("$n $svc $d: $it", Text.plain(it) in words(n, svc, d))
    }
    private fun not(svc: String, d: LocalDate, vararg w: String) = w.forEach { assertFalse("$svc $d: $it", Text.plain(it) in words(h, svc, d)) }
    private fun order(svc: String, d: LocalDate, vararg w: String) {
        var at = -1
        for (x in w) { val i = words(h, svc, d).indexOf(Text.plain(x), at + 1); assertTrue("$svc $d, in its order: $x", i > at); at = i }
    }
    private fun count(n: String, svc: String, d: LocalDate, w: String) = Regex(Regex.escape(Text.plain(w))).findAll(words(n, svc, d)).count()

    private val wed = day(12, 23, 2026)
    private val monday = day(12, 28, 2026)
    private val tevet10 = day(12, 20, 2026)      // a Sunday
    private val summer = day(6, 16)
    private val ayt = day(9, 14, 2026)
    private val roshChodesh = day(2, 8)
    private val chanuka = day(12, 8, 2026)
    private val purim = day(3, 23)
    private val av9 = day(8, 12)
    private val elul = day(9, 7)
    private val omer = day(5, 5)
    private val shabbat = day(1, 16)
    private val shabbatSummer = day(6, 19)
    private val shabbatRc = day(1, 9)
    private val shabbatPesach = day(4, 24)
    private val shabbatOmer = day(5, 1)
    private val pesach7 = day(4, 28)
    private val daily = listOf("shacharit", "mincha", "maariv")
    private val mornings = listOf(wed, shabbat, pesach7)

    @Test fun theDaysAreWhatTheyAreCalled() {
        fun has(d: LocalDate, vararg x: String) = x.forEach { assertTrue("$d $it", flags(h, d).has(it)) }
        has(monday, "monday_thursday"); has(tevet10, "fast_10_tevet", "day_sunday"); has(summer, "day_wednesday"); has(ayt, "aseret_yemei_teshuva")
        has(roshChodesh, "rosh_chodesh"); has(chanuka, "chanukah"); has(purim, "purim"); has(av9, "tisha_beav"); has(elul, "ladavid_season")
        has(omer, "omer_period"); has(shabbat, "shabbat"); has(shabbatRc, "shabbat", "rosh_chodesh"); has(shabbatPesach, "shabbat", "chol_hamoed_pesach")
        has(pesach7, "pesach", "half_hallel"); has(shabbatOmer, "omer_period", "shabbat")
        assertEquals("yomtov", services.route("shacharit", flags(h, pesach7)))
    }

    @Test fun beforeThePrayer() {
        assertEquals("1", 2, count(h, "shacharit", wed, "להתעטף בציצית")); assertEquals(1, count(a, "shacharit", wed, "להתעטף בציצית"))
        for (d in mornings) {
            gone("shacharit", d, "על מצות ציצית", "לשם יחוד", "יגדל אלהים חי", "אביי הוה מסדר", "אנא בכח")   // 1, 2, 5, 14
            new("shacharit", d, "והפשיט את העלה ונתח אתה לנתחיה", "אשה ריח ניחוח")                                             // 12
            gone("shacharit", d, "ורחצו אהרן ובניו", "והרים את הדשן", "תנו רבנן", "דליתני", "מלכותה קאם")   // 10, 13, 15, 17
            order("shacharit", d, if (d == wed) "וצונו לעסק בדברי תורה" else "לעסק בדברי תורה", "קרבני לחמי", "ושחט אתו", "והפשיט", "ויאמר", "סמים", "לדרתיכם")          // 11 - 13
        }
        gone("shacharit", wed, "יש אומרים שמברכים רק ברכה אחת", "זכרנו בזכרון טוב לפניך", "כמו שכבש אברהם")                                 // 3, 7
        new("shacharit", wed, "רק אם סח ביניהן")
        order("shacharit", wed, "להניח תפלין", "רק אם סח ביניהן", "על מצות תפלין")
        stays("shacharit", wed, "ומחכמתך אל עליון", "ויהי אחר הדברים האלה")                                                                   // 4, 7
        assertFalse("4", Regex("יש אומרים:?\nומחכמתך").containsMatchIn(words(h, "shacharit", wed)))
        assertTrue(Regex("יש אומרים:?\nומחכמתך").containsMatchIn(words(a, "shacharit", wed)))
    }

    /** 6: only on תשעה באב. 8, 9: שמע ישראל אתה הוא, המקדש שמו ברבים. */
    @Test fun theMorningBlessings() {
        new("shacharit", av9, "אחרי צאת הצום ולבישת הנעליים")
        not("shacharit", wed, "אחרי צאת הצום ולבישת הנעליים")
        for (d in listOf(wed, av9)) assertEquals("$d", if (d == wed) 1 else 0, count(h, "shacharit", d, "שעשה לי כל צרכי"))
        for (d in mornings) {
            assertTrue("$d", Regex("שמע ישראל\\S*\nאתה הוא").containsMatchIn(words(h, "shacharit", d)))
            // after the list: a space between them
            val shown = Passages.arrange(services.render(h, "shacharit", flags(h, d))!!, false).items
            val at = shown.indexOfFirst { Text.plain(it.lines.firstOrNull() ?: "").startsWith("אתה הוא עד שלא נברא") }
            assertTrue("$d", at > 0 && shown[at].gap == Item.PARAGRAPH && Text.plain(shown[at - 1].text) == "שמע ישראל")
            // after the list: not said
            gone("shacharit", d, "להקריב קרבן התמיד במועדו"); not("shacharit", d, "הריני מזמן את פי")
            assertFalse(Regex("שמע ישראל\\S*\nאתה הוא").containsMatchIn(words(a, "shacharit", d)))
            assertTrue("$d", Regex("המקדש שמו\\s+ברבים").containsMatchIn(words(h, "shacharit", d)))
            assertFalse("$d", "המקדש את שמו" in words(h, "shacharit", d))
            not("shacharit", d, "אתה הוא יהוה אלהינו בשמים ובארץ", "אתה הוא ה' אלהינו בשמים ובארץ")
        }
    }

    @Test fun pesukeiDezimra() {
        // 16
        val zecher = vowels("זֵ[\u0591-\u05C7]*כֶר"); val segol = vowels("זֶ[\u0591-\u05C7]*כֶר")
        for (d in mornings + listOf(purim, roshChodesh)) for (s in daily) {
            assertFalse("$s $d", zecher.containsMatchIn(raw(h, s, d)))
            val n = zecher.findAll(raw(a, s, d)).count()
            assertTrue("$s $d", segol.findAll(raw(h, s, d)).count() >= if (n > 0) 1 else 0)
        }
        assertTrue(zecher.containsMatchIn(raw(a, "shacharit", wed)))
        gone("shacharit", ayt, "ממעמקים קראתיך")   // 18
        not("shacharit", wed, "ממעמקים קראתיך"); not("shacharit", day(9, 19, 2026), "ממעמקים קראתיך")
        // what stands under the same title stays
        order("shacharit", ayt, "ישתבח שמך", "חצי קדיש", "יתגדל ויתקדש", "ברכו את")
        gone("shacharit", shabbat, "מאלף אלפי אלפים"); new("shacharit", shabbat, "מאלף אלף אלפי אלפים")   // 19
        not("shacharit", wed, "מאלף אלף")
    }

    @Test fun theAmidah() {
        val every = daily.flatMap { s -> listOf(wed, summer, shabbat, shabbatSummer, roshChodesh, pesach7).map { s to it } }
        for ((s, d) in every) {
            val r = raw(h, s, d)
            // 21, 24, 26, 27
            assertFalse("$s $d", vowels("מְחַיֵּ?ה הַמֵּתִים:").containsMatchIn(r))
            assertTrue("$s $d", nfd("מְחַיֶּה הַמֵּתִים") in r || nfd("מְחַיֶּה הַמֵתִים") in r)
            assertTrue("$s $d", "אתה הוא. לדור ודור" in marks(r))
            assertFalse("$s $d", "אתה הוא לדור ודור" in marks(r))
            assertFalse("$s $d", vowels("וְכֹל הַחַיִּים|וְכל הַחַיִּים").containsMatchIn(r))
            assertTrue("$s $d", nfd("וְכָל הַחַיִּים") in r)
            // 23
            assertTrue("$s $d", Regex("ואשי ישראל, ותפלתם( מהרה)? באהבה").containsMatchIn(marks(r)))
            assertTrue("$s $d", count(h, s, d, "יהיו לרצון אמרי פי") < count(a, s, d, "יהיו לרצון אמרי פי"))
            assertTrue("$s $d", count(h, s, d, "יהיו לרצון אמרי פי") >= 1)
        }
        // 20: in the summer only
        for (s in daily) for (d in listOf(summer, omer)) {
            assertTrue("$s $d", "משיב הרוח ומוריד הטל" in words(h, s, d))
            assertFalse("$s $d", "משיב הרוח ומוריד הגשם" in words(h, s, d))
            assertFalse("$s $d", "משיב הרוח ומוריד הטל" in words(a, s, d))
        }
        for (s in daily) assertFalse(s, "ומוריד הטל" in words(h, s, wed))
        // 22
        for (s in daily) { gone(s, wed, "תאבד", "וכל אויבי עמך"); new(s, wed, "יאבדו, וכל אויביך".replace(",", "")) ; not(s, shabbat, "וכל אויביך") }
    }

    /** 20 on שבת: the source shows there the two seasons, each after its word. */
    @Test fun dewOnShabbat() {
        for (s in daily) {
            assertTrue(s, "משיב הרוח ומוריד הטל" in words(h, s, shabbatSummer))
            if (s != "maariv") assertEquals(s, count(h, s, shabbatSummer, "מוריד הגשם"), count(h, s, shabbatSummer, "מוריד הטל"))
        }
    }

    @Test fun purimAndChanuka() {
        for (s in daily) {
            gone(s, purim, "והשבות לו גמולו בראשו"); new(s, purim, "והשבות לו את גמולו על ראשו")   // 25
            not(s, wed, "גמולו"); not(s, purim, "ועשית עמהם נס ופלא")
            stays(s, purim, "בימי מרדכי ואסתר"); stays(s, chanuka, "בימי מתתיהו")
        }
        // 38
        val song = "היום יום"
        gone("shacharit", chanuka, song); gone("shacharit", purim, song); gone("shacharit", roshChodesh, song); stays("shacharit", wed, song)
        stays("shacharit", roshChodesh, "ברכי נפשי את יהוה")
        new("shacharit", purim, "על אילת השחר"); not("shacharit", wed, "על אילת השחר"); not("shacharit", chanuka, "על אילת השחר")
        order("shacharit", chanuka, "עלינו לשבח", "ארוממך יהוה כי דליתני")
        not("shacharit", wed, "ארוממך יהוה כי דליתני"); not("shacharit", purim, "ארוממך יהוה כי דליתני")
        gone("shacharit", shabbatRc, "היום יום שבת"); stays("shacharit", shabbatRc, "ברכי נפשי")
        stays("shacharit", shabbat, "היום יום שבת")
        val both = day(12, 10, 2026)
        assertTrue(flags(h, both).has("rosh_chodesh") && flags(h, both).has("chanukah"))
        not("shacharit", both, "ארוממך יהוה כי דליתני"); stays("shacharit", both, "ברכי נפשי את יהוה")
    }

    /** The words of [r] with their stops, without vowels. */
    private fun marks(r: String) = r.replace(Regex("[\u0591-\u05BD\u05BF-\u05C7]"), "").replace(Regex("\\s+"), " ")

    @Test fun theRepetition() {
        val alone = "אומר לבדו עד"
        for ((s, d) in listOf("shacharit" to wed, "mincha" to wed, "shacharit" to shabbat, "mincha" to shabbat, "shacharit" to roshChodesh)) {
            new(s, d, alone)                                                                     // 28
            val r = raw(h, s, d)
            assertTrue("$s $d", nfd("וּשְׁבָחֶיךָ") in r); assertFalse("$s $d", vowels("וְשִׁבְחֲךָ").containsMatchIn(r))   // 29
            assertTrue("$s $d", Regex("ברוך אתה \\S+ אל ההודאות").containsMatchIn(words(h, s, d)))      // 31
            assertFalse("$s $d", Regex("ברוך אתה \\S+ אל ההודאות").containsMatchIn(words(a, s, d)))
            // without a minyan none of it
            assertFalse("$s $d", alone in words(h, s, d, minyan = false).replace("\"", ""))
        }
        assertEquals("32", 3, count(h, "shacharit", wed, "קהל: כן יהי רצון".replace(":", "")))
        assertEquals("32", 6, count(h, "shacharit", shabbat, "קהל כן יהי רצון"))
        assertEquals("32", 0, count(h, "shacharit", wed, "החזן בלחש כן יהי רצון"))
        // 30
        assertTrue(Regex("לעיני כל חי להיות לכם לאלהים אני ה\\S? אלהיכם").containsMatchIn(words(h, "shacharit", shabbat)))
        assertFalse(Regex("לעיני כל חי להיות לכם לאלהים אני ה\\S? אלהיכם").containsMatchIn(words(a, "shacharit", shabbat)))
    }

    @Test fun tachanun() {
        for (s in listOf("shacharit", "mincha")) {
            gone(s, wed, "ויאמר דוד אל גד", "שומר ישראל, שמר"); stays(s, wed, "רחום וחנון חטאתי לפניך", "ואנחנו לא נדע")   // 33, 34
            stays(s, tevet10, "שומר ישראל, שמר", "ואנחנו לא נדע")
            not(s, chanuka, "רחום וחנון חטאתי", "ואנחנו לא נדע", "שומר ישראל")
        }
        gone("shacharit", monday, "אשמנו", "תבוא לפניך תפלתנו", "ויאמר דוד אל גד", "יהוה אלהי ישראל, שוב מחרון אפך", "שומר ישראל, שמר")
        stays("shacharit", monday, "והוא רחום", "רחום וחנון חטאתי לפניך")
        // 34: on a fast that is not on Monday or Thursday as well, and on one that is
        assertTrue(!flags(h, tevet10).has("monday_thursday"))
        new("shacharit", tevet10, "יהוה אלהי ישראל, שוב מחרון אפך")
        val esther = day(3, 22)
        assertTrue(flags(h, esther).has("fast_esther") && flags(h, esther).has("monday_thursday"))
        not("shacharit", wed, "שוב מחרון אפך")
        // 35
        gone("shacharit", monday, "נוסח פולין"); stays("shacharit", monday, "אל ארך אפים ורב חסד ואמת")
        not("shacharit", wed, "אל ארך אפים ורב חסד")
    }

    @Test fun hallelAndTheTora() {
        fun ins(d: LocalDate) = Regex("והקהל שומע ועונה").containsMatchIn(words(h, "shacharit", d))
        assertTrue("37", ins(roshChodesh)); assertTrue(ins(day(4, 25))); assertTrue(ins(pesach7))
        assertFalse("the whole Hallel", ins(chanuka)); assertFalse(ins(wed)); assertFalse(ins(day(6, 11)))
        stays("shacharit", chanuka, "ארבעה פסוקים אלה אומר החזן"); gone("shacharit", roshChodesh, "ארבעה פסוקים אלה אומר החזן")
        gone("shacharit", shabbat, "לשלוש רגלים ולשמיני עצרת")   // 36
        gone("shacharit", shabbat, "אייר סיון ואב"); new("shacharit", shabbat, "כשמברכים את חודש אב")   // 51
    }

    @Test fun theEnd() {
        for ((s, d) in daily.flatMap { s -> listOf(wed, shabbat).map { s to it } }) {
            // 39
            assertTrue("$s $d", "וכסא כבודו" in words(h, s, d)); assertFalse("$s $d", "ומושב יקרו" in words(h, s, d))
            not(s, d, "אל תירא מפחד", "ונאמר והיה"); stays(s, d, "עלינו לשבח")
        }
        for ((s, d) in listOf("shacharit" to wed, "mincha" to av9)) gone(s, d, "קוה אל יהוה, חזק ויאמץ לבך")   // 40
        gone("shacharit", shabbat, "אין כאלהינו"); stays("shacharit", wed, "פטום הקטרת"); stays("shacharit", shabbat, "פטום הקטרת")
        // 41
        gone("shacharit", elul, "אורי וישעי"); gone("maariv", elul, "אורי וישעי"); not("shacharit", wed, "אורי וישעי")
        gone("maariv", day(9, 11), "אורי וישעי"); gone("shacharit", day(9, 11), "אורי וישעי")
    }

    @Test fun kaddish() {
        for ((s, d) in daily.flatMap { s -> listOf(wed, shabbat, pesach7, roshChodesh).map { s to it } }) {
            val r = raw(h, s, d)
            // 42
            assertTrue("$s $d", nfd("יִתְגַּדֵּל וְיִתְקַדֵּשׁ שְׁמֵהּ") in r); assertFalse("$s $d", vowels("(יִתְגַּדַּל|יִתְקַדַּשׁ)( וְיִתְקַדַּשׁ)? שְׁמֵהּ").containsMatchIn(r))
            assertTrue("$s $d", nfd("כִּרְעוּתֵ") in r); assertFalse("$s $d", vowels("(^|\\s)כִרְעוּתֵ").containsMatchIn(r))
            assertFalse("$s $d", "ויתהלל שמה" in words(h, s, d)); assertTrue("$s $d", "ויתהלל" in words(a, s, d))
            assertFalse("$s $d", Regex("דקדשא[.,] בריך|דקודשא[.,] בריך").containsMatchIn(marks(r)))
            assertFalse("$s $d", "גרסת הגר" in marks(r))
            // 43, 44
            assertFalse("$s $d", VERSES.containsMatchIn(words(h, s, d)))
            assertFalse("$s $d", Regex("ובעותהון דכל בית").containsMatchIn(words(h, s, d)))
            if ("ובעותהון" in words(a, s, d)) assertTrue("$s $d", "ובעותהון דכל ישראל" in words(h, s, d))
            else assertEquals("the source has no whole קדיש there", pesach7, d); assertTrue("$s $d", Regex("בחיי דכל ?בית ישראל").containsMatchIn(words(h, s, d)))
        }
        for (s in listOf("shacharit", "mincha")) assertTrue(s, VERSES.containsMatchIn(words(a, s, shabbat)))
        // 45
        for ((s, d) in listOf("shacharit" to wed, "mincha" to shabbat, "maariv" to day(12, 27, 2026))) {
            assertTrue("$s $d", "שכינת" in words(h, s, d))
            assertFalse("$s $d", vowels("שְׁכִינְתֵּהּ|גְבוּרְתֵּהּ|שְׁכִינְתֵּיהּ|גְבוּרְתֵּיהּ").containsMatchIn(raw(h, s, d)))
        }
    }

    @Test fun maariv() {
        gone("maariv", wed, "ברוך יהוה לעולם אמן ואמן", israel = false)   // 46
        // 49, 50, 52
        gone("maariv", shabbat, "לשבת ושמרו"); not("maariv", shabbat, "לשלש רגלים")
        assertFalse(services.render(h, "maariv", flags(h, shabbat))!!.items.any { it.type == Item.HEADER && Text.plain(it.text) == "ושמרו" })
        assertTrue("48", services.render(h, "maariv", flags(h, shabbat))!!.items.first().let { it.type == Item.HEADER && Text.plain(it.text) == "ברכו" })
        assertTrue("the verse of a festival", "לשלש רגלים" in words(h, "maariv", day(6, 11)))
        new("maariv", shabbat, "אומר לבדו, והקהל שומע:"); gone("maariv", shabbat, "יגדל אלהים חי")
        gone("shacharit", shabbat, "אנעים זמירות")
        // 53
        fun nafshi(n: String, d: LocalDate) = "ברכי נפשי" in words(n, "mincha", d)
        for (d in listOf(day(10, 10, 2026), shabbat, day(4, 17), day(10, 30), day(4, 12, 2025))) { assertFalse("$d", nafshi(h, d)); assertTrue(nafshi(a, d)) }
        for (d in listOf(day(9, 19, 2026), shabbatPesach, shabbatOmer, shabbatSummer, day(10, 9))) assertTrue("$d", nafshi(h, d))
        // 54
        gone("shacharit", roshChodesh, "יהיו ותשועת"); new("shacharit", roshChodesh, "היו תשועת"); not("shacharit", wed, "היו תשועת")
    }

    /** 47: the blessing, the count of the night and שיבנה alone, after the קדיש of עלינו. */
    @Test fun theOmer() {
        for (d in listOf(omer, shabbatOmer)) {
            val f = flags(h, d); assertTrue(f.omerDay > 0)
            val r = services.render(h, "maariv", f)!!
            val count = Omer.plainCount(lib.segs("omer/$h/${f.omerDay}")!!)!!
            order("maariv", d, "עלינו לשבח", "יתגדל ויתקדש", "וצונו על ספירת", count, "שיבנה בית המקדש")
            assertEquals("$d", 1, count(h, "maariv", d, "וצונו על ספירת"))
            not("maariv", d, "הנני מוכן", "אנא בכח", "רבונו של עולם", "הרחמן הוא יחזיר", "ברכת ספירת העומר והספירה של הלילה")
            assertEquals(1, r.items.count { it.type == Item.HEADER && Text.plain(it.text) == "ספירת העומר" })
            assertTrue(r.items.none { ":::" in it.text })
        }
        for (d in listOf(wed, shabbat)) not("maariv", d, "ספירת העומר", "על ספירת")
        for (i in 1..49) {
            val p = lib.segs("omer/$h/$i")!!.map { Text.plain(it.text) }
            assertEquals("day $i", Omer.plainCount(lib.segs("omer/$a/$i")!!), Omer.plainCount(lib.segs("omer/$h/$i")!!))
            assertTrue("day $i", p.any { "וצונו על ספירת" in it } && "שיבנה בית המקדש" in p.last() && p.none { "הרחמן" in it || "למנצח" in it || "לשם יחוד" in it || "מוכן" in it })
        }
        services.countOmer = false
        try { assertTrue(services.render(h, "maariv", flags(h, omer))!!.items.any { "ברכת ספירת העומר והספירה" in it.text }) } finally { services.countOmer = true }
    }

    /** The other prayers: as in אשכנז, with what changes everywhere, and with no note of another rite. */
    @Test fun whatIsNotOnTheList() {
        for (x in extras.items) {
            val r = extras.render(x.id, h, flags(h, purim))!!
            assertTrue(x.id, r.items.isNotEmpty() && r.items.none { "לא נמצא במקור" in it.text })
            assertFalse(x.id, vowels("יִתְגַּדַּל").containsMatchIn(r.items.joinToString(" ") { it.lines.joinToString(" ") }))
        }
        val bentch = extras.render("birkat_hamazon", h, flags(h, purim))!!.items.joinToString(" ") { Text.plain(it.text + it.lines.joinToString(" ")) }
        assertTrue("והשבות לו את גמולו על ראשו" in bentch)
        assertFalse(Rites.has(h, "kabbalat_shabbat")); assertTrue(Rites.has(a, "kabbalat_shabbat")); assertTrue(Rites.has(h, "havdala"))
        val s = services.renderSlichot(h, flags(h, tevet10))
        assertEquals(services.renderSlichot(a, flags(a, tevet10)) == null, s == null)
        var n = 0
        for (i in 0 until 60) {
            val d = day(8, 25, 2026).plusDays(i.toLong())
            val x = services.renderSlichot(a, flags(a, d)); val y = services.renderSlichot(h, flags(h, d))
            assertEquals("$d", x == null, y == null)
            if (y != null) { n++; assertEquals(x!!.items.size, y.items.size); assertFalse("ויתהלל שמה" in y.items.joinToString(" ") { Text.plain(it.lines.joinToString(" ")) }) }
        }
        assertTrue(n >= 5)
        assertNull(services.slichotKey("sfard", flags("sfard", ayt)))
    }

    /** On every day of a year each prayer of אשכנז is there in נוסח הגר"א, with and without a minyan, and nothing of the marks of the source shows. */
    @Test fun aWholeYear() {
        for (i in 0 until 385) for (m in listOf(true, false)) {
            val d = day(9, 12, 2026).plusDays(i.toLong())
            for (s in daily) {
                val r = services.render(h, s, flags(h, d, m))
                assertEquals("$s $d", services.render(a, s, flags(a, d, m)) == null, r == null)
                if (r == null) continue
                assertTrue("$s $d", r.items.size > 20)
                r.items.forEachIndexed { k, it ->
                    assertFalse("$s $d: ${it.text}", "ספירה של הלילה" in it.text || it.lines.any { l -> l.isBlank() })
                    if (it.type == Item.HEADER) assertTrue("$s $d: a title with nothing under it: ${it.text}", k + 1 < r.items.size)
                }
            }
        }
    }

    private companion object {
        val TAG = Regex("<[^>]*>")
        /** What the congregation says in the middle of קדיש. */
        val VERSES = Regex("קהל ?(קבל ברחמים וברצון|עזרי מעם|יהי שם)")
        /** The same letter can have its vowels in more than one order. */
        fun nfd(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
        fun vowels(s: String) = Regex(nfd(s))
    }
}
