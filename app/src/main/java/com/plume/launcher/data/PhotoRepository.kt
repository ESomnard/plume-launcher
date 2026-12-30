package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.plume.launcher.engine.PhotoAnalyzer
import com.plume.launcher.model.PhotoAnalysis
import java.io.File

/** La photo choisie comme fond : lue, analysée et gardée dans l'app. */
class PhotoRepository(private val context: Context) {

    private val file get() = File(context.filesDir, "wallpaper.jpg")

    /** Charge la photo déjà importée (ou null). */
    fun load(): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null

    /** Lit et analyse une photo, sans encore remplacer celle qui est gardée (voir [save]). */
    fun read(uri: Uri): Pair<Bitmap, PhotoAnalysis>? {
        val bmp = context.readImage(uri, 1800) ?: return null
        return bmp to analyze(bmp)
    }

    /** Garde la photo dans l'app. Écrite à côté puis renommée : jamais de fichier à moitié écrit. */
    fun save(bmp: Bitmap) {
        val part = File(file.path + ".part")
        part.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        part.renameTo(file)
    }

    fun analyze(bmp: Bitmap): PhotoAnalysis {
        // On analyse la partie qui sera visible à l'écran (recadrage portrait centré).
        val targetRatio = 9f / 19.5f
        val cropW: Int
        val cropH: Int
        if (bmp.width.toFloat() / bmp.height > targetRatio) {
            cropH = bmp.height; cropW = (bmp.height * targetRatio).toInt()
        } else {
            cropW = bmp.width; cropH = (bmp.width / targetRatio).toInt().coerceAtMost(bmp.height)
        }
        val cropped = Bitmap.createBitmap(bmp, (bmp.width - cropW) / 2, (bmp.height - cropH) / 2, cropW, cropH)
        val w = 48
        val h = 104
        val small = Bitmap.createScaledBitmap(cropped, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        return PhotoAnalyzer.analyze(pixels, w, h)
    }
}
