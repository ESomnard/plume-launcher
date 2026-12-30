package com.plume.launcher.data

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle

/** Un widget proposé par une appli installée (Gmail, Spotify, Météo…). */
class WidgetProvider(val info: AppWidgetProviderInfo, val label: String, val appLabel: String)

/**
 * Accueille les widgets Android officiels des autres applis, comme le font les
 * launchers classiques. Les widgets restent fournis et mis à jour par leur appli.
 */
class AppWidgetHosting(private val context: Context) {
    val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    val host = AppWidgetHost(context, HOST_ID)

    fun providers(): List<WidgetProvider> {
        val pm = context.packageManager
        return manager.installedProviders.map { info ->
            val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString() }
                .getOrDefault(info.provider.packageName)
            WidgetProvider(info, info.loadLabel(pm) ?: app, app)
        }.sortedWith(compareBy({ it.appLabel.lowercase() }, { it.label.lowercase() }))
    }

    fun preview(p: WidgetProvider): Drawable? = runCatching {
        p.info.loadPreviewImage(context, context.resources.displayMetrics.densityDpi)
            ?: p.info.loadIcon(context, context.resources.displayMetrics.densityDpi)
    }.getOrNull()

    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    /** Taille en cases de launcher (environ 70 dp), à partir de pixels. */
    fun cells(px: Int): Int = (px / context.resources.displayMetrics.density / 70).toInt() + 1

    /** Hauteur (dp) sur l'accueil tant que l'utilisateur ne l'a pas réglée. */
    fun defaultHeight(id: Int): Int = ((info(id)?.minHeight ?: 160) / context.resources.displayMetrics.density).coerceIn(90f, 400f).toInt() + 24

    fun allocate(): Int = host.allocateAppWidgetId()

    /** true si Android autorise déjà le lien sans demander (sinon il faut demander à l'utilisateur). */
    fun bindIfAllowed(id: Int, p: WidgetProvider): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(id, p.info.provider) }.getOrDefault(false)

    fun bindIntent(id: Int, p: WidgetProvider): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.info.provider)

    /** Le widget doit-il être réglé avant d'être posé ? Certains disent que c'est facultatif (Android 12+). */
    fun needsConfigure(id: Int): Boolean {
        val info = info(id) ?: return false
        if (info.configure == null) return false
        val optional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0 &&
            info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0
        return !optional
    }

    fun startConfigure(activity: Activity, id: Int) {
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, REQUEST_CONFIGURE, null)
    }

    fun createView(id: Int): AppWidgetHostView? {
        val info = info(id) ?: return null
        return host.createView(context, id, info)
    }

    /** Indique au widget la taille qu'on lui donne (en dp) pour qu'il adapte son contenu. */
    fun resize(view: AppWidgetHostView, widthDp: Int, heightDp: Int) {
        runCatching {
            view.updateAppWidgetSize(Bundle(), widthDp, heightDp, widthDp, heightDp)
        }
    }

    fun delete(id: Int) = runCatching { host.deleteAppWidgetId(id) }

    /** Rend à Android les widgets que Plume n'affiche plus nulle part. */
    fun clean(used: Set<Int>) = runCatching { host.appWidgetIds.filter { it !in used }.forEach { host.deleteAppWidgetId(it) } }

    fun start() = runCatching { host.startListening() }
    fun stop() = runCatching { host.stopListening() }

    companion object {
        const val HOST_ID = 1024
        const val REQUEST_CONFIGURE = 4242
    }
}
