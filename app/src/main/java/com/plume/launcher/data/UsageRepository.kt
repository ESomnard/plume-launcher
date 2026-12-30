package com.plume.launcher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import com.plume.launcher.engine.ScreenTime
import com.plume.launcher.model.UsageSnapshot
import java.time.LocalDate
import java.time.ZoneId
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
        val stats = usm.queryAndAggregateUsageStats(start, end)
        // Téléphone récent, ou totaux d'Android rangés par semaine entière : la moyenne se fait sur les jours vraiment couverts.
        val covered = if (stats.isEmpty()) days else ScreenTime.daysCovered(stats.values.minOf { it.firstTimeStamp }, minOf(end, stats.values.maxOf { it.lastTimeStamp }))
        val totals = stats
            .filterKeys { it != context.packageName }
            .mapValues { it.value.totalTimeInForeground }
            .filterValues { it > 0 }

        val byHour = HashMap<String, IntArray>()
        val events = usm.queryEvents(start, end) ?: return UsageSnapshot(totalMs = totals, days = covered)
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
        return UsageSnapshot(totalMs = totals, launchesByHour = byHour, days = covered)
    }

    /** Temps d'écran depuis minuit, en ms ; -1 sans l'autorisation. À appeler hors du fil principal. */
    fun todayScreenTimeMs(): Long = if (hasPermission()) todayByApp().values.sum() else -1

    /**
     * Temps passé dans chaque app depuis minuit, en ms (hors launcher).
     * Compté à partir des ouvertures et fermetures : les totaux tout faits d'Android
     * ne commencent pas à minuit. À appeler hors du fil principal.
     */
    fun todayByApp(): Map<String, Long> {
        if (!hasPermission()) return emptyMap()
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(start, now) ?: return emptyMap()
        val list = ArrayList<ScreenTime.Event>()
        val ev = UsageEvents.Event()
        while (events.getNextEvent(ev)) {
            val kind = when (ev.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> ScreenTime.Kind.RESUME
                UsageEvents.Event.ACTIVITY_PAUSED -> ScreenTime.Kind.PAUSE
                SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN -> ScreenTime.Kind.SCREEN_OFF
                else -> continue
            }
            list += ScreenTime.Event(ev.packageName ?: continue, kind, ev.timeStamp)
        }
        return ScreenTime.byApp(list, start, now).filterKeys { it != context.packageName }
    }

    private companion object {
        // Valeurs de UsageEvents.Event ajoutées après Android 8 (sans effet sur les anciens).
        const val SCREEN_NON_INTERACTIVE = 16
        const val KEYGUARD_SHOWN = 17
        const val DEVICE_SHUTDOWN = 26
    }
}
