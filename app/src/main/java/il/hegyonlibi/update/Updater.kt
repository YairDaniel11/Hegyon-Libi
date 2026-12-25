package il.hegyonlibi.update

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * A newer version from the app's own releases on GitHub. This is the only place where the app uses the network,
 * and it does so only from the row in the settings (ui/UpdateDialog.kt), never by itself.
 */
object Updater {
    private const val API = "https://api.github.com/repos/YairDaniel11/Hegyon-Libi/releases/latest"
    private const val PAGE = "https://github.com/YairDaniel11/Hegyon-Libi/releases"
    const val AUTHORITY = "il.hegyonlibi.apk"

    /** A release: its version ("1.5"), what is new in it, and its APK. */
    class Release(val version: String, val notes: String, val url: String, val size: Long)

    class Refused(why: String) : Exception(why)

    // ---------- versions ----------

    internal fun parse(v: String): List<Int> = Regex("\\d+").findAll(v).mapNotNull { it.value.toIntOrNull() }.toList()

    /** Whether [latest] is after [current]: by their numbers, not as words (1.10 is after 1.9). */
    fun newer(latest: String, current: String): Boolean {
        val a = parse(latest); val b = parse(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun current(ctx: Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()

    // ---------- network ----------

    fun online(ctx: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.isConnected == true
    }.getOrDefault(false)

    private class Answer(val code: Int) : IOException("GitHub החזיר שגיאה $code")

    /** Follows the redirections one by one, so that each goes through [Tls], and all of them stay on https. */
    private fun open(ctx: Context, from: String, accept: String?, passing: (URL) -> Unit = {}): HttpURLConnection {
        var url = URL(from)
        repeat(8) {
            if (url.protocol != "https") throw IOException("כתובת לא מאובטחת")
            passing(url)
            val c = url.openConnection() as HttpsURLConnection
            Tls.prepare(c) { ctx.assets.open("update/roots.pem") }
            c.instanceFollowRedirects = false
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "hegyon-libi")
            if (accept != null) c.setRequestProperty("Accept", accept)
            val code = c.responseCode
            if (code !in 300..399) {
                if (code == 200) return c
                c.disconnect()
                throw Answer(code)
            }
            val to = c.getHeaderField("Location")
            c.disconnect()
            url = URL(url, to ?: throw IOException("הפניה בלי כתובת"))
        }
        throw IOException("יותר מדי הפניות")
    }

    /** The latest public release, or null when there is none yet. */
    fun latest(ctx: Context): Release? {
        val c = try { open(ctx, API, "application/vnd.github+json") } catch (e: Answer) {
            when (e.code) {
                404 -> return null
                // GitHub counts these questions by the address of the network, which many share under a filter
                403, 429 -> return byPage(ctx)
                else -> throw e
            }
        }
        return read(try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() })
    }

    /** The same by the page of the releases, which leads to the latest one; without its words and its size. */
    private fun byPage(ctx: Context): Release? {
        var at = ""
        open(ctx, "$PAGE/latest", null) { at = it.toString() }.disconnect()
        android.util.Log.i("hegyon", "[hegyon] update: by the page")
        return fromPage(at)
    }

    /** .../releases/tag/v1.5 is version 1.5; without a public version the address is of the list itself. */
    internal fun fromPage(address: String): Release? {
        val tag = address.substringAfter("$PAGE/tag/", "").substringBefore('?')
        return if (parse(tag).isEmpty()) null else Release(tag.removePrefix("v"), "", "$PAGE/download/$tag/hegyon-libi.apk", 0)
    }

    internal fun read(json: String): Release {
        val o = JSONObject(json)
        val files = o.optJSONArray("assets")
        val apk = (0 until (files?.length() ?: 0)).map { files!!.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") }
        val version = o.optString("tag_name").removePrefix("v")
        if (parse(version).isEmpty() || apk == null) throw IOException("בגרסה האחרונה אין קובץ התקנה")
        return Release(version, o.optString("body"), apk.getString("browser_download_url"), apk.optLong("size"))
    }

    // ---------- the file ----------

    /**
     * Where the phone's installer can read it, also on Android 4.4, which opens the file by its path. On a phone
     * with no storage but the app's own, the folder has to let others pass through it.
     */
    @android.annotation.SuppressLint("SetWorldReadable")
    internal fun dir(ctx: Context): File = ctx.getExternalFilesDir("update")?.takeIf { it.isDirectory || it.mkdirs() }
        ?: File(ctx.filesDir, "update").apply { mkdirs(); if (Build.VERSION.SDK_INT < 24) setExecutable(true, false) }

    /** After it was installed, or before another one: nothing is left on the phone. */
    fun clean(ctx: Context) { runCatching { dir(ctx).listFiles()?.forEach { it.delete() } } }

    /** Downloads [r]; [progress] gets the percents and returns false to stop. */
    @android.annotation.SuppressLint("SetWorldReadable")
    fun download(ctx: Context, r: Release, progress: (Int) -> Boolean): File? {
        val f = File(dir(ctx), "hegyon-libi-${parse(r.version).joinToString(".")}.apk")
        if (f.isFile && r.size > 0 && f.length() == r.size) return f
        clean(ctx)
        val part = File(f.path + ".part")
        val c = open(ctx, r.url, null)
        try {
            val total = if (r.size > 0) r.size else c.contentLength.toLong()
            var got = 0L
            var last = -1
            c.inputStream.use { from -> part.outputStream().use { to ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = from.read(b)
                    if (n < 0) break
                    to.write(b, 0, n); got += n
                    val p = if (total > 0) (got * 100 / total).toInt() else 0
                    if (p != last) { last = p; if (!progress(p)) { part.delete(); return null } }
                }
            } }
            if (total > 0 && got != total) { part.delete(); throw IOException("ההורדה לא הושלמה") }
        } finally { c.disconnect() }
        if (!part.renameTo(f)) throw IOException("לא הצלחתי לשמור את הקובץ")
        if (Build.VERSION.SDK_INT < 24) f.setReadable(true, false)   // the installer of an old Android reads the file itself
        return f
    }

    /** That [apk] is this app, signed with the same key, and newer. The installer checks it too; here it is said in words, before that. */
    fun check(ctx: Context, apk: File) {
        val pm = ctx.packageManager
        val new = packageOf(pm, apk) ?: throw Refused("הקובץ שהורד פגום")
        @Suppress("DEPRECATION")
        val old = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES)
        if (new.packageName != ctx.packageName) throw Refused("הקובץ שהורד הוא של אפליקציה אחרת")
        if (keys(new).isEmpty() || keys(new) != keys(old)) throw Refused("הקובץ שהורד לא חתום באותו מפתח")
        if (code(new) <= code(old)) throw Refused("הקובץ שהורד אינו חדש יותר מהגרסה המותקנת")
        android.util.Log.i("hegyon", "[hegyon] update: ${code(old)} to ${code(new)}, checked")
    }

    @Suppress("DEPRECATION")
    private fun packageOf(pm: PackageManager, f: File): PackageInfo? = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNATURES)
    @Suppress("DEPRECATION")
    private fun keys(p: PackageInfo): Set<String> = p.signatures.orEmpty().mapNotNull { it?.toCharsString() }.toSet()
    @Suppress("DEPRECATION")
    private fun code(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
}

/** Hands the downloaded file to the phone's installer (from Android 7, which takes no paths of files). */
class ApkProvider : ContentProvider() {
    override fun onCreate() = true

    private fun file(uri: Uri): File {
        val name = uri.lastPathSegment.orEmpty()
        val f = File(Updater.dir(context!!), name)
        if ('/' in name || ".." in name || !name.endsWith(".apk") || !f.isFile) throw FileNotFoundException(uri.toString())
        return f
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor = ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    override fun getType(uri: Uri) = "application/vnd.android.package-archive"
    override fun query(uri: Uri, columns: Array<String>?, where: String?, args: Array<String>?, order: String?): android.database.Cursor? {
        val f = runCatching { file(uri) }.getOrNull() ?: return null
        return android.database.MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply { addRow(arrayOf<Any>(f.name, f.length())) }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, where: String?, args: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<String>?) = 0
}
