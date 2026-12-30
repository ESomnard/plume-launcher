package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import java.io.File

/**
 * Icônes choisies à la main pour une app. Une image enregistrée ne change plus :
 * un autre choix crée une autre image, avec un autre nom.
 */
class OwnIcons(private val context: Context, private val size: Int) {
    private val dir get() = File(context.filesDir, DIR).apply { mkdirs() }

    private fun file(name: String) = File(dir, "$name.png")

    /** Images de ces noms ; celles qui n'existent plus manquent au résultat. */
    fun load(names: Collection<String>): Map<String, Bitmap> =
        names.mapNotNull { n -> BitmapFactory.decodeFile(file(n).path)?.let { n to it } }.toMap()

    /** Garde cette icône et renvoie son nom. */
    fun save(icon: Bitmap): String {
        val name = "i" + System.nanoTime().toString(36)
        file(name).outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }

    /** Image ou photo du téléphone, recadrée en carré aux coins arrondis, à la taille d'une icône. */
    fun read(uri: Uri): Bitmap? {
        val image = context.readImage(uri, size * 2) ?: return null
        val side = minOf(image.width, image.height)
        val square = Bitmap.createBitmap(image, (image.width - side) / 2, (image.height - side) / 2, side, side).scale(size, size)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        return createBitmap(size, size).also {
            Canvas(it).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), size * 0.22f, size * 0.22f, paint)
        }
    }

    /** Supprime les images qui ne servent plus. */
    fun clean(used: Collection<String>) {
        dir.listFiles()?.filter { it.nameWithoutExtension !in used }?.forEach { it.delete() }
    }

    companion object { const val DIR = "icons" }
}
