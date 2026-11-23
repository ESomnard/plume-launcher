package com.plume.launcher.data

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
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

    fun allocate(): Int = host.allocateAppWidgetId()

    /** true si Android autorise déjà le lien sans demander (sinon il faut demander à l'utilisateur). */
    fun bindIfAllowed(id: Int, p: WidgetProvider): Boolean =
        runCatching { manager.bindAppWidgetIdIfAllowed(id, p.info.provider) }.getOrDefault(false)

    fun bindIntent(id: Int, p: WidgetProvider): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.info.provider)

    fun needsConfigure(id: Int): Boolean = info(id)?.configure != null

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

    fun start() = runCatching { host.startListening() }
    fun stop() = runCatching { host.stopListening() }

    companion object {
        const val HOST_ID = 1024
        const val REQUEST_CONFIGURE = 4242
    }
}
