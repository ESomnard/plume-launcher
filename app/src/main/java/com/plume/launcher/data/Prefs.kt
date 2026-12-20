package com.plume.launcher.data

import android.content.Context
import com.plume.launcher.model.Answers
import com.plume.launcher.model.Density
import com.plume.launcher.model.Interest
import com.plume.launcher.model.Style
import com.plume.launcher.model.ThemeMode
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.BadgeStyle
import com.plume.launcher.model.Gesture
import com.plume.launcher.model.GestureAction
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("plume_launcher", Context.MODE_PRIVATE)

    val hasAnswers: Boolean get() = sp.getBoolean("onboarded", false)

    /** Clé d'API Claude du chat de design (vide = interprète local hors-ligne). */
    var aiKey: String
        get() = sp.getString("ai_key", "") ?: ""
        set(v) = sp.edit().putString("ai_key", v.trim()).putBoolean("ai_key_ok", false).apply()

    /** La clé a été vérifiée auprès de Claude (les clés d'anciennes versions ne l'étaient pas). */
    var aiKeyVerified: Boolean
        get() = sp.getBoolean("ai_key_ok", false)
        set(v) = sp.edit().putBoolean("ai_key_ok", v).apply()

    fun loadAnswers(): Answers = Answers(
        name = sp.getString("name", "") ?: "",
        interests = enumSet(sp.getString("interests", "")) { Interest.valueOf(it) },
        style = runCatching { Style.valueOf(sp.getString("style", "AUTO")!!) }.getOrDefault(Style.AUTO),
        themeMode = runCatching { ThemeMode.valueOf(sp.getString("theme", "SYSTEM")!!) }.getOrDefault(ThemeMode.SYSTEM),
        leftHanded = sp.getBoolean("left", false),
        density = runCatching { Density.valueOf(sp.getString("density", "AIRY")!!) }.getOrDefault(Density.AIRY),
        widgets = enumSet(sp.getString("widgets", "CLOCK,SUGGESTIONS")) { WidgetType.valueOf(it) },
        focusMode = sp.getBoolean("focus", false),
        photoLayout = sp.getBoolean("photo_layout", true),
        wallpaper = sp.getString("wallpaper", null)?.let { w -> runCatching { WallpaperStyle.valueOf(w) }.getOrNull() },
    )

    fun saveAnswers(a: Answers) {
        sp.edit()
            .putBoolean("onboarded", true)
            .putString("name", a.name)
            .putString("interests", a.interests.joinToString(",") { it.name })
            .putString("style", a.style.name)
            .putString("theme", a.themeMode.name)
            .putBoolean("left", a.leftHanded)
            .putString("density", a.density.name)
            .putString("widgets", a.widgets.joinToString(",") { it.name })
            .putBoolean("focus", a.focusMode)
            .putString("wallpaper", a.wallpaper?.name)
            .putBoolean("photo_layout", a.photoLayout)
            .apply()
    }

    var photoAnalysis: String?
        get() = sp.getString("photo_analysis", null)
        set(v) = sp.edit().putString("photo_analysis", v).apply()

    /** Réglages faits à la main dans le Studio, stockés en JSON. */
    fun loadCustom(): Customization {
        val raw = sp.getString("custom", null) ?: return Customization()
        return runCatching {
            val o = JSONObject(raw)
            fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.getString(k) else null
            fun <E : Enum<E>> enum(k: String, values: Array<E>) = str(k)?.let { v -> values.firstOrNull { it.name == v } }
            fun list(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            Customization(
                layout = enum("layout", HomeLayout.entries.toTypedArray()),
                accent = if (o.has("accent")) o.getInt("accent") else null,
                font = enum("font", FontStyle.entries.toTypedArray()),
                iconShape = enum("iconShape", IconShape.entries.toTypedArray()),
                iconPack = str("iconPack"),
                iconSize = if (o.has("iconSize")) o.getDouble("iconSize").toFloat() else null,
                showLabels = if (o.has("showLabels")) o.getBoolean("showLabels") else null,
                monochrome = if (o.has("monochrome")) o.getBoolean("monochrome") else null,
                columns = if (o.has("columns")) o.getInt("columns") else null,
                clock = enum("clock", ClockStyle.entries.toTypedArray()),
                clockSize = if (o.has("clockSize")) o.getDouble("clockSize").toFloat() else null,
                dock = enum("dock", DockStyle.entries.toTypedArray()),
                glass = if (o.has("glass")) o.getDouble("glass").toFloat() else null,
                corner = if (o.has("corner")) o.getInt("corner") else null,
                effects = enum("effects", EffectLevel.entries.toTypedArray()) ?: EffectLevel.MAX,
                pinned = list("pinned"),
                dockPinned = list("dockPinned"),
                hidden = list("hidden").toSet(),
                appWidgets = o.optJSONArray("appWidgets")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
                renamed = o.optJSONObject("renamed")?.let { r -> r.keys().asSequence().associateWith { r.getString(it) } } ?: emptyMap(),
                folders = o.optJSONArray("folders")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        val f = a.optJSONObject(i) ?: return@mapNotNull null
                        val apps = f.optJSONArray("apps")?.let { x -> (0 until x.length()).map { x.getString(it) } } ?: emptyList()
                        if (apps.isEmpty()) null else AppFolder(f.optString("id"), f.optString("name", "Dossier"), apps)
                    }
                } ?: emptyList(),
                badges = enum("badges", BadgeStyle.entries.toTypedArray()) ?: BadgeStyle.DOT,
                gestures = o.optJSONObject("gestures")?.let { g ->
                    g.keys().asSequence().mapNotNull { k ->
                        val gesture = Gesture.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                        val action = GestureAction.entries.firstOrNull { it.name == g.getString(k) } ?: return@mapNotNull null
                        gesture to action
                    }.toMap()
                } ?: emptyMap(),
                gestureApps = o.optJSONObject("gestureApps")?.let { g ->
                    g.keys().asSequence().mapNotNull { k -> Gesture.entries.firstOrNull { it.name == k }?.let { it to g.getString(k) } }.toMap()
                } ?: emptyMap(),
            )
        }.getOrDefault(Customization())
    }

    fun saveCustom(c: Customization) {
        val o = JSONObject()
        c.layout?.let { o.put("layout", it.name) }
        c.accent?.let { o.put("accent", it) }
        c.font?.let { o.put("font", it.name) }
        c.iconShape?.let { o.put("iconShape", it.name) }
        c.iconPack?.let { o.put("iconPack", it) }
        c.iconSize?.let { o.put("iconSize", it.toDouble()) }
        c.showLabels?.let { o.put("showLabels", it) }
        c.monochrome?.let { o.put("monochrome", it) }
        c.columns?.let { o.put("columns", it) }
        c.clock?.let { o.put("clock", it.name) }
        c.clockSize?.let { o.put("clockSize", it.toDouble()) }
        c.dock?.let { o.put("dock", it.name) }
        c.glass?.let { o.put("glass", it.toDouble()) }
        c.corner?.let { o.put("corner", it) }
        o.put("effects", c.effects.name)
        o.put("pinned", JSONArray(c.pinned))
        o.put("dockPinned", JSONArray(c.dockPinned))
        o.put("hidden", JSONArray(c.hidden.toList()))
        o.put("renamed", JSONObject(c.renamed as Map<*, *>))
        o.put("appWidgets", JSONArray(c.appWidgets))
        o.put("folders", JSONArray(c.folders.map { f -> JSONObject().put("id", f.id).put("name", f.name).put("apps", JSONArray(f.apps)) }))
        o.put("badges", c.badges.name)
        o.put("gestures", JSONObject(c.gestures.entries.associate { it.key.name to it.value.name } as Map<*, *>))
        o.put("gestureApps", JSONObject(c.gestureApps.entries.associate { it.key.name to it.value } as Map<*, *>))
        sp.edit().putString("custom", o.toString()).apply()
    }

    /** Pas du jour à partir du compteur matériel (cumulé depuis le démarrage du téléphone). */
    fun stepsToday(counter: Long): Int {
        val day = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR)
        var base = sp.getLong("steps_base", -1)
        if (sp.getInt("steps_day", -1) != day || base < 0 || counter < base) {
            base = counter
            sp.edit().putInt("steps_day", day).putLong("steps_base", base).apply()
        }
        val steps = (counter - base).toInt()
        sp.edit().putInt("steps_last", steps).apply()
        return steps
    }

    fun lastSteps(): Int = sp.getInt("steps_last", 0)

    var note: String
        get() = sp.getString("note", "") ?: ""
        set(v) = sp.edit().putString("note", v).apply()

    private inline fun <T> enumSet(raw: String?, parse: (String) -> T): Set<T> =
        raw.orEmpty().split(',').filter { it.isNotBlank() }
            .mapNotNull { runCatching { parse(it) }.getOrNull() }.toSet()
}
