package com.plume.launcher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

/** Lit une image choisie par l'utilisateur, dans le bon sens. Elle est réduite, mais son grand côté garde au moins [side] pixels. */
fun Context.readImage(uri: Uri, side: Int): Bitmap? {
    // 1. Taille d'origine, pour décoder directement en taille raisonnable.
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    // decodeStream renvoie null en mode « bounds » : seules les dimensions nous intéressent.
    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
    val bmp = contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null

    // 2. L'appareil photo note l'orientation à part, sans tourner l'image.
    val rotation = runCatching { contentResolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0 }.getOrDefault(0)
    if (rotation == 0) return bmp
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
}
