package com.plume.launcher.ui

import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.AlarmClock
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.HomeLayout
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithContent
import com.plume.launcher.model.WallpaperStyle
import com.plume.launcher.ui.fx.AnimatedClock
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.TypewriterText
import com.plume.launcher.ui.fx.glowBorder
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun WidgetCard(design: LauncherDesign, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val time = LocalAnimTime.current
    val glass = design.glass ?: design.photo?.let { 0.30f + it.busyness * 0.45f }
        ?: if (design.wallpaper == WallpaperStyle.SYSTEM) 0.78f else 0.42f
    val shape = RoundedCornerShape(design.cornerRadius.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(cs.surface.copy(alpha = glass), cs.surface.copy(alpha = glass * 0.55f))))
            .then(
                when {
                    // Nothing : bordure en pointillés.
                    design.layout == HomeLayout.DOTS -> Modifier.drawWithContent {
                        drawContent()
                        drawRoundRect(
                            cs.onSurface.copy(alpha = 0.5f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(design.cornerRadius.dp.toPx()),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2f, 10f)),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                            ),
                        )
                    }
                    design.effects == EffectLevel.OFF -> Modifier.border(1.dp, cs.onSurface.copy(alpha = 0.15f), shape)
                    else -> Modifier.glowBorder(time, design.palette.map { Color(it).copy(alpha = 0.8f) }, design.cornerRadius.dp, width = 1.dp, speed = 0.4f)
                }
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(16.dp)
    ) { content() }
}

@Composable
fun HomeWidget(type: WidgetType, vm: LauncherViewModel, design: LauncherDesign) {
    when (type) {
        WidgetType.CLOCK -> ClockWidget(vm, design)
        WidgetType.SUGGESTIONS -> SuggestionsWidget(vm, design)
        WidgetType.SCREEN_TIME -> ScreenTimeWidget(vm, design)
        WidgetType.BATTERY -> BatteryWidget(design)
        WidgetType.MUSIC -> MusicWidget(vm, design)
        WidgetType.NOTE -> NoteWidget(vm, design)
        WidgetType.CALENDAR -> CalendarWidget(vm, design)
        WidgetType.WEATHER -> WeatherWidget(design)
        WidgetType.NOTIFICATIONS -> NotificationsWidget(vm, design)
        WidgetType.STEPS -> StepsWidget(vm, design)
        WidgetType.WORLD_CLOCK -> WorldClockWidget(design)
        WidgetType.PROGRESS -> ProgressWidget(design)
        WidgetType.MOON -> MoonWidget(design)
        WidgetType.QUOTE -> QuoteWidget(design)
        WidgetType.STORAGE -> StorageWidget(vm, design)
        WidgetType.FLASHLIGHT -> FlashlightWidget(design)
        WidgetType.SEARCH -> SearchWidget(vm, design)
    }
}

@Composable
private fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Bonjour"
    in 12..17 -> "Bon après-midi"
    in 18..22 -> "Bonsoir"
    else -> "Bonne nuit"
}

@Composable
private fun ClockWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = rememberNow()
    val cs = MaterialTheme.colorScheme
    val date = Date(now)
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val time = SimpleDateFormat("HH:mm", Locale.FRANCE).format(date)
    val day = SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(date).replaceFirstChar { it.uppercase() }
    val name = vm.answers.name.trim()
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { vm.apps.safeStart(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            .padding(vertical = 12.dp),
        horizontalAlignment = when {
            design.layout in setOf(HomeLayout.TEXT, HomeLayout.TERMINAL, HomeLayout.LIST) -> Alignment.Start
            design.layout == HomeLayout.ORBIT || design.clock == ClockStyle.ANALOG -> Alignment.CenterHorizontally
            design.photo?.clockAlign == com.plume.launcher.model.Zone.START -> Alignment.Start
            design.photo?.clockAlign == com.plume.launcher.model.Zone.CENTER -> Alignment.CenterHorizontally
            design.photo?.clockAlign == com.plume.launcher.model.Zone.END -> Alignment.End
            else -> if (design.leftHanded) Alignment.Start else Alignment.End
        },
    ) {
        val colors = design.palette.map { Color(it) }
        val font = LocalPlumeFont.current
        StyledClock(design, time, Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.SECOND))
        if (design.clock == ClockStyle.TERMINAL) return@Column
        Text(
            if (design.layout == HomeLayout.DOTS) day.uppercase() else day,
            fontSize = 18.sp, fontFamily = font, color = cs.onSurface.copy(alpha = 0.9f),
            style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 10f)),
        )
        TypewriterText(
            greeting(hour) + if (name.isNotEmpty()) ", $name ✨" else " ✨",
            style = TextStyle(
                brush = Brush.horizontalGradient(if (design.photo != null) listOf(cs.onSurface, cs.primary) else colors),
                fontSize = 18.sp, fontWeight = FontWeight.Bold, fontFamily = font,
                shadow = Shadow((if (isDark(design)) Color.Black else Color.White).copy(alpha = 0.7f), blurRadius = 12f),
            ),
        )
    }
}

@Composable
private fun SuggestionsWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = rememberNow(60_000)
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val map = vm.byPackage
    val list = remember(hour, vm.usage, design) {
        DesignEngine.suggestionsFor(hour, vm.usage, design.ranking, 4, exclude = (design.dockApps + design.homeApps).toSet()).mapNotNull { map[it] }
    }
    WidgetCard(design) {
        Column {
            Text("Pour toi, maintenant", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                list.forEach { AppIcon(it, vm, design, size = 46) }
            }
        }
    }
}

@Composable
private fun ScreenTimeWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = rememberNow(60_000)
    val cs = MaterialTheme.colorScheme
    val ms = remember(now, vm.hasUsagePermission) { vm.usageRepo.todayScreenTimeMs() }
    WidgetCard(design, onClick = if (ms < 0) ({ vm.apps.safeStart(vm.usageRepo.permissionIntent()) }) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Temps d'écran aujourd'hui", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    if (ms < 0) "Touche pour autoriser l'accès" else DesignEngine.formatDuration(ms),
                    fontSize = if (ms < 0) 14.sp else 28.sp, color = cs.primary, fontWeight = FontWeight.Bold,
                )
            }
            if (ms >= 0) {
                // Jauge sur une base de 4 h.
                val ratio = (ms / (4f * 3_600_000f)).coerceIn(0f, 1f)
                Box(Modifier.width(10.dp).height(56.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.12f)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(ratio).background(if (ratio > 0.9f) Color(0xFFFF6B6B) else cs.primary))
                }
            }
        }
    }
}

@Composable
private fun BatteryWidget(design: LauncherDesign) {
    val ctx = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context?, i: Intent?) {
                i ?: return
                val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                level = if (l >= 0) l * 100 / s else -1
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (charging) "⚡" else "🔋", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Batterie", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.12f))) {
                    val r = (level.coerceAtLeast(0) / 100f)
                    Box(Modifier.fillMaxWidth(r).height(8.dp).background(if (level in 0..15) Color(0xFFFF6B6B) else cs.primary))
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(if (level >= 0) "$level %" else "—", fontWeight = FontWeight.Bold, color = cs.onSurface)
        }
    }
}

@Composable
private fun MusicWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val app = design.musicApp?.let { vm.byPackage[it] }
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (app != null) {
                Image(app.icon, app.entry.label, Modifier.size(44.dp).clickable { vm.apps.launch(app) })
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Musique", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(app?.entry?.label ?: "Aucune app détectée", fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
            listOf("⏮" to KeyEvent.KEYCODE_MEDIA_PREVIOUS, "⏯" to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "⏭" to KeyEvent.KEYCODE_MEDIA_NEXT)
                .forEach { (sym, code) ->
                    Box(
                        Modifier.padding(start = 6.dp).size(42.dp).clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.2f)).clickable { key(code) },
                        contentAlignment = Alignment.Center,
                    ) { Text(sym, fontSize = 18.sp, color = cs.onSurface) }
                }
        }
    }
}

@Composable
private fun NoteWidget(vm: LauncherViewModel, design: LauncherDesign) {
    var text by remember { mutableStateOf(vm.prefs.note) }
    val cs = MaterialTheme.colorScheme
    WidgetCard(design) {
        Column {
            Text("📝 Note rapide", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            Spacer(Modifier.height(6.dp))
            Box {
                if (text.isEmpty()) Text("Écris quelque chose…", color = cs.onSurfaceVariant)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it; vm.prefs.note = it },
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
