package com.plume.launcher.data

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

/** Launcher par défaut : c'est lui que la touche Accueil ouvre. */
object DefaultHome {

    /**
     * Avoir le « rôle » ne suffit pas : après un plantage, Android le laisse à Plume mais redemande
     * quand même quel launcher ouvrir. On vérifie donc aussi ce que la touche Accueil ouvre.
     */
    fun isPlume(context: Context): Boolean {
        if (roles(context) != null && !hasRole(context)) return false
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == context.packageName
    }

    /**
     * Petite fenêtre d'Android « Utiliser Plume comme écran d'accueil ? ». Null si elle n'existe pas,
     * ou si Plume a déjà le rôle : Android la fermerait aussitôt sans rien faire.
     */
    fun request(context: Context): Intent? {
        val roles = roles(context) ?: return null
        if (hasRole(context)) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) roles.createRequestRoleIntent(RoleManager.ROLE_HOME) else null
    }

    /** Page des réglages où choisir son launcher. */
    fun settings(): Intent = Intent(Settings.ACTION_HOME_SETTINGS)

    private fun hasRole(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roles(context)?.isRoleHeld(RoleManager.ROLE_HOME) == true

    private fun roles(context: Context): RoleManager? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return context.getSystemService(RoleManager::class.java)?.takeIf { it.isRoleAvailable(RoleManager.ROLE_HOME) }
    }
}
