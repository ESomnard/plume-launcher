package com.plume.launcher.data

import android.content.Context
import com.plume.launcher.engine.DesignPatch
import com.plume.launcher.engine.Theme
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Thèmes que l'utilisateur a enregistrés depuis le Studio. */
class ThemeStore(context: Context) {
    private val sp = context.getSharedPreferences("plume_launcher", Context.MODE_PRIVATE)

    fun load(): List<Theme> = runCatching {
        val all = JSONArray(sp.getString("themes", "[]"))
        (0 until all.length()).mapNotNull { i -> runCatching { ThemeCodec.fromJson(all.getJSONObject(i)) }.getOrNull() }
    }.getOrDefault(emptyList())

    fun save(themes: List<Theme>) = sp.edit().putString("themes", JSONArray(themes.map(ThemeCodec::toJson)).toString()).apply()
}

/** Thème ⇄ texte : pour l'enregistrer, ou l'envoyer à quelqu'un par message. */
object ThemeCodec {
    private const val PREFIX = "plume-theme:"
    private const val MAX_NAME = 40
    private val code = Regex(Regex.escape(PREFIX) + "([A-Za-z0-9_-]{8,4000})")

    fun toJson(t: Theme): JSONObject = JSONObject().apply {
        val p = t.patch
        put("name", t.label)
        put("emoji", t.emoji)
        p.layout?.let { put("layout", it.name) }
        p.wallpaper?.let { put("wallpaper", it.name) }
        p.accent?.let { put("accent", "#%06X".format(it and 0xFFFFFF)) }
        p.font?.let { put("font", it.name) }
        p.iconShape?.let { put("iconShape", it.name) }
        p.iconSize?.let { put("iconSize", it.toDouble()) }
        p.showLabels?.let { put("showLabels", it) }
        p.iconColors?.let { put("iconColors", it.name) }
        p.columns?.let { put("columns", it) }
        p.clock?.let { put("clock", it.name) }
        p.clockSize?.let { put("clockSize", it.toDouble()) }
        p.dock?.let { put("dock", it.name) }
        p.glass?.let { put("glass", it.toDouble()) }
        p.corner?.let { put("corner", it) }
        p.effects?.let { put("effects", it.name) }
    }

    fun fromJson(o: JSONObject): Theme = Theme(
        label = o.optString("name").trim().take(MAX_NAME).ifEmpty { "Thème" },
        emoji = o.optString("emoji").take(8).ifEmpty { "🎨" },
        // Mêmes règles que pour l'IA : valeurs inconnues ignorées, ni photo ni création libre.
        patch = DesignAssistant.parse(o.toString()).copy(reply = "", leftHanded = null),
    )

    /** Message à envoyer ; le destinataire le colle dans son Studio. */
    fun share(t: Theme): String =
        "🪶 Mon thème Plume « ${t.label} ». Copie ce message, puis dans Plume : Studio → Thèmes → Coller un thème.\n" +
            PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(toJson(t).toString().toByteArray())

    /** Retrouve un thème dans un texte collé ; null s'il n'y en a pas. */
    fun find(text: String): Theme? = code.find(text)?.let { m ->
        runCatching { fromJson(JSONObject(String(Base64.getUrlDecoder().decode(m.groupValues[1])))) }.getOrNull()
    }?.takeUnless { it.patch.isEmpty }
}

/** Le look affiché, prêt à être enregistré ou partagé. */
fun lookOf(d: com.plume.launcher.model.LauncherDesign) = DesignPatch(
    layout = d.layout, wallpaper = d.wallpaper, accent = d.accent, font = d.font, iconShape = d.iconShape, iconSize = d.iconScale,
    showLabels = d.showLabels, iconColors = d.iconColors, columns = d.columns, clock = d.clock, clockSize = d.clockScale,
    dock = d.dock, glass = d.glass, corner = d.cornerRadius, effects = d.effects,
)
