package com.plume.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import com.plume.launcher.engine.IconPackFilter
import java.time.LocalDate
import kotlin.math.abs
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** Un pack d'icônes installé sur le téléphone. */
data class IconPackInfo(val packageName: String, val label: String)

/**
 * Lit les packs d'icônes des autres applis (format ADW / Nova / Go, le
 * standard du Play Store : Whicons, Delta, Arcticons, Lawnicons…).
 */
class IconPacks(private val context: Context) {

    private val pm = context.packageManager

    /** Tous les packs installés, triés par nom. */
    fun installed(): List<IconPackInfo> = THEME_ACTIONS
        .flatMap { action -> runCatching { pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA) }.getOrDefault(emptyList()) }
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != context.packageName }
        .mapNotNull { pkg ->
            runCatching { IconPackInfo(pkg, pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()) }.getOrNull()
        }
        .sortedBy { it.label.lowercase() }

    /** Charge un pack ; null s'il n'est plus installé ou illisible. */
    fun load(pkg: String): LoadedIconPack? = runCatching {
        val res = pm.getResourcesForApplication(pkg)
        LoadedIconPack(pkg, res, IconPackFilter.parse(readXml("appfilter", pkg, res)))
    }.onFailure { android.util.Log.w("Plume", "pack d'icônes $pkg", it) }.getOrNull()

    /** Tous les dessins d'un pack, pour en choisir un : sa propre liste s'il en a une, sinon ceux qu'il donne aux apps. */
    fun drawings(pack: LoadedIconPack): List<String> =
        runCatching { readXml("drawable", pack.packageName, pack.res).mapNotNull { (tag, attrs) -> attrs["drawable"].takeIf { tag == "item" } }.toList() }
            .getOrDefault(emptyList()).ifEmpty { pack.filter.icons.values }.distinct()

    /** Les fichiers d'un pack sont soit compilés dans res/xml, soit bruts dans assets. */
    @SuppressLint("DiscouragedApi")
    private fun readXml(name: String, pkg: String, res: Resources): Sequence<Pair<String, Map<String, String>>> {
        val id = res.getIdentifier(name, "xml", pkg)
        if (id != 0) {
            val parser = res.getXml(id)
            return try { tags(parser).toList().asSequence() } finally { parser.close() }
        }
        return res.assets.open("$name.xml").use { input ->
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(input, null)
            tags(parser).toList().asSequence()
        }
    }

    private fun tags(p: XmlPullParser): Sequence<Pair<String, Map<String, String>>> = sequence {
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                val attrs = (0 until p.attributeCount).associate { p.getAttributeName(it) to (p.getAttributeValue(it) ?: "") }
                yield(p.name to attrs)
            }
            event = p.next()
        }
    }

    companion object {
        private val THEME_ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.gau.go.launcherex.theme",
            "com.anddoes.launcher.THEME",
        )
    }
}

/** Un pack prêt à fournir des icônes. */
class LoadedIconPack(val packageName: String, internal val res: Resources, val filter: IconPackFilter) {

    private val backs: List<Bitmap> by lazy { filter.backs.mapNotNull { bitmap(it) } }
    private val mask: Bitmap? by lazy { filter.mask?.let { bitmap(it) } }
    private val upon: Bitmap? by lazy { filter.upon?.let { bitmap(it) } }

    /**
     * Icône du pack pour cette activité. Si le pack ne la connaît pas, l'icône
     * d'origine est habillée avec le fond / masque du pack (comme Nova), sinon
     * null = garder l'icône d'origine.
     */
    fun iconFor(pkg: String, cls: String, original: Drawable, size: Int): Bitmap? {
        filter.calendarFor(pkg, cls, LocalDate.now().dayOfMonth)?.let { name -> bitmap(name, size)?.let { return it } }
        filter.drawableFor(pkg, cls)?.let { name -> bitmap(name, size)?.let { return it } }
        if (!filter.canWrap) return null
        return wrap(pkg, original.toBitmap(size, size), size)
    }

    private fun wrap(pkg: String, icon: Bitmap, size: Int): Bitmap {
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val inner = (size * filter.scale).toInt().coerceIn(1, size)
        val offset = ((size - inner) / 2).toFloat()
        // Icône réduite au centre, découpée par le masque (zones noires = transparentes).
        val layer = createBitmap(size, size)
        Canvas(layer).apply {
            drawBitmap(Bitmap.createScaledBitmap(icon, inner, inner, true), offset, offset, paint)
            mask?.let { m ->
                val maskPaint = Paint(paint).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
                drawBitmap(Bitmap.createScaledBitmap(m, size, size, true), 0f, 0f, maskPaint)
            }
        }
        // Fond choisi de façon stable pour chaque appli.
        if (backs.isNotEmpty()) {
            val back = backs[abs(pkg.hashCode() % backs.size)]
            canvas.drawBitmap(Bitmap.createScaledBitmap(back, size, size, true), 0f, 0f, paint)
        }
        canvas.drawBitmap(layer, 0f, 0f, paint)
        upon?.let { canvas.drawBitmap(Bitmap.createScaledBitmap(it, size, size, true), 0f, 0f, paint) }
        return out
    }

    /** Le dessin de ce nom, ou null si le pack ne l'a pas. */
    @SuppressLint("DiscouragedApi")
    fun bitmap(name: String, size: Int = 192): Bitmap? {
        val id = res.getIdentifier(name, "drawable", packageName).takeIf { it != 0 }
            ?: res.getIdentifier(name, "mipmap", packageName).takeIf { it != 0 }
            ?: return null
        return runCatching {
            @Suppress("DEPRECATION")
            res.getDrawableForDensity(id, android.util.DisplayMetrics.DENSITY_XXXHIGH, null)?.toBitmap(size, size)
        }.getOrNull()
    }
}
