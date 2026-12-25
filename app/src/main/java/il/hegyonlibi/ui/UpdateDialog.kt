package il.hegyonlibi.ui

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.TextView
import il.hegyonlibi.MainActivity
import il.hegyonlibi.update.Updater
import java.io.File
import kotlin.concurrent.thread

/** From the row "בדיקת עדכון": looks for a newer version, asks, downloads it and opens the phone's installer. */
class UpdateDialog(private val act: MainActivity) {
    private val ui get() = act.ui
    private val now = Updater.current(act)

    private fun say(text: String) { if (!act.isFinishing) ui.dialog(TITLE, ui.note(text)) }

    /** A window with a line that changes, until [Wait.end]; closed by the user, the work stops. */
    private inner class Wait(title: String, text: String) {
        @Volatile var stopped = false
        private var ended = false
        val line: TextView = ui.note(text)
        private val window: Dialog = ui.dialog(title, line, cancelLabel = "ביטול", onDismiss = { if (!ended) stopped = true })
        /** False when the user has closed it. */
        fun end(): Boolean { ended = true; runCatching { window.dismiss() }; return !stopped && !act.isFinishing }
    }

    fun start() {
        if (!Updater.online(act)) { say("אין חיבור לאינטרנט. הגרסה המותקנת: $now."); return }
        val w = Wait(TITLE, "בודק אם יש גרסה חדשה…")
        thread(name = "update") {
            val r = runCatching { Updater.latest(act.applicationContext) }
            r.exceptionOrNull()?.let { android.util.Log.w("hegyon", "[hegyon] update: $it") }
            act.runOnUiThread {
                if (!w.end()) return@runOnUiThread
                val found = r.getOrNull()
                android.util.Log.i("hegyon", "[hegyon] update: found ${found?.version}, failed ${r.isFailure}")
                when {
                    r.isFailure -> say("הבדיקה לא הצליחה: ${why(r.exceptionOrNull())}. אפשר לנסות שוב אחר כך.")
                    found == null -> say("עוד לא יצאה גרסה ציבורית של \"הגיון ליבי\". הגרסה המותקנת: $now.")
                    !Updater.newer(found.version, now) -> say("הגרסה המותקנת, $now, היא האחרונה.")
                    else -> offer(found)
                }
            }
        }
    }

    private fun offer(r: Updater.Release) {
        val col = ui.vertical()
        col.addView(ui.note("הגרסה המותקנת: $now" + if (r.size > 0) "\nגודל ההורדה: ${(r.size + 999_999) / 1_000_000} מ״ב" else ""))
        // the notes are written for a page of GitHub
        val news = r.notes.replace(Regex("\\[([^\\]]*)]\\([^)]*\\)"), "$1").replace(Regex("(?m)^#+ *|[*`]+"), "").trim()
        if (news.isNotEmpty()) col.addView(ui.note(if (news.length > 700) news.take(700).substringBeforeLast('\n') + "\n…" else news))
        ui.dialog("יש גרסה חדשה: ${r.version}", col, "הורדה והתקנה", { download(r); true }, cancelLabel = "לא עכשיו")
    }

    private fun download(r: Updater.Release) {
        val w = Wait("מוריד את גרסה ${r.version}", "0%")
        thread(name = "update") {
            val f = runCatching {
                Updater.download(act.applicationContext, r) { p -> act.runOnUiThread { w.line.text = "$p%" }; !w.stopped }
                    ?.also { apk -> try { Updater.check(act, apk) } catch (e: Updater.Refused) { apk.delete(); throw e } }
            }
            f.exceptionOrNull()?.let { android.util.Log.w("hegyon", "[hegyon] update: $it") }
            act.runOnUiThread {
                if (!w.end()) return@runOnUiThread
                val apk = f.getOrNull()
                if (apk == null) say("העדכון לא הצליח: ${why(f.exceptionOrNull())}. הגרסה המותקנת נשארה כמו שהיא.") else install(apk)
            }
        }
    }

    private fun why(e: Throwable?) = when (e) {
        is Updater.Refused -> e.message
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.SocketTimeoutException -> "אין תשובה מ-GitHub"
        is javax.net.ssl.SSLException -> "החיבור ל-GitHub לא אומת"
        // the app's own words, and not those of the system, which are in English
        else -> e?.message?.takeIf { m -> m.any { it in 'א'..'ת' } } ?: "החיבור נקטע"
    }

    @SuppressLint("InlinedApi")
    private fun install(apk: File) {
        if (Build.VERSION.SDK_INT >= 26 && !act.packageManager.canRequestPackageInstalls()) {
            ui.confirm("צריך אישור פעם אחת", "אנדרואיד מבקש לאשר ל\"הגיון ליבי\" להתקין עדכונים. אחרי האישור חוזרים לכאן ולוחצים שוב על \"בדיקת עדכון\". הקובץ כבר הורד.", "להגדרות המכשיר") {
                runCatching { act.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.packageName))) }
            }
            return
        }
        val uri = if (Build.VERSION.SDK_INT >= 24) Uri.parse("content://${Updater.AUTHORITY}/${apk.name}") else Uri.fromFile(apk)
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { act.startActivity(open) }.onFailure { say("לא הצלחתי לפתוח את מסך ההתקנה של המכשיר.") }
    }

    private companion object { const val TITLE = "בדיקת עדכון" }
}
