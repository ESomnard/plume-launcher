package com.plume.launcher.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import com.plume.launcher.data.ChatMessage
import com.plume.launcher.data.DesignAssistant
import com.plume.launcher.model.LauncherDesign
import com.plume.launcher.ui.fx.OnResume
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SUGGESTIONS = listOf(
    "Zen et épuré, tons doux",
    "Style hacker vert, police machine à écrire",
    "Néon rétro années 80",
    "Ambiance océan avec icônes rondes",
    "Élégant noir et doré",
    "Mignon pastel, grosses icônes",
    "Galaxie violette, horloge à aiguilles",
    "Horloge plus grande",
    "Surprends-moi !",
)

/**
 * Designer IA : on décrit l'accueil voulu en quelques mots et le design se
 * met à jour aussitôt. L'accueil reste visible au-dessus du panneau.
 */
@Composable
fun DesignChatPanel(vm: LauncherViewModel, design: LauncherDesign, close: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var input by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(vm.chat.size, vm.chatBusy) { if (vm.chat.isNotEmpty()) list.animateScrollToItem(vm.chat.size) }

    // Pendant une réponse, le message tapé attend dans le champ au lieu de disparaître.
    fun send(text: String) { if (!vm.chatBusy) { vm.sendDesignRequest(text); input = "" } }

    BottomPanel(
        "Fermer le Designer IA", close, Modifier.imePadding(),
        header = {
            val connect = if (vm.claudeConnected) Modifier else Modifier.clip(RoundedCornerShape(10.dp)).clickable { settings = true }
            Column(Modifier.weight(1f).then(connect).padding(vertical = 4.dp)) {
                Text("💬 Designer IA", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1)
                if (!vm.claudeConnected) Text(
                    "Hors ligne · Connecter Claude ›",
                    fontSize = 12.sp, color = cs.primary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                ) else Text("Connecté à Claude", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
            if (vm.canUndoLook) TextButton(onClick = { vm.undoLook() }) { Text("Annuler") }
            IconButton(onClick = { settings = true }) { Icon(PlumeIcons.Settings, "Compte Claude", tint = cs.onSurfaceVariant) }
            TextButton(onClick = close) { Text("OK") }
        },
    ) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp), state = list,
            contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Bubble(ChatMessage(false, "Salut ${vm.answers.name.ifBlank { "" }} 👋 Décris l'accueil dont tu rêves (ambiance, couleurs, style…) et je le crée en direct. Tu peux ensuite l'ajuster : « plus grand », « moins flashy »…".replace("Salut  ", "Salut ")))
            }
            items(vm.chat) { Bubble(it) }
            if (vm.chatBusy) item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(6.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("  Je dessine ton design…", fontSize = 13.sp, color = cs.onSurfaceVariant)
                }
            }
        }

        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SUGGESTIONS.forEach { s -> AssistChip(onClick = { send(s) }, label = { Text(s, fontSize = 12.sp) }, enabled = !vm.chatBusy) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Ex. : sombre, violet, très minimaliste") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
            )
            if (vm.chatBusy) FilledIconButton(onClick = { vm.stopChat() }, modifier = Modifier.padding(start = 8.dp)) { Icon(PlumeIcons.Close, "Arrêter") }
            else FilledIconButton(onClick = { send(input) }, enabled = input.isNotBlank(), modifier = Modifier.padding(start = 8.dp)) { Icon(PlumeIcons.Send, "Envoyer") }
        }
    }

    if (settings) ClaudeAccountDialog(vm) { settings = false }
}

private const val KEYS_URL = "https://platform.claude.com/keys/api-keys"

private fun clipboardKey(ctx: Context): String? {
    val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return null
    val text = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() }.getOrNull() ?: return null
    return Regex("sk-ant-[A-Za-z0-9_\\-]{20,}").find(text)?.value
}

/**
 * Connexion au compte Claude : on ouvre la console Claude pour créer une clé,
 * on la récupère automatiquement dans le presse-papiers au retour, puis on la
 * vérifie avant de l'enregistrer.
 */
@Composable
private fun ClaudeAccountDialog(vm: LauncherViewModel, close: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var key by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }
    val connected = vm.claudeConnected

    // Au retour de la console Claude : si une clé a été copiée, on la colle et on se connecte.
    val scope = rememberCoroutineScope()
    OnResume {
        if (waiting) scope.launch {
            delay(400) // Android ne donne le presse-papiers qu'à la fenêtre active
            clipboardKey(ctx)?.let { k -> key = k; waiting = false; vm.connectClaude(k, close) }
        }
    }

    InputDialog(
        if (connected) "Compte Claude connecté" else "Connecter mon compte Claude", close,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (connected) {
                    Text("Le Designer IA utilise ton compte Claude (${DesignAssistant.MODEL}). Seuls tes messages et les réglages du design sont envoyés ; Anthropic les garde 30 jours.", fontSize = 13.sp)
                } else {
                    Text(
                        "1. Touche « Ouvrir Claude » et connecte-toi.\n2. Crée une clé (« Create key », puis « Somewhere else » si on te le demande) et copie-la.\n3. Reviens ici : je la récupère et je me connecte tout seul.",
                        fontSize = 13.sp,
                    )
                    Button(
                        onClick = {
                            waiting = vm.apps.safeStart(Intent(Intent.ACTION_VIEW, KEYS_URL.toUri()))
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    ) { Text("🔑 Ouvrir Claude") }
                    OutlinedTextField(
                        value = key, onValueChange = { key = it }, singleLine = true,
                        label = { Text("Ou colle ta clé ici") },
                        visualTransformation = PasswordVisualTransformation(),
                        // Clavier « mot de passe » : il ne retient pas la clé.
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.connectClaude(key, close) }),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        trailingIcon = {
                            TextButton(onClick = { clipboardKey(ctx)?.let { key = it } }) { Text("📋") }
                        },
                    )
                }
                if (vm.claudeChecking) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text("  Connexion à Claude…", fontSize = 13.sp)
                }
                vm.claudeStatus?.let { Text(it, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
                if (!connected) Text("La facturation passe par ton compte Claude (API), et Anthropic garde tes demandes 30 jours. Les abonnements Max, Ultra et Team comprennent un crédit d'API chaque mois, à activer sur claude.ai, page « Billing ». Sans clé, le chat marche hors ligne avec des mots-clés.", fontSize = 11.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
            }
        },
        confirmButton = {
            if (connected) TextButton(onClick = { vm.disconnectClaude() }) { Text("Se déconnecter") }
            else TextButton(onClick = { vm.connectClaude(key, close) }, enabled = key.isNotBlank() && !vm.claudeChecking) { Text("Connecter") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.clearChat(); close() }) { Text("Vider le chat") }
                TextButton(onClick = close) { Text("Fermer") }
            }
        },
    )
}

@Composable
private fun Bubble(m: ChatMessage) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromUser) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier.widthIn(max = 300.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (m.fromUser) cs.primary else cs.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(m.text, color = if (m.fromUser) cs.onPrimary else cs.onSurfaceVariant, fontSize = 14.sp)
            if (m.changes.isNotEmpty()) {
                Text(m.changes.joinToString(" · "), fontSize = 11.sp, color = cs.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
