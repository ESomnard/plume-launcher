package com.plume.launcher.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import com.plume.launcher.engine.AppCategorizer
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.model.AppEntry

/** Une app installée avec son icône et son composant à lancer. */
class InstalledApp(
    val entry: AppEntry,
    val component: ComponentName,
    val icon: ImageBitmap,
)

/** Raccourci d'une app (« Nouveau message », « Itinéraire maison »…), comme à l'appui long sur Pixel / Nova. */
class AppShortcut(val info: android.content.pm.ShortcutInfo, val label: String, val icon: ImageBitmap?)

/** Liste toutes les apps lançables du téléphone et analyse leurs icônes. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)

    /** [iconPack] = pack d'icônes à appliquer (null = icônes d'origine). */
    fun loadApps(iconPack: LoadedIconPack? = null): List<InstalledApp> {
        val activities = launcherApps.getActivityList(null, Process.myUserHandle())
        return activities
            .filter { it.applicationInfo.packageName != context.packageName }
            .distinctBy { it.componentName.packageName }
            .map { info ->
                val pkg = info.componentName.packageName
                val label = info.label?.toString() ?: pkg
                val drawable = info.getBadgedIcon(0)
                val bmp = iconPack?.let { runCatching { it.iconFor(pkg, info.componentName.className, drawable, 144) }.getOrNull() }
                    ?: drawable.toBitmap(144, 144)
                // Échantillonnage réduit pour calculer la couleur dominante rapidement.
                val small = bmp.scale(24, 24)
                val pixels = IntArray(24 * 24)
                small.getPixels(pixels, 0, 24, 0, 0, 24, 24)
                InstalledApp(
                    entry = AppEntry(
                        packageName = pkg,
                        label = label,
                        category = AppCategorizer.categorize(pkg, label, info.applicationInfo.category),
                        iconColor = ColorUtils.dominantColor(pixels),
                    ),
                    component = info.componentName,
                    icon = bmp.asImageBitmap(),
                )
            }
            .sortedBy { it.entry.label.lowercase() }
    }

    fun launch(app: InstalledApp) {
        try {
            launcherApps.startMainActivity(app.component, Process.myUserHandle(), null, null)
        } catch (_: Exception) {
            context.packageManager.getLaunchIntentForPackage(app.entry.packageName)?.let {
                it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(it)
            }
        }
    }

    /**
     * Raccourcis de l'app, triés comme l'app le veut. Android ne les donne qu'au
     * launcher par défaut : liste vide sinon.
     */
    fun shortcuts(pkg: String, max: Int = 5): List<AppShortcut> {
        val allowed = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
        if (!allowed) return emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(pkg)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
        val list = runCatching { launcherApps.getShortcuts(q, Process.myUserHandle()) }.getOrNull().orEmpty()
        val density = context.resources.displayMetrics.densityDpi
        return list.filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(max)
            .map { info ->
                val icon = runCatching { launcherApps.getShortcutIconDrawable(info, density)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull()
                AppShortcut(info, (info.shortLabel ?: info.longLabel ?: info.id).toString(), icon)
            }
    }

    fun startShortcut(s: AppShortcut): Boolean = runCatching {
        launcherApps.startShortcut(s.info, null, null)
        true
    }.getOrDefault(false)

    fun openAppInfo(pkg: String) = safeStart(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
    )

    fun uninstall(pkg: String) = safeStart(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))

    fun safeStart(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
