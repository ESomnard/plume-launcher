package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.ElementKind
import com.plume.launcher.model.FontStyle
import com.plume.launcher.model.FreeCanvas
import com.plume.launcher.model.FreeElement
import com.plume.launcher.model.WidgetType
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONArray
import org.json.JSONObject

/** Sauvegarde de la création libre (JSON) et des images collées dessus. */
class FreeCanvasStore(private val context: Context) {
    private val file get() = File(context.filesDir, "free_canvas.json")
    private val imagesDir get() = File(context.filesDir, "stickers").apply { mkdirs() }

    /** Une seule écriture à la fois, dans l'ordre, sans bloquer l'écran. */
    private val writer = Executors.newSingleThreadExecutor()
    private val pending = AtomicReference<FreeCanvas?>()

    /** Faux si une création existe mais n'a pas pu être lue : ne rien supprimer de ce qu'elle utilise. */
    var readable = true
        private set

    fun load(): FreeCanvas? = runCatching {
        readable = true
        if (!file.exists() && !File(file.path + ".bak").exists()) return null
        val arr = JSONArray(String(AtomicFile(file).readFully()))
        // Un élément illisible (version plus récente…) est ignoré, sans perdre le reste de la création.
        FreeCanvas((0 until arr.length()).mapNotNull { i -> runCatching { parse(arr.getJSONObject(i)) }.getOrNull() })
    }.onFailure { readable = false; android.util.Log.w("Plume", "création libre illisible", it) }.getOrNull()

    /** Enregistre en arrière-plan ; si plusieurs versions attendent, seule la dernière est écrite. */
    fun save(canvas: FreeCanvas) {
        if (pending.getAndSet(canvas) == null) writer.execute { pending.getAndSet(null)?.let(::write) }
    }

    /** Attend la fin des écritures en cours (avant une sauvegarde complète). À appeler hors du fil principal. */
    fun flush() { runCatching { writer.submit {}.get() } }

    /** Écriture atomique : une coupure en plein milieu laisse l'ancienne version intacte. */
    private fun write(canvas: FreeCanvas) {
        val arr = JSONArray()
        canvas.elements.forEach { arr.put(toJson(it)) }
        val target = AtomicFile(file)
        val out = runCatching { target.startWrite() }.getOrNull() ?: return
        runCatching { out.write(arr.toString().toByteArray()); target.finishWrite(out) }
            .onFailure { android.util.Log.w("Plume", "création libre", it); target.failWrite(out) }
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
        val bmp = context.readImage(uri, 900) ?: return null
        File(imagesDir, "$id.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    fun loadImage(id: String): Bitmap? = File(imagesDir, "$id.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** Supprime les images qui ne servent plus à aucun élément. */
    fun cleanImages(used: Set<String>) {
        writer.execute { imagesDir.listFiles()?.filter { it.nameWithoutExtension !in used }?.forEach { it.delete() } }
    }

    fun copyImage(from: String, to: String) {
        File(imagesDir, "$from.png").takeIf { it.exists() }?.copyTo(File(imagesDir, "$to.png"), overwrite = true)
    }
}
