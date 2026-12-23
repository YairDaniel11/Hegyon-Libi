package il.hegyonlibi.ui

import android.widget.LinearLayout
import il.hegyonlibi.MainActivity
import il.hegyonlibi.Reminders
import il.hegyonlibi.engine.DivineName
import il.hegyonlibi.engine.Teamim
import il.hegyonlibi.zmanim.Place

class SettingsPage(act: MainActivity) : ListPage(act, "הגדרות") {
    override val keys get() = Triple("שינוי", "", "חזרה")

    override fun fill(c: LinearLayout) {
        fun add(v: android.view.View) = add(c, v)

        c.addView(ui.header("מראה"))
        add(ui.row("גופן וצבעים", "גודל, ריווח, יישור וצבעי התפילה", null, "s:look") { act.push(LookPage(act)) })
        add(ui.row("ערכת נושא", null, Themes.name(p.style), "s:theme") { act.push(ThemePage(act)) })
        add(ui.choiceRow("גוון הווידג'טים", il.hegyonlibi.WidgetLook.CHOICES, p.widgetLook, "במסך הבית, לכולם יחד") { p.widgetLook = it })

        add(ui.choiceRow("מצב לילה", Night.WHEN, p.night, "מסנן אור כחול ומסך כהה יותר") { p.night = it })
        if (p.night != "off") {
            add(ui.choiceRow("מסנן אור כחול", Night.FILTERS, p.nightFilter) { p.nightFilter = it })
            add(ui.stepperRow("בהירות במצב לילה", p.nightLight.toString(), "בתוך התפילה: 7 מחשיך, 9 מאיר", { p.nightLight = p.nightLight - 1 }, { p.nightLight = p.nightLight + 1 }))
        }

        c.addView(ui.header("תפילה"))
        add(ui.choiceRow("נוסח", NUSACHIM, p.nusach) { p.nusach = it })
        add(ui.choiceRow("שם ה׳", DivineName.CHOICES, p.divineName) { p.divineName = it })
        add(ui.choiceRow("טעמי המקרא", Teamim.CHOICES, p.teamim, subs = TEAMIM_SUBS) { p.teamim = it })
        add(ui.switchRow("תפילה במניין", p.withMinyan, "כבוי: בלי קדיש, קדושה וחזרת הש״ץ") { p.withMinyan = it })
        add(ui.switchRow("נוסח לאישה", p.female) { p.female = it })
        add(ui.choiceRow("פורים", PURIM, p.purimDate) { p.purimDate = it })
        add(ui.choiceRow("חלוקת התהילים היומי", il.hegyonlibi.prayer.Tehillim.MODES, p.tehillimMode) { p.tehillimMode = it })
        val sick = il.hegyonlibi.engine.Sick.names(p.sickNames).size
        add(ui.row("שמות חולים", "נאמרים ב\"רפאנו\" בתפילת הלחש, ונשמרים רק במכשיר", if (sick > 0) sick.toString() else "אין", "s:sick") {
            ui.input("שמות חולים", p.sickNames, "למשל: פלוני בן פלונית", multiline = true, help = "כל שם בשורה משלו. מחיקת הכול מורידה את התוספת מהתפילה.") { p.sickNames = it.trim(); true }
        })
        if (sick > 0) add(ui.switchRow("הצגת החולים בתפילה", p.sickOn) { p.sickOn = it })
        add(ui.switchRow("שורת \"מה מיוחד היום\"", p.specialLine, "יעלה ויבוא, הלל, אין תחנון…") { p.specialLine = it })
        add(ui.row("מאיפה נפתחת כל תפילה", "למשל: ברכת המזון בלי הזימון", null, "s:start") { act.push(StartPage(act)) })
        add(ui.switchRow("מסך מלא בתפילה", p.fullScreen, if (Device.touch(act)) "בלי הפסים של המכשיר. הכותרת חוזרת כשגוללים למעלה" else "בלי שורת השעון, בלי כותרת ובלי שורת המקשים") { p.fullScreen = it })
        add(ui.switchRow("הסתרת הפס העליון בגלילה", p.hideBar, "יורדים והוא נעלם, עולים והוא חוזר") { p.hideBar = it })
        add(ui.switchRow("המשך מהמקום שעצרתי", p.resume, "כבוי: כל תפילה נפתחת מההתחלה. פועל: איפה שהפסקת באותו יום") { p.resume = it })
        add(ui.switchRow("מסך דולק בזמן תפילה", p.keepScreenOn) { p.keepScreenOn = it })

        add(ui.switchRow("שמירת ערנות", p.alert, "רטט בתפילה כשלא לחצת ולא נגעת זמן מה, גם בזמן גלילה אוטומטית") { p.alert = it })
        if (p.alert) {
            add(ui.stepperRow("רטט אחרי (דקות)", p.alertMinutes.toString(), "בלי לחיצה ובלי נגיעה", { p.alertMinutes = p.alertMinutes - 1 }, { p.alertMinutes = p.alertMinutes + 1 }))
            add(ui.stepperRow("משך הרטט (שניות)", p.alertSeconds.toString(), "כל מקש או נגיעה עוצרים אותו", { p.alertSeconds = p.alertSeconds - 1 }, { p.alertSeconds = p.alertSeconds + 1 }))
        }

        c.addView(ui.header("מקשים ומגע"))
        if (Device.touch(act)) add(ui.choiceRow("תפריט בתוך התפילה", PRAYER_MENU, Device.prayerMenu(act, p)) { p.prayerMenu = it })
        add(ui.choiceRow("חיצים ▲▼ בתפילה", ARROWS, p.arrowsPage, subs = ARROWS_SUBS) { p.arrowsPage = it })
        add(ui.choiceRow("מקשי עוצמת הקול", VOLUME, if (p.volumeKeys == "scroll") "speed" else p.volumeKeys) { p.volumeKeys = it })
        add(ui.stepperRow("מהירות גלילה אוטומטית", p.scrollSpeed.toString(), "0 מתחיל ועוצר, ▲▼ משנים בזמן הגלילה", { p.scrollSpeed = p.scrollSpeed - 1 }, { p.scrollSpeed = p.scrollSpeed + 1 }))
        add(ui.switchRow("דפדוף בנגיעה", p.tapPaging, "נגיעה למעלה או למטה במסך מדפדפת") { p.tapPaging = it })
        add(ui.row("מקשי קיצור במסך הראשי", "מה כל מקש מ-1 עד 9 פותח", null, "s:keys") { act.push(KeysPage(act)) })
        add(ui.switchRow("מספרים ליד הפריטים", p.showNumbers, "המקש שפותח כל פריט במסך הראשי") { p.showNumbers = it })
        add(ui.switchRow("שורת מקשים בתחתית", p.showKeys, "מה כל מקש עושה במסך") { p.showKeys = it })
        if (p.showKeys) add(ui.choiceRow("מקש התפריט במכשיר", MENU_SIDE, p.menuKeyLeft, "כדי שכל כיתוב בשורה יהיה מעל המקש שלו") { p.menuKeyLeft = it })

        c.addView(ui.header("זמנים ותזכורות"))
        add(ui.row("עיר", null, Place.from(p).name, "s:city") { ZmanimPage.chooseCity(act, ui) })
        add(ui.row("תזכורות לפני זמני היום", "בוחרים זמן ברשימת הזמנים", null, "s:zmanim") { act.go("page:zmanim") })
        add(ui.choiceRow("צורת התזכורת לזמנים", Reminders.ALERTS, p.reminderAlert, subs = Reminders.ALERT_SUBS) { p.reminderAlert = it })
        add(ui.switchRow("תזכורת לספירת העומר", p.omerReminder, "בימי הספירה, בערב") {
            p.omerReminder = it
            if (it) ZmanimPage.askNotifications(act)
            Reminders.schedule(act)
        })
        if (p.omerReminder) add(ui.row("מתי", if (p.omerAt < 0) "אחרי צאת הכוכבים" else "ולא לפני צאת הכוכבים", omerLabel(), "ch:מתי") { omerTime() })
        if (p.omerReminder) add(ui.choiceRow("צורת התזכורת לעומר", Reminders.ALERTS, p.omerAlert, subs = Reminders.ALERT_SUBS) { p.omerAlert = it })

        c.addView(ui.header("התפילות שלי"))
        add(ui.row("ניהול התפילות שלי", "צפייה, הוספה, עריכה, סדר ומחיקה", null, "s:mine") { act.push(MineEditPage(act)) })

        c.addView(ui.header("עוד"))
        add(ui.row("אודות", null, null, "s:about") { act.push(AboutPage(act)) })
    }

    private fun omerLabel() = if (p.omerAt >= 0) "בשעה ${p.omerAt / 60}:%02d".format(p.omerAt % 60)
        else OMER_AFTER.firstOrNull { it.first == p.omerAfter }?.second ?: "${p.omerAfter} דקות אחרי"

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
        val MENU_SIDE = listOf(true to "בצד שמאל", false to "בצד ימין")
        val PRAYER_MENU = listOf("sections" to "קטעים ישר", "menu" to "קטעים וגלילה אוטומטית")
        val NUSACHIM = listOf("sfard" to "ספרד", "ashkenaz" to "אשכנז", "edot_mizrach" to "עדות המזרח")
        val PURIM = listOf("fourteenth" to "י״ד אדר (רוב המקומות)", "fifteenth" to "ט״ו אדר (ירושלים)", "both" to "י״ד וט״ו (ספק מוקפות)")
        val ARROWS = listOf(false to "כמה שורות", true to "דף שלם")
        val ARROWS_SUBS = listOf("המקשים 2 ו-8 הופכים דף", "המקשים 2 ו-8 גוללים כמה שורות")
        val VOLUME = listOf("page" to "דפדוף", "speed" to "גלילה אוטומטית ומהירותה", "off" to "עוצמת קול רגילה")
        val OMER_AFTER = listOf(0 to "בצאת הכוכבים", 15 to "רבע שעה אחרי", 30 to "חצי שעה אחרי", 60 to "שעה אחרי", 120 to "שעתיים אחרי")
    }
}
