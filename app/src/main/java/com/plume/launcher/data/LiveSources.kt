package com.plume.launcher.data

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.provider.CalendarContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

fun Context.hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

// ------------------------------------------------------------------------------- Notifications

/**
 * Écoute les notifications pour compter les messages non lus par appli
 * (Gmail, WhatsApp…). Seul le nombre est utilisé : le contenu n'est jamais lu.
 */
class PlumeNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refresh()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()
    override fun onListenerDisconnected() { NotificationCounts.update(emptyMap()) }

    private fun refresh() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationCounts.update(
            // Les résumés de groupe (« 3 nouveaux messages ») doublonneraient le compte.
            list.filter {
                it.isClearable && !it.isOngoing && it.packageName != packageName &&
                    it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0
            }
                .groupingBy { it.packageName }.eachCount()
        )
    }
}

object NotificationCounts {
    private val state = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = state
    fun update(m: Map<String, Int>) { state.value = m }

    fun isEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, PlumeNotificationListener::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, ignoreCase = true) }
    }
}

// ------------------------------------------------------------------------------- Météo

data class Weather(
    val place: String,
    val temp: Int,
    val code: Int,
    val min: Int,
    val max: Int,
    val isDay: Boolean,
    val hourly: List<Pair<Int, Int>>, // (heure, température) des prochaines heures
)

/** Météo via Open-Meteo (gratuit, sans compte). Position arrondie à ~10 km pour la vie privée. */
object WeatherRepository {
    private var cache: Pair<Long, Weather>? = null

    fun fetch(context: Context): Weather? {
        cache?.let { (t, w) -> if (System.currentTimeMillis() - t < 30 * 60_000) return w }
        var lat = 48.86
        var lon = 2.35
        var place = "Paris (par défaut)"
        if (context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            val lm = context.getSystemService(LocationManager::class.java)
            @Suppress("MissingPermission")
            val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
            if (loc != null) {
                lat = Math.round(loc.latitude * 10) / 10.0
                lon = Math.round(loc.longitude * 10) / 10.0
                place = "Ici"
            }
        }
        return runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code,is_day&hourly=temperature_2m" +
                    "&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto"
            )
            val con = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
            val o = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val cur = o.getJSONObject("current")
            val daily = o.getJSONObject("daily")
            val hourly = o.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val nowHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val next = (0 until times.length()).map { i -> times.getString(i).substring(11, 13).toInt() to temps.getDouble(i).toInt() }
                .drop(nowHour + 1).take(6)
            Weather(
                place, cur.getDouble("temperature_2m").toInt(), cur.getInt("weather_code"),
                daily.getJSONArray("temperature_2m_min").getDouble(0).toInt(),
                daily.getJSONArray("temperature_2m_max").getDouble(0).toInt(),
                cur.optInt("is_day", 1) == 1, next,
            )
        }.getOrNull()?.also { cache = System.currentTimeMillis() to it }
    }
}

// ------------------------------------------------------------------------------- Agenda

data class CalEvent(val title: String, val begin: Long, val allDay: Boolean, val color: Int)

object CalendarRepository {
    fun upcoming(context: Context, max: Int = 4): List<CalEvent>? {
        if (!context.hasPermission(Manifest.permission.READ_CALENDAR)) return null
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath(now.toString()).appendPath((now + 7L * 86_400_000).toString()).build()
        val proj = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR,
        )
        return runCatching {
            context.contentResolver.query(uri, proj, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                val out = mutableListOf<CalEvent>()
                while (c.moveToNext() && out.size < max) {
                    out += CalEvent(c.getString(0) ?: "(sans titre)", c.getLong(1), c.getInt(2) == 1, c.getInt(3))
                }
                out
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
