package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.plume.launcher.engine.PhotoAnalyzer
import com.plume.launcher.model.PhotoAnalysis
import java.io.File

/** Importe la photo choisie comme fond, la garde dans l'app et l'analyse. */
class PhotoRepository(private val context: Context) {

    private val file get() = File(context.filesDir, "wallpaper.jpg")

    /** Charge la photo déjà importée (ou null). */
    fun load(): Bitmap? = if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null

    fun import(uri: Uri): Pair<Bitmap, PhotoAnalysis>? {
        val resolver = context.contentResolver
        // 1. Taille d'origine, pour décoder directement en taille raisonnable.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // decodeStream renvoie null en mode « bounds » : seules les dimensions nous intéressent.
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val maxSide = 1800
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        var bmp = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        // 2. Respecte l'orientation de l'appareil photo.
        val rotation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        if (rotation != 0) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }

        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return bmp to analyze(bmp)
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
