package com.plume.launcher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import com.plume.launcher.model.UsageSnapshot
import java.util.Calendar

/** Lit les statistiques d'utilisation (nécessite l'autorisation « Accès aux données d'utilisation »). */
class UsageRepository(private val context: Context) {

    private val usm = context.getSystemService(UsageStatsManager::class.java)

    fun hasPermission(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Analyse les [days] derniers jours : temps passé et ouvertures par heure. */
    fun snapshot(days: Int = 14): UsageSnapshot {
        if (!hasPermission()) return UsageSnapshot(days = days)
        val end = System.currentTimeMillis()
        val start = end - days * 24L * 3_600_000L
        val totals = usm.queryAndAggregateUsageStats(start, end)
            .filterKeys { it != context.packageName }
            .mapValues { it.value.totalTimeInForeground }
            .filterValues { it > 0 }

        val byHour = HashMap<String, IntArray>()
        val events = usm.queryEvents(start, end)
        val ev = UsageEvents.Event()
        val cal = Calendar.getInstance()
        var lastPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType != UsageEvents.Event.ACTIVITY_RESUMED) continue
            val pkg = ev.packageName ?: continue
            if (pkg == lastPkg || pkg == context.packageName) {
                lastPkg = pkg
                continue
            }
            lastPkg = pkg
            cal.timeInMillis = ev.timeStamp
            byHour.getOrPut(pkg) { IntArray(24) }[cal.get(Calendar.HOUR_OF_DAY)]++
        }
        return UsageSnapshot(totalMs = totals, launchesByHour = byHour, days = days)
    }

    /** Temps d'écran depuis minuit, en ms (hors launcher). */
    fun todayScreenTimeMs(): Long {
        if (!hasPermission()) return -1
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val launcher = context.packageName
        return usm.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())
            .filterKeys { it != launcher }
            .values.sumOf { it.totalTimeInForeground }
    }
}
