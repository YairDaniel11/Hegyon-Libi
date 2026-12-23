package il.hegyonlibi

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Keeps the last crash so the next start can show it (the phone may have no other way to
 * read it). Written to the app's files and to Android/data/il.hegyonlibi/files/crash.txt.
 */
object CrashLog {
    private fun files(c: Context): List<File> =
        listOfNotNull(File(c.filesDir, "crash.txt"), runCatching { c.getExternalFilesDir(null) }.getOrNull()?.let { File(it, "crash.txt") })

    fun install(c: Context) {
        val app = c.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                val v = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
                val text = "הגיון ליבי $v, אנדרואיד ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "תהליכון: ${t.name}\n\n$sw"
                files(app).forEach { f -> runCatching { f.writeText(text.take(20000)) } }
            }
            prev?.uncaughtException(t, e)
        }
    }

    /** The saved crash, once (it is removed after reading). */
    fun take(c: Context): String? {
        val fs = files(c)
        val text = fs.firstOrNull { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }
        fs.forEach { runCatching { it.delete() } }
        return text?.takeIf { it.isNotBlank() }
    }
}
