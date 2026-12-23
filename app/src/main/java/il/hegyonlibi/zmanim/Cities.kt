package il.hegyonlibi.zmanim

import com.kosherjava.zmanim.util.GeoLocation
import java.util.TimeZone

/** A city whose times the app knows: [id] is what the settings keep, [height] is in metres above the sea. */
class City(val id: String, val name: String, val latitude: Double, val longitude: Double, val height: Double, val zone: String) {
    val israel get() = zone == ISRAEL

    /** Minutes before sunset. */
    val candles: Int get() = if (id == JERUSALEM) 40 else if (israel) 30 else 18

    /** A new one each time: KosherJava may change what it is given. */
    fun geo() = GeoLocation(name, latitude, longitude, height, TimeZone.getTimeZone(zone))

    companion object {
        const val JERUSALEM = "jerusalem"
        private const val ISRAEL = "Asia/Jerusalem"
    }
}

object Cities {
    /**
     * Name, id, latitude, longitude, height, time zone. Made by tools/data/cities.js from GeoNames (CC BY 4.0).
     * The height counts for sunrise and sunset in ארץ ישראל, and is not kept for other places.
     */
    private const val TABLE = """
ירושלים | jerusalem | 31.7690 | 35.2163 | 786 | Asia/Jerusalem
אלעד | elad | 32.0522 | 34.9511 | 150 | Asia/Jerusalem
אשדוד | ashdod | 31.7921 | 34.6497 | 27 | Asia/Jerusalem
אשקלון | ashkelon | 31.6693 | 34.5715 | 42 | Asia/Jerusalem
באר שבע | beer_sheva | 31.2518 | 34.7913 | 285 | Asia/Jerusalem
בית שמש | beit_shemesh | 31.7307 | 34.9929 | 282 | Asia/Jerusalem
ביתר עילית | beitar_illit | 31.6978 | 35.1156 | 700 | Asia/Jerusalem
בני ברק | bnei_brak | 32.0807 | 34.8338 | 51 | Asia/Jerusalem
חיפה | haifa | 32.8184 | 34.9885 | 40 | Asia/Jerusalem
טבריה | tiberias | 32.7922 | 35.5312 | 0 | Asia/Jerusalem
מודיעין עילית | modiin_illit | 31.9322 | 35.0442 | 319 | Asia/Jerusalem
נתיבות | netivot | 31.4230 | 34.5891 | 151 | Asia/Jerusalem
נתניה | netanya | 32.3329 | 34.8599 | 38 | Asia/Jerusalem
פתח תקווה | petah_tikva | 32.0871 | 34.8875 | 54 | Asia/Jerusalem
צפת | safed | 32.9646 | 35.4960 | 779 | Asia/Jerusalem
קרית גת | kiryat_gat | 31.6100 | 34.7642 | 133 | Asia/Jerusalem
רחובות | rehovot | 31.8942 | 34.8120 | 47 | Asia/Jerusalem
רעננה | raanana | 32.1836 | 34.8739 | 49 | Asia/Jerusalem
תל אביב | tel_aviv | 32.0809 | 34.7806 | 15 | Asia/Jerusalem
אנטוורפן | antwerp | 51.2205 | 4.4003 | 0 | Europe/Brussels
בואנוס איירס | buenos_aires | -34.6131 | -58.3772 | 0 | America/Argentina/Buenos_Aires
טורונטו | toronto | 43.7001 | -79.4163 | 0 | America/Toronto
יוהנסבורג | johannesburg | -26.2023 | 28.0436 | 0 | Africa/Johannesburg
לונדון | london | 51.5085 | -0.1257 | 0 | Europe/London
לוס אנג'לס | los_angeles | 34.0522 | -118.2437 | 0 | America/Los_Angeles
לייקווד | lakewood | 40.0979 | -74.2176 | 0 | America/New_York
מונטריאול | montreal | 45.5088 | -73.5878 | 0 | America/Toronto
מונסי | monsey | 41.1112 | -74.0685 | 0 | America/New_York
מוסקבה | moscow | 55.7522 | 37.6156 | 0 | Europe/Moscow
מיאמי | miami | 25.7743 | -80.1937 | 0 | America/New_York
מלבורן | melbourne | -37.8140 | 144.9633 | 0 | Australia/Melbourne
מנצ'סטר | manchester | 53.4809 | -2.2374 | 0 | Europe/London
ניו יורק | new_york | 40.7143 | -74.0060 | 0 | America/New_York
פריז | paris | 48.8534 | 2.3488 | 0 | Europe/Paris
שיקגו | chicago | 41.8500 | -87.6500 | 0 | America/Chicago
"""

    val all: List<City> = TABLE.trim().lines().map { line ->
        val (name, id, latitude, longitude, rest) = line.split(" | ", limit = 5)
        val (height, zone) = rest.split(" | ")
        City(id, name, latitude.toDouble(), longitude.toDouble(), height.toDouble(), zone)
    }
    private val byId = all.associateBy { it.id }

    /** The city of the settings; ירושלים when there is none by that name. */
    fun find(id: String): City = byId[id] ?: byId.getValue(City.JERUSALEM)
}
