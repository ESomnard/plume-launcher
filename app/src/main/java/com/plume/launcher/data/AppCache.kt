package com.plume.launcher.data

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.plume.launcher.model.AppCategory
import com.plume.launcher.model.AppEntry
import com.plume.launcher.model.UsageSnapshot
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Garde les apps, leurs icônes et les statistiques sur le disque. Au démarrage,
 * l'accueil s'affiche tout de suite au lieu d'attendre l'analyse complète.
 */
class AppCache(private val context: Context, private val repo: AppRepository) {

    private val file = File(context.cacheDir, "apps.bin")

    class Content(val apps: List<InstalledApp>, val usage: UsageSnapshot, /** Écrit aujourd'hui : les icônes datées (Agenda) sont bonnes. */ val fresh: Boolean)

    /** Tout ce qui change l'aspect des icônes ou les noms : si ça diffère, le cache est ignoré. */
    @SuppressLint("DiscouragedApi")
    private fun stamp(iconPack: String?): String {
        val mask = Resources.getSystem().run {
            getIdentifier("config_icon_mask", "string", "android").takeIf { it != 0 }?.let { runCatching { getString(it) }.getOrNull() }
        }
        val locale = context.resources.configuration.locales.toLanguageTags()
        return listOf(VERSION, iconPack, repo.iconPx, mask.hashCode(), locale).joinToString("|")
    }

    /** Une écriture à la fois : plusieurs apps mises à jour d'un coup abîmeraient le fichier. */
    @Synchronized
    fun save(iconPack: String?, apps: List<InstalledApp>, usage: UsageSnapshot) {
        val tmp = File(file.path + ".tmp")
        runCatching {
            DataOutputStream(tmp.outputStream().buffered(1 shl 16)).use { out ->
                out.writeUTF(stamp(iconPack))
                out.writeLong(LocalDate.now().toEpochDay())
                out.writeInt(usage.days)
                out.writeInt(usage.totalMs.size)
                usage.totalMs.forEach { (p, ms) -> out.writeUTF(p); out.writeLong(ms) }
                out.writeInt(usage.launchesByHour.size)
                usage.launchesByHour.forEach { (p, hours) -> out.writeUTF(p); hours.forEach(out::writeInt) }
                out.writeInt(apps.size)
                val png = ByteArrayOutputStream(1 shl 15)
                apps.forEach { a ->
                    out.writeUTF(a.entry.packageName)
                    out.writeUTF(a.entry.label)
                    out.writeUTF(a.entry.category.name)
                    out.writeBoolean(a.entry.iconColor != null)
                    out.writeInt(a.entry.iconColor ?: 0)
                    out.writeUTF(a.component.flattenToString())
                    out.writeLong(repo.serialOf(a.user))
                    out.writeLong(a.updatedAt)
                    out.writeUTF(a.shortcutId.orEmpty())
                    png.reset()
                    a.icon.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, png)
                    out.writeInt(png.size())
                    png.writeTo(out)
                }
            }
            tmp.renameTo(file)
        }.onFailure { android.util.Log.w("Plume", "cache des apps", it); tmp.delete() }
    }

    /** Dernier état connu, ou null s'il n'y en a pas (ou s'il ne correspond plus aux réglages). */
    suspend fun load(iconPack: String?): Content? = runCatching {
        if (!file.exists()) return null
        DataInputStream(file.inputStream().buffered(1 shl 16)).use { input ->
            if (input.readUTF() != stamp(iconPack)) return null
            val day = input.readLong()
            val days = input.readInt()
            val totals = (0 until input.readInt()).associate { input.readUTF() to input.readLong() }
            val hours = (0 until input.readInt()).associate { input.readUTF() to IntArray(24) { input.readInt() } }
            coroutineScope {
                val apps = (0 until input.readInt()).map {
                    val id = input.readUTF()
                    val label = input.readUTF()
                    val category = AppCategory.valueOf(input.readUTF())
                    val color = input.readBoolean().let { has -> input.readInt().takeIf { has } }
                    val component = ComponentName.unflattenFromString(input.readUTF())!!
                    val user = repo.userOf(input.readLong())
                    val updatedAt = input.readLong()
                    val shortcutId = input.readUTF().ifEmpty { null }
                    val png = ByteArray(input.readInt()).also(input::readFully)
                    async(Dispatchers.Default) {
                        // Profil supprimé depuis : l'app n'existe plus.
                        if (user == null) return@async null
                        val bmp = BitmapFactory.decodeByteArray(png, 0, png.size) ?: return@async null
                        bmp.prepareToDraw()
                        InstalledApp(AppEntry(id, label, category, color), component, bmp.asImageBitmap(), user, updatedAt, shortcutId)
                    }
                }.awaitAll().filterNotNull()
                Content(apps, UsageSnapshot(totals, hours, days), fresh = day == LocalDate.now().toEpochDay())
            }
        }
    }.onFailure { android.util.Log.w("Plume", "cache des apps illisible", it) }.getOrNull()

    private companion object {
        const val VERSION = 2
    }
}
