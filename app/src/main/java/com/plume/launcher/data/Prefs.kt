package com.plume.launcher.data

import android.content.Context
import com.plume.launcher.engine.StepMath
import com.plume.launcher.engine.WorldCity
import com.plume.launcher.engine.WorldClocks
import com.plume.launcher.model.Answers
import com.plume.launcher.model.AppFolder
import com.plume.launcher.model.BadgeStyle
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.Customization
import com.plume.launcher.model.Density
import com.plume.launcher.model.DockStyle
import com.plume.launcher.model.DrawerPrefs
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.Gesture
import com.plume.launcher.model.GestureAction
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.IconColors
import com.plume.launcher.model.IconShape
import com.plume.launcher.model.Interest
import com.plume.launcher.model.Style
import com.plume.launcher.model.ThemeMode
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.model.WidgetType
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("plume_launcher", Context.MODE_PRIVATE)

    val hasAnswers: Boolean get() = sp.getBoolean("onboarded", false)

    private val secrets = SecretStore(context)

    /**
     * Clé d'API Claude du chat de design (vide = interprète local hors-ligne).
     * Le déchiffrement prend quelques millisecondes : à lire hors du fil principal.
     */
    var aiKey: String
        get() {
            // Anciennes versions : la clé était en clair ici, on la déplace dans le coffre.
            sp.getString("ai_key", null)?.let { old ->
                secrets.put("ai_key", old)
                secrets.prefs.edit().putBoolean("ai_key_ok", sp.getBoolean("ai_key_ok", false)).apply()
                sp.edit().remove("ai_key").remove("ai_key_ok").apply()
            }
            return secrets.get("ai_key")
        }
        set(v) {
            secrets.put("ai_key", v.trim())
            secrets.prefs.edit().putBoolean("ai_key_ok", false).apply()
        }

    /** La clé a été vérifiée auprès de Claude (les clés d'anciennes versions ne l'étaient pas). */
    var aiKeyVerified: Boolean
        get() = secrets.prefs.getBoolean("ai_key_ok", false)
        set(v) = secrets.prefs.edit().putBoolean("ai_key_ok", v).apply()

    /** Ville choisie pour la météo (null = la position du téléphone). */
    var weatherCity: Place?
        get() = sp.getString("weather_city", null)?.split('|')?.let { p ->
            runCatching { Place(p[0], p[1].toDouble(), p[2].toDouble()) }.getOrNull()
        }
        set(v) = sp.edit().putString("weather_city", v?.let { "${it.name.replace('|', ' ')}|${it.lat}|${it.lon}" }).apply()

    /** Raccourcis et widgets acceptés pendant que l'accueil était fermé, à poser dès son retour (« widget:12 » ou un identifiant d'app). */
    var toPlace: List<String>
        get() = sp.getString("to_place", null)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()
        set(v) = sp.edit().putString("to_place", v.joinToString("\n").ifEmpty { null }).apply()

    /** Dernière luminosité connue du fond du téléphone : l'accueil a les bonnes couleurs dès son ouverture. */
    var wallpaperDark: Boolean?
        get() = if (sp.contains("phone_wallpaper_dark")) sp.getBoolean("phone_wallpaper_dark", true) else null
        set(v) = sp.edit().apply { if (v == null) remove("phone_wallpaper_dark") else putBoolean("phone_wallpaper_dark", v) }.apply()

    /** Fond sombre ou clair : celui pour lequel les couleurs de la création libre sont faites (null = pas encore noté). */
    var canvasDark: Boolean?
        get() = if (sp.contains("canvas_dark")) sp.getBoolean("canvas_dark", true) else null
        set(v) = sp.edit().apply { if (v == null) remove("canvas_dark") else putBoolean("canvas_dark", v) }.apply()

    /** L'invitation à mettre Plume par défaut a été refermée. */
    var defaultHomeAsked: Boolean
        get() = sp.getBoolean("default_home_asked", false)
        set(v) = sp.edit().putBoolean("default_home_asked", v).apply()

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
            fun strings(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } } ?: emptyMap()
            Customization(
                layout = enum("layout", HomeLayout.entries.toTypedArray()),
                accent = if (o.has("accent")) o.getInt("accent") else null,
                font = enum("font", FontStyle.entries.toTypedArray()),
                iconShape = enum("iconShape", IconShape.entries.toTypedArray()),
                iconPack = str("iconPack"),
                iconSize = if (o.has("iconSize")) o.getDouble("iconSize").toFloat() else null,
                showLabels = if (o.has("showLabels")) o.getBoolean("showLabels") else null,
                // Avant : un simple « noir et blanc » oui ou non.
                iconColors = enum("iconColors", IconColors.entries.toTypedArray())
                    ?: if (o.has("monochrome")) (if (o.getBoolean("monochrome")) IconColors.GRAY else IconColors.ORIGINAL) else null,
                columns = if (o.has("columns")) o.getInt("columns") else null,
                clock = enum("clock", ClockStyle.entries.toTypedArray()),
                clockSize = if (o.has("clockSize")) o.getDouble("clockSize").toFloat() else null,
                dock = enum("dock", DockStyle.entries.toTypedArray()),
                glass = if (o.has("glass")) o.getDouble("glass").toFloat() else null,
                corner = if (o.has("corner")) o.getInt("corner") else null,
                effects = enum("effects", EffectLevel.entries.toTypedArray()) ?: EffectLevel.MAX,
                pinned = list("pinned"),
                homeManual = o.optBoolean("homeManual"),
                dockPinned = list("dockPinned"),
                dockManual = o.optBoolean("dockManual"),
                drawer = o.optJSONObject("drawer")?.let { d ->
                    DrawerPrefs(
                        asList = d.optBoolean("asList"),
                        keyboard = d.optBoolean("keyboard"),
                        suggestions = d.optBoolean("suggestions", true),
                        contacts = d.optBoolean("contacts"),
                    )
                } ?: DrawerPrefs(),
                oneHanded = if (o.has("oneHanded")) o.getBoolean("oneHanded") else null,
                rotates = o.optBoolean("rotates"),
                hidden = list("hidden").toSet(),
                paused = list("paused").toSet(),
                widgetsOff = list("widgetsOff").mapNotNull(::widget).toSet(),
                widgetOrder = list("widgetOrder").mapNotNull(::widget),
                appWidgets = o.optJSONArray("appWidgets")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
                appWidgetHeights = strings("appWidgetHeights").mapNotNull { (id, dp) -> id.toIntOrNull()?.let { it to (dp.toIntOrNull() ?: return@mapNotNull null) } }.toMap(),
                renamed = strings("renamed"),
                icons = strings("icons"),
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
        c.iconColors?.let { o.put("iconColors", it.name) }
        c.columns?.let { o.put("columns", it) }
        c.clock?.let { o.put("clock", it.name) }
        c.clockSize?.let { o.put("clockSize", it.toDouble()) }
        c.dock?.let { o.put("dock", it.name) }
        c.glass?.let { o.put("glass", it.toDouble()) }
        c.corner?.let { o.put("corner", it) }
        o.put("effects", c.effects.name)
        o.put("pinned", JSONArray(c.pinned))
        o.put("homeManual", c.homeManual)
        o.put("dockPinned", JSONArray(c.dockPinned))
        o.put("dockManual", c.dockManual)
        o.put("drawer", JSONObject().put("asList", c.drawer.asList).put("keyboard", c.drawer.keyboard).put("suggestions", c.drawer.suggestions).put("contacts", c.drawer.contacts))
        c.oneHanded?.let { o.put("oneHanded", it) }
        o.put("rotates", c.rotates)
        o.put("hidden", JSONArray(c.hidden.toList()))
        o.put("paused", JSONArray(c.paused.toList()))
        o.put("widgetsOff", JSONArray(c.widgetsOff.map { it.name }))
        o.put("widgetOrder", JSONArray(c.widgetOrder.map { it.name }))
        o.put("renamed", JSONObject(c.renamed as Map<*, *>))
        o.put("icons", JSONObject(c.icons as Map<*, *>))
        o.put("appWidgets", JSONArray(c.appWidgets))
        o.put("appWidgetHeights", JSONObject(c.appWidgetHeights.entries.associate { it.key.toString() to it.value } as Map<*, *>))
        o.put("folders", JSONArray(c.folders.map { f -> JSONObject().put("id", f.id).put("name", f.name).put("apps", JSONArray(f.apps)) }))
        o.put("badges", c.badges.name)
        o.put("gestures", JSONObject(c.gestures.entries.associate { it.key.name to it.value.name } as Map<*, *>))
        o.put("gestureApps", JSONObject(c.gestureApps.entries.associate { it.key.name to it.value } as Map<*, *>))
        sp.edit().putString("custom", o.toString()).apply()
    }

    private fun loadSteps(): StepMath.State? = if (!sp.contains("steps_counter")) null
    else StepMath.State(sp.getLong("steps_epoch_day", 0), sp.getLong("steps_counter", 0), sp.getInt("steps_count", 0))

    /** Pas du jour d'après le compteur matériel (voir [StepMath]). */
    fun stepsToday(counter: Long): Int {
        val state = StepMath.update(loadSteps(), counter, LocalDate.now().toEpochDay())
        sp.edit().putLong("steps_epoch_day", state.day).putLong("steps_counter", state.counter).putInt("steps_count", state.steps).apply()
        return state.steps
    }

    /** Derniers pas connus aujourd'hui, sans interroger le capteur. */
    fun lastSteps(): Int = StepMath.today(loadSteps(), LocalDate.now().toEpochDay())

    var note: String
        get() = sp.getString("note", "") ?: ""
        set(v) = sp.edit().putString("note", v).apply()

    /** Objectif de pas par jour. */
    var stepGoal: Int
        get() = sp.getInt("step_goal", StepMath.GOAL)
        set(v) = sp.edit().putInt("step_goal", v).apply()

    /** Villes du widget « Horloges du monde ». */
    var worldClocks: List<WorldCity>
        get() = sp.getString("world_clocks", null)?.let(WorldClocks::parse) ?: WorldClocks.DEFAULT
        set(v) = sp.edit().putString("world_clocks", WorldClocks.format(v)).apply()

    private fun widget(name: String): WidgetType? = WidgetType.entries.firstOrNull { it.name == name }

    private inline fun <T> enumSet(raw: String?, parse: (String) -> T): Set<T> =
        raw.orEmpty().split(',').filter { it.isNotBlank() }
            .mapNotNull { runCatching { parse(it) }.getOrNull() }.toSet()
}
