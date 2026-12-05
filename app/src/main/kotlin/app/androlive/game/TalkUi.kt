package app.androlive.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.androlive.sim.talk.MAX_SAID
import app.androlive.talk.NanoState
import app.androlive.talk.ReplySource
import app.androlive.talk.Talker
import app.androlive.talk.VoiceMode

/** Écrire à la créature. Les ordres simples (« mange », « au bain ») sont exécutés. */
@Composable
fun TalkBar(state: GameUiState, vm: GameViewModel) {
    var text by rememberSaveable { mutableStateOf("") }
    val name = state.creature?.name?.ifBlank { null } ?: "lui"
    fun send() {
        if (text.isBlank() || state.thinking) return
        vm.say(text)
        text = ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        state.talk.lastOrNull { it.fromPlayer }?.let {
            Text(
                "Toi : ${it.text}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = FontStyle.Italic,
                maxLines = 1,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(MAX_SAID) },
                placeholder = { Text("Dis quelque chose à $name…") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            FilledTonalButton(onClick = ::send, enabled = text.isNotBlank() && !state.thinking) { Text("Dire") }
        }
    }
}

/** Réglages de la voix : IA du téléphone, en ligne, ou textes écrits ; et vibrations. */
@Composable
fun VoicePanel(state: GameUiState, vm: GameViewModel) {
    val prefs by vm.voicePrefs.collectAsStateWithLifecycle()
    val nano by vm.nano.collectAsStateWithLifecycle()
    LaunchedEffect(prefs.mode) { if (prefs.mode == VoiceMode.DEVICE) vm.refreshNano() }
    HorizontalDivider()
    Text("Voix de la bestiole", style = MaterialTheme.typography.titleSmall)
    Text(
        "Quand tu lui écris, une IA lui fait répondre avec la voix de son espèce. Elle ne fait que parler : " +
            "les ordres compris passent par le jeu, comme les boutons. Sans IA, il répond avec les textes écrits.",
        style = MaterialTheme.typography.bodySmall,
    )
    ModeRow("Sur le téléphone (Gemini Nano)", "Gratuit, hors ligne, rien ne sort du téléphone.", prefs.mode == VoiceMode.DEVICE) {
        vm.setVoiceMode(VoiceMode.DEVICE)
    }
    ModeRow("En ligne (Gemini, clé API)", "Ce que tu écris part chez Google. Quelques centimes par mois.", prefs.mode == VoiceMode.CLOUD) {
        vm.setVoiceMode(VoiceMode.CLOUD)
    }
    ModeRow("Désactivée", "Seulement les textes écrits.", prefs.mode == VoiceMode.OFF) {
        vm.setVoiceMode(VoiceMode.OFF)
    }

    when (prefs.mode) {
        VoiceMode.DEVICE -> {
            Text("Gemini Nano : ${Talker.describe(nano)}", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::refreshNano) { Text("Vérifier") }
                if (nano == NanoState.Downloadable || nano is NanoState.Failed) {
                    OutlinedButton(onClick = vm::downloadNano) { Text("Télécharger le modèle") }
                }
            }
        }
        VoiceMode.CLOUD -> {
            var key by rememberSaveable { mutableStateOf("") }
            Text(
                if (prefs.apiKey.isBlank()) "Aucune clé enregistrée." else "Clé enregistrée (…${prefs.apiKey.takeLast(4)}).",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    placeholder = { Text("Clé API Google AI Studio") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(onClick = { vm.setApiKey(key); key = "" }, enabled = key.isNotBlank()) { Text("Enregistrer") }
            }
        }
        VoiceMode.OFF -> Unit
    }
    state.lastSpoken?.let { s ->
        val from = when (s.source) {
            ReplySource.DEVICE -> "Gemini Nano"
            ReplySource.CLOUD -> "Gemini en ligne"
            ReplySource.WRITTEN -> "textes écrits" + (s.why?.let { " ($it)" } ?: "")
        }
        Text("Dernière réponse : $from, en ${"%.1f".format(s.millis / 1000.0)} s.", style = MaterialTheme.typography.bodySmall)
    }

    val haptics = prefs.haptics
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Vibrations au toucher", modifier = Modifier.weight(1f))
        Switch(checked = haptics, onCheckedChange = vm::setHaptics)
    }
}

@Composable
private fun ModeRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
