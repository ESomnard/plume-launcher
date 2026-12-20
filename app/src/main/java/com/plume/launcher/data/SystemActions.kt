package com.plume.launcher.data

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Service d'accessibilité de Plume : il sert uniquement à verrouiller l'écran
 * et à ouvrir le volet des notifications depuis un geste. Il ne lit rien à
 * l'écran (aucun type d'événement demandé dans sa configuration).
 */
class PlumeAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    companion object {
        @Volatile var instance: PlumeAccessibilityService? = null
            private set
    }
}

/** Actions système déclenchées par les gestes. */
object SystemActions {

    fun accessibilityEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(context, PlumeAccessibilityService::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, ignoreCase = true) }
    }

    fun accessibilitySettings(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    /** Verrouille l'écran (Android 9+, service d'accessibilité activé). false = impossible. */
    fun lock(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return PlumeAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) == true
    }

    fun notifications(context: Context): Boolean =
        PlumeAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) == true ||
            expandStatusBar(context, "expandNotificationsPanel")

    fun quickSettings(context: Context): Boolean =
        PlumeAccessibilityService.instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) == true ||
            expandStatusBar(context, "expandSettingsPanel")

    /** Sans le service : méthode cachée utilisée par la plupart des launchers (permission EXPAND_STATUS_BAR). */
    @SuppressLint("WrongConstant")
    private fun expandStatusBar(context: Context, method: String): Boolean = runCatching {
        val sb = context.getSystemService("statusbar") ?: return false
        sb.javaClass.getMethod(method).invoke(sb)
        true
    }.getOrDefault(false)
}
