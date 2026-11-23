package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.WidgetType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Sauvegarde de la création libre (JSON) et des images collées dessus. */
class FreeCanvasStore(private val context: Context) {
    private val file get() = File(context.filesDir, "free_canvas.json")
    private val imagesDir get() = File(context.filesDir, "stickers").apply { mkdirs() }

    fun load(): FreeCanvas? = runCatching {
        if (!file.exists()) return null
        val arr = JSONArray(file.readText())
        FreeCanvas((0 until arr.length()).map { parse(arr.getJSONObject(it)) })
    }.getOrNull()

    fun save(canvas: FreeCanvas) {
        val arr = JSONArray()
        canvas.elements.forEach { arr.put(toJson(it)) }
        file.writeText(arr.toString())
    }

    private fun toJson(e: FreeElement) = JSONObject().apply {
        put("id", e.id); put("kind", e.kind.name)
        put("x", e.x.toDouble()); put("y", e.y.toDouble()); put("w", e.w.toDouble()); put("h", e.h.toDouble())
        put("rot", e.rotation.toDouble()); put("z", e.z); put("color", e.color)
        e.color2?.let { put("color2", it) }
        put("alpha", e.alpha.toDouble()); put("corner", e.corner.toDouble())
        put("text", e.text); put("font", e.font.name); put("bold", e.bold); put("glow", e.glow); put("glass", e.glass)
        e.packageName?.let { put("pkg", it) }
        e.widget?.let { put("widget", it.name) }
        put("clock", e.clock.name); put("label", e.showLabel)
        e.appWidgetId?.let { put("awid", it) }
    }

    private fun parse(o: JSONObject) = FreeElement(
        id = o.getString("id"),
        kind = ElementKind.valueOf(o.getString("kind")),
        x = o.getDouble("x").toFloat(), y = o.getDouble("y").toFloat(),
        w = o.getDouble("w").toFloat(), h = o.getDouble("h").toFloat(),
        rotation = o.optDouble("rot", 0.0).toFloat(), z = o.optInt("z"),
        color = o.optInt("color", -1),
        color2 = if (o.has("color2")) o.getInt("color2") else null,
        alpha = o.optDouble("alpha", 1.0).toFloat(), corner = o.optDouble("corner", 0.2).toFloat(),
        text = o.optString("text"),
        font = runCatching { FontStyle.valueOf(o.optString("font")) }.getOrDefault(FontStyle.DEFAULT),
        bold = o.optBoolean("bold"), glow = o.optBoolean("glow"), glass = o.optBoolean("glass"),
        packageName = if (o.has("pkg")) o.getString("pkg") else null,
        widget = if (o.has("widget")) runCatching { WidgetType.valueOf(o.getString("widget")) }.getOrNull() else null,
        clock = runCatching { ClockStyle.valueOf(o.optString("clock")) }.getOrDefault(ClockStyle.NEON),
        showLabel = o.optBoolean("label", true),
        appWidgetId = if (o.has("awid")) o.getInt("awid") else null,
    )

    /** Copie une image choisie par l'utilisateur (réduite) pour un élément image. */
    fun importImage(uri: Uri, id: String): Bitmap? {
        val r = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 900) sample *= 2
        val bmp = r.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        File(imagesDir, "$id.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    fun loadImage(id: String): Bitmap? = File(imagesDir, "$id.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    fun copyImage(from: String, to: String) {
        File(imagesDir, "$from.png").takeIf { it.exists() }?.copyTo(File(imagesDir, "$to.png"), overwrite = true)
    }
}
