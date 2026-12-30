package com.plume.launcher.data

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserManager
import android.provider.CalendarContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.plume.launcher.engine.AgendaMath
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZoneId
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

fun Context.hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

// ------------------------------------------------------------------------------- Notifications

/**
 * Écoute les notifications pour compter les messages non lus par appli
 * (Gmail, WhatsApp…). Seul le nombre est utilisé : le contenu n'est jamais lu.
 */
class PlumeNotificationListener : NotificationListenerService() {
    private val handler = Handler(Looper.getMainLooper())
    private var waiting = false

    override fun onListenerConnected() = refresh()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = refreshSoon()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refreshSoon()
    override fun onListenerDisconnected() {
        handler.removeCallbacksAndMessages(null)
        waiting = false
        NotificationCounts.update(emptyMap())
    }

    /** Un téléchargement ou une minuterie change sa notification plusieurs fois par seconde : une seule lecture pour tout le lot. */
    private fun refreshSoon() {
        if (waiting) return
        waiting = true
        handler.postDelayed({ waiting = false; refresh() }, 300)
    }

    private fun refresh() {
        val list = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationCounts.update(
            // Les résumés de groupe (« 3 nouveaux messages ») doublonneraient le compte.
            list.filter {
                it.isClearable && !it.isOngoing && it.packageName != packageName &&
                    it.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY == 0
            }
                .groupingBy { idOf(it) }.eachCount()
        )
    }

    /** Même identifiant que dans la liste des apps : « paquet@profil » pour une app double. */
    private fun idOf(sbn: StatusBarNotification): String = if (sbn.user == Process.myUserHandle()) sbn.packageName
    else sbn.packageName + "@" + getSystemService(UserManager::class.java).getSerialNumberForUser(sbn.user)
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
    /** Première heure où la pluie est probable, dans les douze à venir. */
    val rainHour: Int? = null,
)

/** Un lieu pour la météo : la ville choisie, la position du téléphone ou Paris par défaut. */
data class Place(val name: String, val lat: Double, val lon: Double)

/** Météo via Open-Meteo (gratuit, sans compte). Position arrondie à ~10 km pour la vie privée. */
object WeatherRepository {
    /** Affichée tant que l'utilisateur n'a ni choisi sa ville ni donné sa position. */
    private val PARIS = Place("Paris (par défaut)", 48.9, 2.4)
    fun isDefault(w: Weather) = w.place == PARIS.name
    private const val RAIN_LIKELY = 50
    private const val FRESH_MS = 30 * 60_000L
    private const val STALE_MS = 3 * 3_600_000L

    private class Cached(val at: Long, val place: Place, val weather: Weather)
    @Volatile private var cache: Cached? = null

    /** Dernière météo connue (3 h maximum), pour l'afficher sans attendre le réseau. */
    fun last(context: Context, city: Place?): Weather? {
        val c = cache ?: readFile(context)?.also { cache = it } ?: return null
        return c.weather.takeIf { System.currentTimeMillis() - c.at in 0 until STALE_MS && (city == null || city == c.place) }
    }

    /** Météo du moment ; [city] = ville choisie à la main (null = là où tu es). null = pas de réseau. */
    suspend fun fetch(context: Context, city: Place?): Weather? = withContext(Dispatchers.IO) {
        val place = city ?: here(context) ?: PARIS
        cache?.let { c -> if (c.place == place && System.currentTimeMillis() - c.at in 0 until FRESH_MS) return@withContext c.weather }
        runCatching {
            val json = get(
                "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                    "&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,precipitation_probability" +
                    "&daily=temperature_2m_max,temperature_2m_min&forecast_days=2&timezone=auto"
            )
            val c = Cached(System.currentTimeMillis(), place, parse(json, place.name))
            cache = c
            writeFile(context, c, json)
            c.weather
        }.onFailure { android.util.Log.w("Plume", "météo", it) }.getOrNull()
    }

    /** Une ville trouvée par son nom : où elle est, et son fuseau horaire. */
    data class City(val place: Place, val zone: String)

    /** Villes correspondant à [name], pour choisir la sienne. */
    suspend fun searchCity(name: String): List<City> = withContext(Dispatchers.IO) {
        if (name.trim().length < 2) return@withContext emptyList()
        val q = java.net.URLEncoder.encode(name.trim(), "UTF-8")
        val res = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=8&language=fr&format=json")).optJSONArray("results")
        (0 until (res?.length() ?: 0)).map { i ->
            val o = res!!.getJSONObject(i)
            val region = listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() && it != o.getString("name") }
            City(Place((listOf(o.getString("name")) + region).joinToString(", "), round1(o.getDouble("latitude")), round1(o.getDouble("longitude"))), o.optString("timezone"))
        }.distinct()
    }

    private fun round1(v: Double) = Math.round(v * 10) / 10.0

    private fun get(url: String): String {
        val con = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 8000; readTimeout = 8000 }
        return try { con.inputStream.bufferedReader().use { it.readText() } } finally { con.disconnect() }
    }

    /** Position approximative du téléphone ; null si elle n'est pas autorisée ou inconnue. */
    private suspend fun here(context: Context): Place? {
        if (!context.hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        @Suppress("MissingPermission")
        val known = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        val recent = known?.takeIf { System.currentTimeMillis() - it.time < STALE_MS }
        val loc = recent ?: current(context, lm) ?: known ?: return null
        return Place("Ici", round1(loc.latitude), round1(loc.longitude))
    }

    /** Demande une position au réseau quand la dernière connue est trop vieille (Android 11+). */
    @Suppress("MissingPermission")
    private suspend fun current(context: Context, lm: LocationManager): Location? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return null
        return withTimeoutOrNull(10_000) {
            suspendCancellableCoroutine { cont ->
                val cancel = CancellationSignal()
                cont.invokeOnCancellation { cancel.cancel() }
                runCatching {
                    lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, cancel, context.mainExecutor) { if (cont.isActive) cont.resume(it) }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
    }

    internal fun parse(json: String, place: String): Weather {
        val o = JSONObject(json)
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        val hourly = o.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        val temps = hourly.getJSONArray("temperature_2m")
        fun deg(v: Double) = Math.round(v).toInt()
        // Heure du lieu, pas celle du téléphone : elles diffèrent pour une ville lointaine.
        val now = cur.getString("time").take(13)
        fun hour(i: Int) = times.getString(i).substring(11, 13).toInt()
        val coming = (0 until times.length()).filter { times.getString(it).take(13) > now }
        val next = coming.take(6).map { hour(it) to deg(temps.getDouble(it)) }
        val rain = hourly.optJSONArray("precipitation_probability")
        return Weather(
            place, deg(cur.getDouble("temperature_2m")), cur.getInt("weather_code"),
            deg(daily.getJSONArray("temperature_2m_min").getDouble(0)), deg(daily.getJSONArray("temperature_2m_max").getDouble(0)),
            cur.optInt("is_day", 1) == 1, next,
            coming.take(12).firstOrNull { (rain?.optInt(it) ?: 0) >= RAIN_LIKELY }?.let(::hour),
        )
    }

    private fun file(context: Context) = File(context.cacheDir, "weather.json")

    private fun writeFile(context: Context, c: Cached, json: String) {
        val o = JSONObject().put("at", c.at).put("name", c.place.name).put("lat", c.place.lat).put("lon", c.place.lon).put("data", json)
        runCatching { file(context).writeText(o.toString()) }
    }

    private fun readFile(context: Context): Cached? = runCatching {
        val o = JSONObject(file(context).takeIf { it.exists() }?.readText() ?: return null)
        val place = Place(o.getString("name"), o.getDouble("lat"), o.getDouble("lon"))
        Cached(o.getLong("at"), place, parse(o.getString("data"), place.name))
    }.getOrNull()
}

// ------------------------------------------------------------------------------- Agenda

data class CalEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val color: Int)

object CalendarRepository {
    /** Comme dans l'appli Agenda : ni les agendas décochés, ni les invitations refusées. */
    private const val SHOWN = "${CalendarContract.Instances.VISIBLE} = 1 AND " +
        "(${CalendarContract.Instances.SELF_ATTENDEE_STATUS} IS NULL OR ${CalendarContract.Instances.SELF_ATTENDEE_STATUS} != ${CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED})"

    fun upcoming(context: Context, max: Int = 4): List<CalEvent>? {
        if (!context.hasPermission(Manifest.permission.READ_CALENDAR)) return null
        val now = System.currentTimeMillis()
        // On part de la veille : les journées entières sont enregistrées en heure UTC.
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
            .appendPath((now - 86_400_000L).toString()).appendPath((now + 7L * 86_400_000).toString()).build()
        val proj = arrayOf(
            CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR, CalendarContract.Instances.EVENT_ID,
        )
        val zone = ZoneId.systemDefault()
        return runCatching {
            context.contentResolver.query(uri, proj, SHOWN, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                val out = mutableListOf<CalEvent>()
                while (c.moveToNext() && out.size < max) {
                    val e = CalEvent(c.getLong(5), c.getString(0)?.ifBlank { null } ?: "(sans titre)", c.getLong(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4))
                    if (!AgendaMath.isOver(e.end, e.allDay, now, zone)) out += e
                }
                out
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }
}
