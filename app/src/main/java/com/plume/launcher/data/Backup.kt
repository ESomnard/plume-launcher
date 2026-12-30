package com.plume.launcher.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject

/**
 * Sauvegarde complète dans un fichier choisi par l'utilisateur : réglages, thèmes, dossiers,
 * création libre et ses images, icônes choisies, photo de fond. La clé d'API Claude n'y est jamais.
 */
class Backup(private val context: Context) {
    private val sp = context.getSharedPreferences("plume_launcher", Context.MODE_PRIVATE)
    private val files get() = context.filesDir

    /** À appeler hors du fil principal, une fois les écritures en attente terminées. */
    fun export(out: OutputStream) = ZipOutputStream(out.buffered()).use { zip ->
        zip.putNextEntry(ZipEntry(SETTINGS))
        zip.write(encode(sp.all).toString().toByteArray())
        zip.closeEntry()
        val extra = listOf(File(files, CANVAS), File(files, PHOTO)) + FOLDERS.flatMap { File(files, it).listFiles().orEmpty().toList() }
        extra.filter { it.isFile }.forEach { f ->
            val name = f.relativeTo(files).path
            if (!isAllowed(name)) return@forEach
            zip.putNextEntry(ZipEntry(name))
            f.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    /**
     * Remplace tout par le contenu de la sauvegarde. Rien n'est touché si le fichier
     * n'est pas une sauvegarde Plume : on lit tout à part avant d'écrire.
     */
    fun import(input: InputStream): Boolean {
        val temp = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            var settings: Map<String, Any>? = null
            var budget = MAX_BYTES
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    // Seuls les fichiers de Plume sont acceptés : un nom piégé (« ../ ») est ignoré.
                    if (e.name != SETTINGS && !isAllowed(e.name)) continue
                    val target = File(temp, e.name).apply { parentFile?.mkdirs() }
                    target.outputStream().use { out ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            budget -= n
                            if (budget < 0) return false
                            out.write(buffer, 0, n)
                        }
                    }
                    if (e.name == SETTINGS) settings = decode(target.readText())
                }
            }
            val all = settings ?: return false
            val edit = sp.edit()
            sp.all.keys.filter { it !in LOCAL }.forEach { edit.remove(it) }
            all.forEach { (k, v) ->
                when (v) {
                    is Boolean -> edit.putBoolean(k, v)
                    is Int -> edit.putInt(k, v)
                    is Long -> edit.putLong(k, v)
                    is Float -> edit.putFloat(k, v)
                    is String -> edit.putString(k, v)
                }
            }
            if (!edit.commit()) return false
            FOLDERS.forEach { File(files, it).deleteRecursively() }
            listOf(CANVAS, "$CANVAS.bak", "$CANVAS.new", PHOTO).forEach { File(files, it).delete() }
            temp.walkTopDown().filter { it.isFile && it.name != SETTINGS }.forEach { f ->
                f.copyTo(File(files, f.relativeTo(temp).path).apply { parentFile?.mkdirs() }, overwrite = true)
            }
            return true
        } finally {
            temp.deleteRecursively()
        }
    }

    companion object {
        private const val SETTINGS = "plume.json"
        private const val CANVAS = "free_canvas.json"
        private const val PHOTO = "wallpaper.jpg"
        /** Images de la création libre, et icônes choisies à la main. */
        private val FOLDERS = listOf("stickers", OwnIcons.DIR)
        private const val FORMAT = 1
        private const val MAX_BYTES = 80L * 1024 * 1024

        /** Propres à ce téléphone, ou secrets : jamais sauvegardés, jamais remplacés. */
        private val LOCAL = setOf("ai_key", "ai_key_ok", "steps_epoch_day", "steps_counter", "steps_count", "to_place", "default_home_asked", "phone_wallpaper_dark")

        private val image = Regex("(${FOLDERS.joinToString("|")})/[A-Za-z0-9_-]{1,64}\\.png")

        internal fun isAllowed(name: String) = name == CANVAS || name == PHOTO || image.matches(name)

        /** Réglages → JSON ; le type de chaque valeur est noté, un nombre entier peut être un Int ou un Long. */
        internal fun encode(all: Map<String, *>): JSONObject = JSONObject().put("format", FORMAT).put("settings", JSONObject().apply {
            all.filterKeys { it !in LOCAL }.forEach { (k, v) ->
                val type = when (v) { is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"; else -> null }
                if (type != null) put(k, JSONObject().put("t", type).put("v", if (v is Float) v.toDouble() else v))
            }
        })

        /** null si ce n'est pas une sauvegarde Plume, ou si elle vient d'une version trop récente. */
        internal fun decode(text: String): Map<String, Any>? = runCatching {
            val o = JSONObject(text)
            if (o.getInt("format") > FORMAT) return null
            val s = o.getJSONObject("settings")
            s.keys().asSequence().filter { it !in LOCAL }.associateWith { k ->
                val e = s.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> e.getBoolean("v"); "i" -> e.getInt("v"); "l" -> e.getLong("v"); "f" -> e.getDouble("v").toFloat()
                    else -> e.getString("v")
                }
            }
        }.getOrNull()
    }
}
