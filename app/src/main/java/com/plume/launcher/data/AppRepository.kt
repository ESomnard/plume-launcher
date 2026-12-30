package com.plume.launcher.data

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.util.DisplayMetrics
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import com.plume.launcher.engine.AppCategorizer
import com.plume.launcher.engine.AppSearch
import com.plume.launcher.engine.ColorUtils
import com.plume.launcher.model.AppEntry
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Une app installée avec son icône et son composant à lancer. */
class InstalledApp(
    val entry: AppEntry,
    val component: ComponentName,
    val icon: ImageBitmap,
    /** Profil de l'app : le tien, le profil professionnel ou les « apps doubles ». */
    val user: UserHandle = Process.myUserHandle(),
    /** Date de la dernière mise à jour : dit si l'icône gardée sur le disque est encore bonne. */
    val updatedAt: Long = 0,
    /** Raccourci épinglé (site de Chrome, conversation…) : son identifiant chez l'app [component]. */
    val shortcutId: String? = null,
) {
    /**
     * Identifiant dans Plume. C'est le paquet, sauf pour les apps doubles
     * (« paquet@profil »), les paquets à plusieurs icônes (« paquet/activité »)
     * et les raccourcis épinglés (« paquet#raccourci »).
     */
    val id: String get() = entry.packageName

    /** Vrai nom du paquet Android. */
    val pkg: String get() = component.packageName
}

/** L'icône touchée pour ouvrir une app : son cadre à l'écran, et l'animation qui en part. */
class LaunchOrigin(val bounds: Rect, val animation: Bundle?)

/** Raccourci d'une app (« Nouveau message », « Itinéraire maison »…), comme à l'appui long sur Pixel / Nova. */
class AppShortcut(val info: android.content.pm.ShortcutInfo, val label: String, val icon: ImageBitmap?)

/** Liste toutes les apps lançables du téléphone et analyse leurs icônes. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val me = Process.myUserHandle()

    /** Taille des icônes : nettes même un peu agrandies, sans gaspiller la mémoire. */
    val iconPx = (60 * context.resources.displayMetrics.density).toInt().coerceIn(96, 224)

    private class Found(val info: LauncherActivityInfo, val id: String)

    /** Activités lançables de tous les profils, chacune avec un identifiant stable. */
    private fun activities(pkg: String? = null, only: UserHandle? = null): List<Found> =
        (only?.let { listOf(it) } ?: launcherApps.profiles).flatMap { user ->
            val suffix = profileSuffix(user)
            runCatching { launcherApps.getActivityList(pkg, user) }.getOrDefault(emptyList())
                .filter { it.componentName.packageName != context.packageName }
                .groupBy { it.componentName.packageName }
                .flatMap { (p, list) ->
                    // Certains paquets ont plusieurs icônes (Téléphone et Contacts chez Xiaomi…).
                    list.mapIndexed { i, info -> Found(info, (if (i == 0) p else p + "/" + info.componentName.className) + suffix) }
                }
        }

    private fun profileSuffix(user: UserHandle): String = if (user == me) "" else "@" + users.getSerialNumberForUser(user)

    /**
     * Charge toutes les apps, en parallèle. [iconPack] = pack d'icônes à appliquer
     * (null = icônes d'origine). Les apps [known] qui n'ont pas changé sont réutilisées telles quelles.
     */
    suspend fun loadApps(iconPack: LoadedIconPack? = null, known: Map<String, InstalledApp> = emptyMap()): List<InstalledApp> =
        (load(activities(), iconPack, known) + pinnedShortcuts()).sortedForDisplay()

    /** Recharge un seul paquet, après une installation ou une mise à jour. */
    suspend fun loadPackage(pkg: String, user: UserHandle, iconPack: LoadedIconPack? = null): List<InstalledApp> =
        load(activities(pkg, user), iconPack, emptyMap()) + pinnedShortcuts(pkg, user)

    // ---------------------------------------------------------------- Raccourcis épinglés

    fun shortcutKey(pkg: String, shortcutId: String, user: UserHandle) = "$pkg#$shortcutId" + profileSuffix(user)

    /** Raccourcis ajoutés à l'accueil par d'autres apps. Android ne les montre qu'au launcher par défaut. */
    suspend fun pinnedShortcuts(pkg: String? = null, only: UserHandle? = null): List<InstalledApp> = withContext(Dispatchers.Default) {
        if (!runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)) return@withContext emptyList()
        val query = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        val density = context.resources.displayMetrics.densityDpi
        (only?.let { listOf(it) } ?: launcherApps.profiles).flatMap { user ->
            runCatching { launcherApps.getShortcuts(query, user) }.getOrNull().orEmpty().filter { it.isEnabled }.mapNotNull { info ->
                val icon = runCatching { launcherApps.getShortcutBadgedIconDrawable(info, density)?.toBitmap(iconPx, iconPx) }.getOrNull() ?: return@mapNotNull null
                val label = (info.shortLabel ?: info.longLabel ?: info.id).toString()
                InstalledApp(
                    entry = AppEntry(shortcutKey(info.`package`, info.id, user), label, AppCategorizer.categorize(info.id, label), dominantColor(icon)),
                    component = info.activity ?: ComponentName(info.`package`, info.`package`),
                    icon = icon.asImageBitmap(), user = user, shortcutId = info.id,
                )
            }
        }
    }

    /** Oublie un raccourci épinglé ; les autres raccourcis de la même app restent. */
    fun unpin(app: InstalledApp, all: List<InstalledApp>) {
        val rest = all.filter { it.shortcutId != null && it.id != app.id && belongsTo(it, app.pkg, app.user) }.mapNotNull { it.shortcutId }
        runCatching { launcherApps.pinShortcuts(app.pkg, rest, app.user) }.onFailure { android.util.Log.w("Plume", "raccourci", it) }
    }

    private suspend fun load(found: List<Found>, iconPack: LoadedIconPack?, known: Map<String, InstalledApp>): List<InstalledApp> = coroutineScope {
        found.map { f ->
            async(Dispatchers.Default) {
                val at = updatedAt(f.info)
                known[f.id]?.takeIf { at != 0L && it.updatedAt == at && it.component == f.info.componentName }
                    ?: runCatching { load(f, at, iconPack) }.onFailure { android.util.Log.w("Plume", "app ${f.id}", it) }.getOrNull()
            }
        }.awaitAll().filterNotNull().sortedForDisplay()
    }

    private fun load(f: Found, updatedAt: Long, iconPack: LoadedIconPack?): InstalledApp {
        val info = f.info
        val pkg = info.componentName.packageName
        val label = info.label?.toString() ?: pkg
        val drawable = datedIcon(info) ?: info.getBadgedIcon(0)
        val bmp = iconPack?.let { runCatching { it.iconFor(pkg, info.componentName.className, drawable, iconPx) }.getOrNull() }
            ?: drawable.toBitmap(iconPx, iconPx)
        // Envoyée d'avance à la carte graphique : pas d'accroc au premier affichage.
        bmp.prepareToDraw()
        return InstalledApp(
            entry = AppEntry(
                packageName = f.id,
                label = label,
                category = AppCategorizer.categorize(pkg, label, info.applicationInfo.category),
                iconColor = dominantColor(bmp),
            ),
            component = info.componentName,
            icon = bmp.asImageBitmap(),
            user = info.user,
            updatedAt = updatedAt,
        )
    }

    /** Google Agenda fournit une icône par jour du mois ; sans ça, elle montrerait toujours le 31. */
    private fun datedIcon(info: LauncherActivityInfo): Drawable? {
        val component = info.componentName
        if ("calendar" !in component.packageName) return null
        return runCatching {
            val pm = context.packageManager
            val days = pm.getActivityInfo(component, PackageManager.GET_META_DATA).metaData?.getInt(component.packageName + ".dynamic_icons") ?: 0
            if (days == 0) return null
            val res = pm.getResourcesForApplication(component.packageName)
            val icons = res.obtainTypedArray(days)
            val today = try { icons.getResourceId(LocalDate.now().dayOfMonth - 1, 0) } finally { icons.recycle() }
            if (today == 0) return null
            res.getDrawableForDensity(today, DisplayMetrics.DENSITY_XXXHIGH, null)?.let { pm.getUserBadgedIcon(it, info.user) }
        }.getOrNull()
    }

    /** La même app avec une icône choisie à la main. */
    fun withIcon(app: InstalledApp, icon: ImageBitmap) = InstalledApp(
        app.entry.copy(iconColor = dominantColor(icon.asAndroidBitmap())), app.component, icon, app.user, app.updatedAt, app.shortcutId,
    )

    /** Couleur dominante, calculée sur une version réduite de l'icône pour aller vite. */
    private fun dominantColor(icon: Bitmap): Int? {
        val pixels = IntArray(24 * 24)
        icon.scale(24, 24).getPixels(pixels, 0, 24, 0, 0, 24, 24)
        return ColorUtils.dominantColor(pixels)
    }

    private fun updatedAt(info: LauncherActivityInfo): Long =
        runCatching { context.packageManager.getPackageInfo(info.componentName.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    /** Prévient quand une app est installée, mise à jour ou désinstallée. */
    fun watch(callback: LauncherApps.Callback) = launcherApps.registerCallback(callback)
    fun unwatch(callback: LauncherApps.Callback) = launcherApps.unregisterCallback(callback)

    /** Ouvre l'app. [from] = l'icône touchée, d'où part l'animation. */
    fun launch(app: InstalledApp, from: LaunchOrigin? = null) {
        if (app.shortcutId != null) {
            // Raccourci devenu inutilisable (app désinstallée…) : on ouvre au moins l'app.
            val ok = runCatching { launcherApps.startShortcut(app.pkg, app.shortcutId, from?.bounds, from?.animation, app.user) }.isSuccess
            if (!ok) context.packageManager.getLaunchIntentForPackage(app.pkg)?.let { safeStart(it) }
            return
        }
        try {
            launcherApps.startMainActivity(app.component, app.user, from?.bounds, from?.animation)
        } catch (_: Exception) {
            // Activité renommée par une mise à jour : on passe par l'intention de lancement du paquet.
            context.packageManager.getLaunchIntentForPackage(app.pkg)?.let { safeStart(it) }
        }
    }

    /**
     * Raccourcis de l'app, triés comme l'app le veut. Android ne les donne qu'au
     * launcher par défaut : liste vide sinon.
     */
    fun shortcuts(app: InstalledApp, max: Int = 5): List<AppShortcut> {
        val allowed = runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false)
        if (!allowed || app.shortcutId != null) return emptyList()
        val q = LauncherApps.ShortcutQuery()
            .setPackage(app.pkg)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
        val list = runCatching { launcherApps.getShortcuts(q, app.user) }.getOrNull().orEmpty()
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

    fun openAppInfo(app: InstalledApp) {
        val ok = runCatching { launcherApps.startAppDetailsActivity(app.component, app.user, null, null) }.isSuccess
        if (!ok) safeStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.pkg, null)))
    }

    /** Faux pour une app du système : Android ne peut en retirer que les mises à jour. */
    fun removable(app: InstalledApp): Boolean = runCatching {
        val flags = launcherApps.getApplicationInfo(app.pkg, 0, app.user).flags
        flags and ApplicationInfo.FLAG_SYSTEM == 0 || flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    }.getOrDefault(true)

    fun uninstall(app: InstalledApp) =
        safeStart(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.pkg, null)).putExtra(Intent.EXTRA_USER, app.user))

    /** Plume vient d'ouvrir une page extérieure (réglages, navigateur) ; faux de nouveau au retour. */
    var pageOpened = false

    fun safeStart(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        pageOpened = true
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    /** Recherche sur internet : appli de recherche du téléphone, sinon navigateur. */
    fun searchWeb(query: String) {
        if (!safeStart(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query))) {
            safeStart(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))))
        }
    }

    /** App désignée par son paquet et son profil, comme Android l'annonce dans ses notifications. */
    fun belongsTo(app: InstalledApp, pkg: String, user: UserHandle) = app.pkg == pkg && app.user == user

    fun userOf(serial: Long): UserHandle? = users.getUserForSerialNumber(serial)
    fun serialOf(user: UserHandle): Long = users.getSerialNumberForUser(user)
}

/** Ordre alphabétique sans tenir compte des accents : « Écrans » est à E, pas après Z. */
fun List<InstalledApp>.sortedForDisplay(): List<InstalledApp> =
    map { AppSearch.normalize(it.entry.label) to it }.sortedBy { it.first }.map { it.second }
