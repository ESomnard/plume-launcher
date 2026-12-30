package com.plume.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import com.plume.launcher.engine.CrashLoop

/** Note l'heure de chaque plantage de Plume, puis laisse Android faire comme d'habitude. */
object CrashGuard {
    private var installed = false

    private fun store(context: Context) = context.getSharedPreferences("plume_crashes", Context.MODE_PRIVATE)

    private fun crashes(context: Context): List<Long> =
        store(context).getString("times", null).orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    // L'application s'arrête juste après : il faut écrire tout de suite, pas en arrière-plan.
    @SuppressLint("ApplySharedPref")
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val android = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { store(app).edit().putString("times", CrashLoop.add(crashes(app), System.currentTimeMillis()).joinToString(",")).commit() }
            android?.uncaughtException(thread, error)
        }
    }

    fun looping(context: Context) = CrashLoop.looping(crashes(context), System.currentTimeMillis())

    fun forget(context: Context) = store(context).edit().clear().apply()
}
