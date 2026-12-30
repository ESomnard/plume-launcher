package com.plume.launcher.ui

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Toast
import com.plume.launcher.data.AppRepository
import com.plume.launcher.data.AppWidgetHosting
import com.plume.launcher.data.Prefs

/**
 * « Ajouter à l'écran d'accueil » : une autre app (Chrome, WhatsApp, Agenda…) propose un
 * raccourci ou un widget, Android demande au launcher de confirmer. Une petite fenêtre
 * s'ouvre par-dessus l'app ; l'accueil posera l'élément à son retour.
 */
class PinActivity : Activity() {
    private lateinit var request: LauncherApps.PinItemRequest
    private val hosting by lazy { AppWidgetHosting(this) }
    private val prefs by lazy { Prefs(this) }
    /** Widget accepté, en attente de réglage par son app. */
    private var configuring = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configuring = savedInstanceState?.getInt(STATE_WIDGET) ?: 0
        // N'importe quelle app peut lancer cet écran : sans demande valide d'Android, il ne fait rien.
        val r = getSystemService(LauncherApps::class.java).getPinItemRequest(intent)
        if (r == null || !r.isValid && configuring == 0) return finish()
        request = r
        if (configuring != 0) return
        val density = resources.displayMetrics.densityDpi
        if (r.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            val info = r.shortcutInfo ?: return finish()
            val icon = runCatching { getSystemService(LauncherApps::class.java).getShortcutIconDrawable(info, density) }.getOrNull()
            ask((info.shortLabel ?: info.longLabel ?: info.id).toString(), icon) { addShortcut() }
        } else {
            val info = r.getAppWidgetProviderInfo(this) ?: return finish()
            ask(info.loadLabel(packageManager), runCatching { info.loadIcon(this, density) }.getOrNull()) { addWidget() }
        }
    }

    private fun ask(label: String, icon: Drawable?, add: () -> Unit) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setIcon(icon)
            .setTitle(label)
            .setMessage("Ajouter à l'accueil de Plume ?")
            .setPositiveButton("Ajouter") { _, _ -> add() }
            .setNegativeButton("Annuler") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            // En bas de l'écran, sous le pouce.
            .show().window?.setGravity(Gravity.BOTTOM)
    }

    private fun addShortcut() {
        val info = request.shortcutInfo ?: return finish()
        done(if (request.accept()) AppRepository(this).shortcutKey(info.`package`, info.id, info.userHandle) else null)
    }

    private fun addWidget() {
        val id = hosting.allocate()
        if (!request.accept(Bundle().apply { putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, id) })) {
            hosting.delete(id)
            return done(null)
        }
        if (!hosting.needsConfigure(id)) return done(PIN_WIDGET + id)
        configuring = id
        runCatching { hosting.startConfigure(this, id) }.onFailure { configuring = 0; done(PIN_WIDGET + id) }
    }

    @Deprecated("Résultat de l'écran de réglage du widget")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != AppWidgetHosting.REQUEST_CONFIGURE || configuring == 0) return
        val id = configuring
        configuring = 0
        if (resultCode == RESULT_OK) done(PIN_WIDGET + id) else { hosting.delete(id); finish() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_WIDGET, configuring)
    }

    private fun done(key: String?) {
        if (key != null) prefs.toPlace += key
        Toast.makeText(this, if (key != null) "Ajouté à l'accueil" else "Impossible de l'ajouter", Toast.LENGTH_SHORT).show()
        finish()
    }

    private companion object { const val STATE_WIDGET = "widget" }
}
