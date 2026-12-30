package com.plume.launcher.ui

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.plume.launcher.data.NotificationCounts
import com.plume.launcher.data.nowPlaying
import com.plume.launcher.engine.DesignEngine
import com.plume.launcher.model.ClockStyle
import com.plume.launcher.model.EffectLevel
import com.plume.launcher.model.HomeLayout
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.model.WidgetType
import com.plume.launcher.ui.fx.LocalAnimTime
import com.plume.launcher.ui.fx.OnResume
import com.plume.launcher.ui.fx.StillTime
import com.plume.launcher.ui.fx.TypewriterText
import com.plume.launcher.ui.fx.glowBorder
import com.plume.launcher.ui.fx.rememberTick
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Toucher un widget l'utilise ; un appui long ouvre ses réglages dans le Studio. Sans [onClick], le toucher traverse. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.widgetTouch(tab: StudioTab = StudioTab.WIDGETS, label: String? = null, onClick: (() -> Unit)?): Modifier {
    val ui = LocalHomeUi.current ?: return this
    if (onClick != null) return combinedClickable(
        onClickLabel = label, onLongClickLabel = "Personnaliser", onLongClick = { ui.customize(tab) }, onClick = onClick,
    )
    // Rien n'est consommé : le double appui et les glissements de l'accueil marchent aussi sur la carte.
    return pointerInput(ui, tab) {
        awaitEachGesture { if (awaitLongPressOrCancellation(awaitFirstDown().id) != null) ui.customize(tab) }
    }.semantics { onLongClick("Personnaliser") { ui.customize(tab); true } }
}

@Composable
fun WidgetCard(design: LauncherDesign, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val glass = design.cardOpacity
    val shape = RoundedCornerShape(design.cornerRadius.dp)
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(cs.surface.copy(alpha = glass), cs.surface.copy(alpha = glass * 0.55f))))
            .widgetTouch(onClick = onClick),
    ) {
        // Carte très transparente : une ombre garde le texte lisible sur le fond d'écran.
        val halo = if (glass < 0.7f) Shadow((if (isDark(design)) Color.Black else Color.White).copy(alpha = 0.7f), blurRadius = 8f) else null
        Box(Modifier.fillMaxWidth().padding(16.dp)) {
            CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(shadow = halo), content = content)
        }
        CardBorder(design, shape)
    }
}

/** Contour d'une carte, dans sa propre couche : quand il tourne, le contenu de la carte n'est pas redessiné. */
@Composable
private fun BoxScope.CardBorder(design: LauncherDesign, shape: Shape) {
    val line = MaterialTheme.colorScheme.onSurface
    val time = if (design.effects == EffectLevel.MAX) LocalAnimTime.current else StillTime
    Box(
        Modifier.matchParentSize().graphicsLayer().then(
            when {
                // Nothing : bordure en pointillés.
                design.layout == HomeLayout.DOTS -> Modifier.drawBehind {
                    drawRoundRect(
                        line.copy(alpha = 0.5f), cornerRadius = CornerRadius(design.cornerRadius.dp.toPx()),
                        style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 10f)), cap = StrokeCap.Round),
                    )
                }
                design.effects == EffectLevel.OFF -> Modifier.border(1.dp, line.copy(alpha = 0.15f), shape)
                else -> Modifier.glowBorder(time, design.palette.map { Color(it).copy(alpha = 0.8f) }, design.cornerRadius.dp, width = 1.dp, speed = 0.4f)
            },
        ),
    )
}

@Composable
fun HomeWidget(type: WidgetType, vm: LauncherViewModel, design: LauncherDesign) {
    when (type) {
        WidgetType.CLOCK -> ClockWidget(vm, design)
        WidgetType.SUGGESTIONS -> SuggestionsWidget(vm, design)
        WidgetType.SCREEN_TIME -> ScreenTimeWidget(vm, design)
        WidgetType.BATTERY -> BatteryWidget(vm, design)
        WidgetType.MUSIC -> MusicWidget(vm, design)
        WidgetType.NOTE -> NoteWidget(vm, design)
        WidgetType.CALENDAR -> CalendarWidget(vm, design)
        WidgetType.WEATHER -> WeatherWidget(vm, design)
        WidgetType.NOTIFICATIONS -> NotificationsWidget(vm, design)
        WidgetType.STEPS -> StepsWidget(vm, design)
        WidgetType.WORLD_CLOCK -> WorldClockWidget(vm, design)
        WidgetType.PROGRESS -> ProgressWidget(design)
        WidgetType.MOON -> MoonWidget(design)
        WidgetType.QUOTE -> QuoteWidget(design)
        WidgetType.STORAGE -> StorageWidget(vm, design)
        WidgetType.FLASHLIGHT -> FlashlightWidget(design)
        WidgetType.SEARCH -> SearchWidget(vm, design)
    }
}

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Bonjour"
    in 12..17 -> "Bon après-midi"
    in 18..22 -> "Bonsoir"
    else -> "Bonne nuit"
}

@Composable
private fun ClockWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = rememberTick(60_000)
    val cs = MaterialTheme.colorScheme
    val date = Date(now)
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val time = SimpleDateFormat("HH:mm", Locale.FRANCE).format(date)
    val day = SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(date).replaceFirstChar { it.uppercase() }
    val name = vm.answers.name.trim()
    val side = when {
        design.layout == HomeLayout.ORBIT -> Alignment.CenterHorizontally
        !design.layout.clockFollowsPhoto && design.layout != HomeLayout.FREE -> Alignment.Start
        design.clock == ClockStyle.ANALOG -> Alignment.CenterHorizontally
        design.photo?.clockAlign == com.plume.launcher.model.Zone.START -> Alignment.Start
        design.photo?.clockAlign == com.plume.launcher.model.Zone.CENTER -> Alignment.CenterHorizontally
        design.photo?.clockAlign == com.plume.launcher.model.Zone.END -> Alignment.End
        else -> if (design.leftHanded) Alignment.Start else Alignment.End
    }
    // Seule l'horloge elle-même réagit : à côté d'elle, c'est le fond (appui long : Studio).
    Column(
        Modifier.fillMaxWidth().wrapContentWidth(side)
            .widgetTouch(StudioTab.LOOK) { vm.apps.safeStart(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
            .padding(vertical = 12.dp),
        horizontalAlignment = side,
    ) {
        val colors = design.palette.map { Color(it) }
        val font = LocalPlumeFont.current
        StyledClock(design, time)
        if (design.clock == ClockStyle.TERMINAL) return@Column
        val alarm = rememberNextAlarm(now)?.let { "  ⏰ $it" }.orEmpty()
        Text(
            (if (design.layout == HomeLayout.DOTS) day.uppercase() else day) + alarm,
            fontSize = 18.sp, fontFamily = font, color = cs.onSurface.copy(alpha = 0.9f),
            style = TextStyle(shadow = Shadow((if (isDark(design)) Color.Black else Color.White).copy(alpha = 0.5f), blurRadius = 10f)),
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

/** Heure du prochain réveil, s'il sonne dans moins de 24 h. */
@Composable
private fun rememberNextAlarm(now: Long): String? {
    val ctx = LocalContext.current
    var at by remember { mutableLongStateOf(0L) }
    DisposableEffect(ctx) {
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        fun read() { at = alarms?.nextAlarmClock?.triggerTime ?: 0L }
        read()
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = read() }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return if (at - now in 0..DAY_MS) SimpleDateFormat("HH:mm", Locale.FRANCE).format(Date(at)) else null
}

private const val DAY_MS = 24 * 3_600_000L

@Composable
private fun SuggestionsWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val now = rememberTick(60_000)
    val hour = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    val map = vm.byPackage
    val list = remember(hour, vm.usage, design, map) {
        DesignEngine.suggestionsFor(hour, vm.usage, design.ranking, 4, exclude = (design.dockApps + design.homeApps).toSet()).mapNotNull { map[it] }
    }
    if (list.isEmpty()) return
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

/** Temps passé aujourd'hui sur chaque app, relu chaque minute en arrière-plan ; null = calcul en cours ou accès pas autorisé. */
@Composable
fun rememberToday(vm: LauncherViewModel): Map<String, Long>? {
    val now = rememberTick(60_000)
    val granted = vm.hasUsagePermission
    val today by produceState<Map<String, Long>?>(null, now, granted) {
        value = if (granted) withContext(Dispatchers.IO) { vm.usageRepo.todayByApp() } else null
    }
    return today
}

@Composable
private fun ScreenTimeWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val cs = MaterialTheme.colorScheme
    val byApp = rememberToday(vm)
    val granted = vm.hasUsagePermission
    val ms = byApp?.values?.sum() ?: 0L
    WidgetCard(design, onClick = if (granted) null else ({ vm.apps.safeStart(vm.usageRepo.permissionIntent()) })) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Temps d'écran aujourd'hui", fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                Text(
                    if (!granted) "Touche pour autoriser l'accès" else if (byApp == null) "…" else DesignEngine.formatDuration(ms),
                    fontSize = if (granted) 28.sp else 14.sp, color = cs.primary, fontWeight = FontWeight.Bold,
                )
                // Les trois apps qui prennent le plus de temps.
                val top = byApp.orEmpty().entries.filter { it.value >= 60_000 }.sortedByDescending { it.value }.take(3)
                if (top.isNotEmpty()) Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    top.forEach { (pkg, t) ->
                        val app = vm.byPackage[pkg] ?: return@forEach
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon, design.labelOf(app), Modifier.size(20.dp), colorFilter = rememberIconFilter(design))
                            Spacer(Modifier.width(5.dp))
                            Text(DesignEngine.formatDuration(t), fontSize = 12.sp, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            if (granted) {
                // Jauge sur une base de 4 h.
                val ratio = (ms / (4f * 3_600_000f)).coerceIn(0f, 1f)
                Box(Modifier.width(10.dp).height(56.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.12f)), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(ratio).background(if (ratio > 0.9f) Color(0xFFFF6B6B) else cs.primary))
                }
            }
        }
    }
}

/** Niveau (0..100, -1 si inconnu), en charge ou non, et temps restant avant la pleine charge (0 si inconnu). */
data class Battery(val level: Int = -1, val charging: Boolean = false, val fullIn: Long = 0)

/** Batterie en direct. */
@Composable
fun rememberBattery(): Battery {
    val ctx = LocalContext.current
    var battery by remember { mutableStateOf(Battery()) }
    DisposableEffect(ctx) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, i: Intent?) {
                i ?: return
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                val fullIn = if (charging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { ctx.getSystemService(BatteryManager::class.java).computeChargeTimeRemaining() }.getOrDefault(0L)
                } else 0L
                battery = Battery(if (level >= 0) level * 100 / scale else -1, charging || status == BatteryManager.BATTERY_STATUS_FULL, fullIn.coerceAtLeast(0))
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(receiver) }
    }
    return battery
}

@Composable
private fun BatteryWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val b = rememberBattery()
    val cs = MaterialTheme.colorScheme
    WidgetCard(design, onClick = { vm.apps.safeStart(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (b.charging) "⚡" else "🔋", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Batterie" + if (b.fullIn >= 60_000) " · pleine dans ${DesignEngine.formatDuration(b.fullIn)}" else "",
                    fontWeight = FontWeight.SemiBold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(cs.onSurface.copy(alpha = 0.12f))) {
                    Box(Modifier.fillMaxWidth(b.level.coerceAtLeast(0) / 100f).height(8.dp).background(if (b.level in 0..15) Color(0xFFFF6B6B) else cs.primary))
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(if (b.level >= 0) "${b.level} %" else "—", fontWeight = FontWeight.Bold, color = cs.onSurface)
        }
    }
}

@Composable
private fun MusicWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var access by remember { mutableStateOf(NotificationCounts.isEnabled(ctx)) }
    OnResume { access = NotificationCounts.isEnabled(ctx) }
    val playing by remember(access) { nowPlaying(ctx) }.collectAsStateWithLifecycle(null)
    val now = playing
    val app = vm.byPackage[now?.packageName] ?: design.musicApp?.let { vm.byPackage[it] }
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    // Sans accès à la lecture en cours : touches multimédia, comme celles d'un casque.
    fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
    WidgetCard(design) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val cover = now?.cover
            val open = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).widgetTouch(onClick = app?.let { { vm.launch(it) } })
            if (cover != null) Image(cover, app?.let { "Ouvrir ${design.labelOf(it)}" }, open, contentScale = ContentScale.Crop)
            else if (app != null) Image(app.icon, "Ouvrir ${design.labelOf(app)}", open, colorFilter = rememberIconFilter(design))
            if (cover != null || app != null) Spacer(Modifier.width(12.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).widgetTouch(
                    label = if (access) app?.let { "Ouvrir ${design.labelOf(it)}" } else "Voir le titre en cours",
                    onClick = if (access) app?.let { { vm.launch(it) } } else { { vm.apps.safeStart(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } },
                ),
            ) {
                Text(
                    now?.title ?: "Musique", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp, color = cs.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        now != null -> now.artist.ifEmpty { app?.let { design.labelOf(it) }.orEmpty() }
                        !access -> "Touche pour voir le titre en cours"
                        else -> app?.let { design.labelOf(it) } ?: "Rien en lecture"
                    },
                    fontSize = 13.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            val button = Modifier.padding(start = 4.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.2f))
            Box(button) { RoundButton(PlumeIcons.Previous, "Titre précédent", cs.onSurface, size = 44.dp) { now?.previous() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) } }
            Box(button) {
                RoundButton(if (now?.playing == true) PlumeIcons.Pause else PlumeIcons.Play, if (now?.playing == true) "Pause" else "Lecture", cs.onSurface, size = 44.dp) {
                    now?.toggle() ?: key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                }
            }
            Box(button) { RoundButton(PlumeIcons.Next, "Titre suivant", cs.onSurface, size = 44.dp) { now?.next() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT) } }
        }
    }
}

@Composable
private fun NoteWidget(vm: LauncherViewModel, design: LauncherDesign) {
    val focus = remember { FocusRequester() }
    WidgetCard(design, onClick = { focus.requestFocus() }) {
        Column {
            Text("📝 Note rapide", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            HomeTextField(vm.note, vm::writeNote, "Écris quelque chose…", focus)
        }
    }
}
