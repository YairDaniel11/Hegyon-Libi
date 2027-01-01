package il.hegyonlibi.ui

import android.widget.LinearLayout
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Quiet
import il.hegyonlibi.Reminders
import il.hegyonlibi.engine.DivineName
import il.hegyonlibi.engine.Rites
import il.hegyonlibi.engine.Teamim
import il.hegyonlibi.prayer.Tehillim
import il.hegyonlibi.util.Gematria
import il.hegyonlibi.zmanim.Place

class SettingsPage(act: MainActivity) : ListPage(act, "הגדרות") {
    override val keys get() = Triple("שינוי", "", "חזרה")

    /** The rites that are near to each other are one line here, and it opens a menu of them. */
    private fun chooseRite() {
        val groups = Rites.GROUPS
        ui.choose("נוסח", groups.map { it.label }, groups.indexOfFirst { g -> g.rites.any { it.first == p.nusach } },
            groups.map { g -> if (g.rites.size > 1) g.rites.joinToString(", ") { it.second } else null }) { i ->
            val rites = groups[i].rites
            if (rites.size == 1) p.nusach = rites[0].first!!
            else ui.choose(groups[i].label, rites.map { it.second }, rites.indexOfFirst { it.first == p.nusach },
                rites.map { if (it.first == null) "בהמשך" else null }, off = rites.indices.filter { rites[it].first == null }.toSet()) { k -> rites[k].first?.let { p.nusach = it } }
        }
    }

    override fun fill(c: LinearLayout) {
        fun add(v: android.view.View) = add(c, v)

        c.addView(ui.header("מראה"))
        add(ui.row("גופן וצבעים", "גודל, ריווח, יישור וצבעי התפילה", null, "s:look") { act.push(LookPage(act)) })
        add(ui.row("ערכת נושא", null, Themes.name(p.style), "s:theme") { act.push(ThemePage(act)) })
        add(ui.row("סידור המסך הראשי", "להזיז ולהסתיר שורות", null, "s:rows") { act.push(HomeRowsPage(act)) })
        add(ui.choiceRow("גוון הווידג'טים", il.hegyonlibi.WidgetLook.CHOICES, p.widgetLook, "במסך הבית, לכולם יחד") { p.widgetLook = it })

        add(ui.choiceRow("מצב לילה", Night.WHEN, p.night, "מסנן אור כחול ומסך כהה יותר") { p.night = it })
        if (p.night != "off") {
            add(ui.choiceRow("מסנן אור כחול", Night.FILTERS, p.nightFilter) { p.nightFilter = it })
            add(ui.stepperRow("בהירות במצב לילה", p.nightLight.toString(), "בתוך התפילה: 7 מחשיך, 9 מאיר", { p.nightLight = p.nightLight - 1 }, { p.nightLight = p.nightLight + 1 }))
        }

        c.addView(ui.header("תפילה"))
        add(ui.row("נוסח", null, Rites.name(p.nusach), "ch:נוסח") { chooseRite() })
        add(ui.choiceRow("שם ה׳", DivineName.CHOICES, p.divineName) { p.divineName = it })
        add(ui.choiceRow("טעמי המקרא", Teamim.CHOICES, p.teamim, subs = TEAMIM_SUBS) { p.teamim = it })
        add(ui.switchRow("תפילה במניין", p.withMinyan, "כבוי: בלי קדיש, קדושה וחזרת הש״ץ") { p.withMinyan = it })
        add(ui.switchRow("נוסח לאישה", p.female) { p.female = it })
        add(ui.choiceRow("פורים", PURIM, p.purimDate) { p.purimDate = it })
        add(ui.row("חלוקת התהילים היומי", null, tehillimLabel(), "ch:חלוקת התהילים היומי") { tehillimMode() })
        val sick = il.hegyonlibi.engine.Sick.names(p.sickNames).size
        add(ui.row("שמות חולים", "נאמרים ב\"רפאנו\" בתפילת הלחש, ונשמרים רק במכשיר", if (sick > 0) sick.toString() else "אין", "s:sick") {
            ui.input("שמות חולים", p.sickNames, "למשל: פלוני בן פלונית", multiline = true, help = "כל שם בשורה משלו. מחיקת הכול מורידה את התוספת מהתפילה.") { p.sickNames = it.trim(); true }
        })
        if (sick > 0) add(ui.switchRow("הצגת החולים בתפילה", p.sickOn) { p.sickOn = it })
        add(ui.switchRow("שורת \"מה מיוחד היום\"", p.specialLine, "יעלה ויבוא, הלל, אין תחנון…") { p.specialLine = it })
        add(ui.row("מאיפה נפתחת כל תפילה", "למשל: ברכת המזון בלי הזימון", null, "s:start") { act.push(StartPage(act)) })
        add(ui.switchRow("מסך מלא בתפילה", p.fullScreen, if (Device.touch(act)) "בלי הפסים של המכשיר. הכותרת חוזרת כשגוללים למעלה" else "בלי שורת השעון, בלי כותרת ובלי שורת המקשים") { p.fullScreen = it })
        if (p.fullScreen) add(ui.switchRow("שעון קטן במסך מלא", p.fullScreenClock, "בשורה צרה בתחתית, בפינה") { p.fullScreenClock = it })
        add(ui.switchRow("הסתרת שם התפילה בגלילה", p.hideBar, "שם התפילה נעלם כשיורדים וחוזר כשעולים. השעון נעלם רק במסך מלא") { p.hideBar = it })
        add(ui.row("הטלפון בזמן תפילה", "רטט או שקט בכניסה, וביציאה חוזר לקדמותו", Quiet.CHOICES.firstOrNull { it.first == p.quiet }?.second, "ch:הטלפון בזמן תפילה") { chooseQuiet(act, ui) })
        add(ui.switchRow("פתיחה ישר בתפילה של עכשיו", p.openNow, "בלי לעבור במסך הראשי. חזרה מהתפילה מגיעה אליו") { p.openNow = it })
        add(ui.switchRow("המשך מהמקום שעצרתי", p.resume, "כבוי: כל תפילה נפתחת מההתחלה. פועל: איפה שהפסקת באותו יום") { p.resume = it })
        add(ui.switchRow("מסך דולק בזמן תפילה", p.keepScreenOn) { p.keepScreenOn = it })

        add(ui.switchRow("שמירת ערנות", p.alert, "רטט בתפילה כשלא לחצת ולא נגעת זמן מה, גם בזמן גלילה אוטומטית") { p.alert = it })
        if (p.alert) {
            add(ui.stepperRow("רטט אחרי (דקות)", p.alertMinutes.toString(), "בלי לחיצה ובלי נגיעה", { p.alertMinutes = p.alertMinutes - 1 }, { p.alertMinutes = p.alertMinutes + 1 }))
            add(ui.stepperRow("משך הרטט (שניות)", p.alertSeconds.toString(), "כל מקש או נגיעה עוצרים אותו", { p.alertSeconds = p.alertSeconds - 1 }, { p.alertSeconds = p.alertSeconds + 1 }))
        }

        c.addView(ui.header("מקשים ומגע"))
        if (Device.touch(act)) add(ui.choiceRow("תפריט בתוך התפילה", PRAYER_MENU, Device.prayerMenu(act, p), "לחיצה ארוכה עליו פותחת תמיד את התפריט המהיר") { p.prayerMenu = it })
        add(ui.choiceRow("חיצים ▲▼ בתפילה", ARROWS, p.arrowsPage, subs = ARROWS_SUBS) { p.arrowsPage = it })
        add(ui.choiceRow("מקשי עוצמת הקול", VOLUME, if (p.volumeKeys == "scroll") "speed" else p.volumeKeys) { p.volumeKeys = it })
        add(ui.stepperRow("מהירות גלילה אוטומטית", p.scrollSpeed.toString(), "0 מתחיל ועוצר, ▲▼ משנים בזמן הגלילה", { p.scrollSpeed = p.scrollSpeed - 1 }, { p.scrollSpeed = p.scrollSpeed + 1 }))
        add(ui.switchRow("הודעה בגלילה אוטומטית", p.scrollNote, "המהירות והמקשים, כשהגלילה מתחילה, נעצרת או משתנה") { p.scrollNote = it })
        add(ui.switchRow("דפדוף בנגיעה", p.tapPaging, "נגיעה למעלה או למטה במסך מדפדפת") { p.tapPaging = it })
        add(ui.row("מקשי קיצור במסך הראשי", "מה כל מקש מ-1 עד 9 פותח", null, "s:keys") { act.push(KeysPage(act)) })
        add(ui.switchRow("מספרים ליד הפריטים", p.showNumbers, "המקש שפותח כל פריט במסך הראשי") { p.showNumbers = it })
        add(ui.switchRow("שורת מקשים בתחתית", p.showKeys, "מה כל מקש עושה במסך") { p.showKeys = it })
        if (p.showKeys) add(ui.choiceRow("מקש התפריט במכשיר", MENU_SIDE, p.menuKeyLeft, "כדי שכל כיתוב בשורה יהיה מעל המקש שלו") { p.menuKeyLeft = it })

        c.addView(ui.header("זמנים ותזכורות"))
        add(ui.row("עיר", null, Place.from(p).name, "s:city") { ZmanimPage.chooseCity(act, ui) })
        add(ui.row("תזכורות לפני זמני היום", "בוחרים זמן ברשימת הזמנים", null, "s:zmanim") { act.go("page:zmanim") })
        add(ui.switchRow("תזכורת לתהילים היומי", p.tehillimAt >= 0, "פעם ביום, לא בשבת ובחג") { on -> if (on) tehillimTime() else { p.tehillimAt = -1; Reminders.schedule(act) } })
        if (p.tehillimAt >= 0) add(ui.row("שעת התזכורת לתהילים", null, hour(p.tehillimAt), "s:tehillimAt") { tehillimTime() })
        add(ui.choiceRow("צורת התזכורת לזמנים", Reminders.ALERTS, p.reminderAlert, if (p.tehillimAt >= 0) "גם לתהילים. בשבת ובחג אין צלצול ואין רטט" else "בשבת ובחג אין צלצול ואין רטט", Reminders.ALERT_SUBS) { p.reminderAlert = it })
        add(ui.switchRow("תזכורת לספירת העומר", p.omerReminder, "בימי הספירה, בערב, עם נוסח הספירה") {
            p.omerReminder = it
            if (it) ZmanimPage.askNotifications(act)
            Reminders.schedule(act)
        })
        if (p.omerReminder) add(ui.row("מתי", if (p.omerAt < 0) "אחרי צאת הכוכבים" else "ולא לפני צאת הכוכבים", omerLabel(), "ch:מתי") { omerTime() })
        if (p.omerReminder) add(ui.choiceRow("צורת התזכורת לעומר", Reminders.ALERTS, p.omerAlert, subs = Reminders.ALERT_SUBS) { p.omerAlert = it })

        c.addView(ui.header("התפילות שלי"))
        add(ui.row("ניהול התפילות שלי", "צפייה, הוספה, עריכה, סדר ומחיקה", null, "s:mine") { act.push(MineEditPage(act)) })

        c.addView(ui.header("עוד"))
        add(ui.row("בדיקת עדכון", "רק בלחיצה כאן האפליקציה מתחברת לאינטרנט", il.hegyonlibi.update.Updater.current(act), "s:update") { UpdateDialog(act).start() })
        add(ui.row("אודות", null, null, "s:about") { act.push(AboutPage(act)) })
    }

    private fun omerLabel() = if (p.omerAt >= 0) "בשעה ${hour(p.omerAt)}"
        else OMER_AFTER.firstOrNull { it.first == p.omerAfter }?.second ?: "${p.omerAfter} דקות אחרי"

    private fun hour(m: Int) = "${m / 60}:%02d".format(m % 60)

    private fun tehillimTime() {
        ui.timePicker("באיזו שעה?", if (p.tehillimAt >= 0) p.tehillimAt else 9 * 60) {
            p.tehillimAt = it
            ZmanimPage.askNotifications(act)
            Reminders.schedule(act)
        }
    }

    private fun tehillimLabel() = Tehillim.countOf(p.tehillimMode)?.let { if (it == 1) "פרק ביום" else "$it פרקים ביום" }
        ?: Tehillim.MODES.firstOrNull { it.first == p.tehillimMode }?.second

    /** By the month, by the week, or by days that are counted from the portion chosen for today. */
    private fun tehillimMode() {
        val kind = p.tehillimMode.substringBefore(':')
        ui.choose("חלוקת התהילים היומי", Tehillim.MODES.map { it.second }, Tehillim.MODES.indexOfFirst { it.first == kind }, TEHILLIM_SUBS) { i ->
            when (Tehillim.MODES[i].first) {
                "books" -> ui.choose("איזה ספר היום?", BOOKS, if (kind == "books") bookNow() else 0) { b -> startAt("books", b) }
                "count" -> ui.input("כמה פרקים ביום?", Tehillim.countOf(p.tehillimMode)?.toString() ?: "", "1 עד 150", numeric = true, okLabel = "המשך") { s ->
                    val n = s.trim().toIntOrNull()
                    if (n == null || n !in 1..150) { ui.toast("מספר בין 1 ל-150"); return@input false }
                    ui.input("מאיזה פרק מתחילים היום?", "1", "113 או קיג", okLabel = "אישור", digits = true) { c ->
                        val ch = Gematria.parse(c)
                        if (ch == null || ch !in 1..150) { ui.toast("פרק בין 1 ל-150, או בין א ל-קנ"); return@input false }
                        startAt(Tehillim.ofCount(n, ch), 0); true
                    }
                    true
                }
                else -> p.tehillimMode = Tehillim.MODES[i].first
            }
        }
    }

    private fun today() = act.day().civil.toEpochDay().toInt()
    private fun bookNow() = Tehillim.turn(today().toLong(), p.tehillimFrom, 5)
    private fun startAt(mode: String, portion: Int) {
        p.setTehillim(mode, today() - portion)
        ui.toast("היום: " + Tehillim.today(act.day(), p).let { (name, parts) -> Tehillim.chapters(parts).let { if (it == name) it else "$name, $it" } })
    }

    /** When to remind of the Omer: a free hour or number of minutes first, then the common ones. */
    private fun omerTime() {
        val free = listOf("הזנת שעה חופשית", "הזנת דקות אחרי צאת הכוכבים")
        val at = if (p.omerAt >= 0) 0 else OMER_AFTER.indexOfFirst { it.first == p.omerAfter }.let { if (it < 0) 1 else it + 2 }
        ui.choose("מתי", free + OMER_AFTER.map { it.second }, at) { i ->
            when (i) {
                0 -> ui.timePicker("באיזו שעה?", if (p.omerAt >= 0) p.omerAt else 21 * 60) { p.omerAt = it; Reminders.schedule(act) }
                1 -> ui.minutes("כמה דקות אחרי צאת הכוכבים?", p.omerAfter, 600) { p.omerAfter = it; Reminders.schedule(act) }
                else -> { p.omerAfter = OMER_AFTER[i - 2].first; Reminders.schedule(act) }
            }
        }
    }

    companion object {
        /** The explanation of each of [Teamim.CHOICES], seen in the list that opens. */
        val TEAMIM_SUBS = listOf("קריאת שמע, תיקון חצות וקריאות. בעדות המזרח גם שאר הפסוקים, כמו בסידור", null, null)
        private val TEHILLIM_SUBS = listOf(null, null, "חמשת הספרים, אחד בכל יום", "כמה פרקים שבוחרים, ובסוף הספר מתחילים שוב")
        private val BOOKS = listOf("ספר ראשון, א–מא", "ספר שני, מב–עב", "ספר שלישי, עג–פט", "ספר רביעי, צ–קו", "ספר חמישי, קז–קנ")

        /** Vibrate or silent in a prayer; for silent, Android 7 and up asks the user once, in the phone's settings. */
        fun chooseQuiet(act: MainActivity, ui: Ui) {
            val p = act.prefs
            ui.choose("הטלפון בזמן תפילה", Quiet.CHOICES.map { it.second }, Quiet.CHOICES.indexOfFirst { it.first == p.quiet }) { i ->
                p.quiet = Quiet.CHOICES[i].first
                if (p.quiet == "silent" && !Quiet.mayBeSilent(act)) ui.confirm("צריך אישור פעם אחת",
                    "כדי להשתיק את הטלפון צריך לאשר ל\"הגיון ליבי\" גישה למצב 'נא לא להפריע' בהגדרות המכשיר. בלי האישור הטלפון יהיה על רטט.", "להגדרות המכשיר") {
                    @android.annotation.SuppressLint("InlinedApi")
                    val ask = android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    runCatching { act.startActivity(ask) }.onFailure { ui.toast("המכשיר הזה לא מאפשר את זה. הטלפון יהיה על רטט") }
                }
            }
        }

        val MENU_SIDE = listOf(true to "בצד שמאל", false to "בצד ימין")
        val PRAYER_MENU = listOf("sections" to "קטעים ישר", "menu" to "קטעים, גלילה ותפריט מהיר")
        val PURIM = listOf("fourteenth" to "י״ד אדר (רוב המקומות)", "fifteenth" to "ט״ו אדר (ירושלים)", "both" to "י״ד וט״ו (ספק מוקפות)")
        val ARROWS = listOf(false to "כמה שורות", true to "דף שלם")
        val ARROWS_SUBS = listOf("המקשים 2 ו-8 הופכים דף", "המקשים 2 ו-8 גוללים כמה שורות")
        val VOLUME = listOf("page" to "דפדוף", "speed" to "גלילה אוטומטית ומהירותה", "off" to "עוצמת קול רגילה")
        val OMER_AFTER = listOf(0 to "בצאת הכוכבים", 15 to "רבע שעה אחרי", 30 to "חצי שעה אחרי", 60 to "שעה אחרי", 120 to "שעתיים אחרי")
    }
}
