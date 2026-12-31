package com.mrchess.app.ui

import android.content.Intent
import android.media.MediaPlayer
import androidx.annotation.RawRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.audio.CoachVoice
import com.mrchess.app.audio.VoiceStatus
import com.mrchess.app.audio.VoiceStore
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.TightButtonPadding
import com.mrchess.app.ui.theme.tabular

internal fun megabytes(bytes: Long) = "${(bytes + 500_000) / 1_000_000} MB"

/** The coach's voices: listen to each, download the ones you like, switch between them, delete them again. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(store: VoiceStore, onDismiss: () -> Unit) {
    val status by store.status.collectAsStateWithLifecycle()
    val selected by store.selected.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var playing by remember { mutableStateOf<Int?>(null) }
    val player = remember { object { var now: MediaPlayer? = null } }
    fun stop() { player.now?.release(); player.now = null; playing = null }
    fun preview(@RawRes clip: Int) {
        val again = playing == clip
        stop()
        if (again) return
        player.now = runCatching { MediaPlayer.create(context, clip) }.getOrNull()?.apply { setOnCompletionListener { stop() }; start() } ?: return
        playing = clip
    }
    DisposableEffect(Unit) { onDispose { player.now?.release() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Coach's voice"), style = MaterialTheme.typography.titleLarge)
            Text(
                "Natural voices for the speaker button. Listen first, then download the one you like once, about 21 MB on Wi-Fi or mobile data. After that it works without the internet.",
                style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary,
            )
            VoiceCard(selected == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("Phone voice"), fontWeight = FontWeight.Bold)
                        Text("Your phone's own text-to-speech. No download.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)
                    }
                    if (selected == null) InUse()
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (selected != null) GradientButton({ store.select(null) }, Modifier.weight(1f), contentPadding = TightButtonPadding) { ButtonLabel("Use") }
                    SecondaryButton({ runCatching { context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }, Modifier.weight(1f), contentPadding = TightButtonPadding) { ButtonLabel("Phone settings") }
                }
            }
            for (male in listOf(true, false)) {
                Text(tr(if (male) "Male voices" else "Female voices"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall, color = MrTokens.AccentPrimary)
                for (v in store.voices.filter { it.male == male }) VoiceRow(v, status[v.id] ?: VoiceStatus.Available, v.id == selected, playing == v.preview, store) { preview(v.preview) }
            }
        }
    }
}

@Composable
private fun VoiceCard(selected: Boolean, content: @Composable () -> Unit) = Surface(
    color = MrTokens.BgSurface, shape = RoundedCornerShape(16.dp), border = if (selected) BorderStroke(2.dp, MrTokens.AccentPrimary) else MrTokens.CardBorder, modifier = Modifier.fillMaxWidth(),
) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }

@Composable
private fun InUse() = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Filled.CheckCircle, null, Modifier.size(18.dp), tint = MrTokens.SemanticEmerald)
    Text(" " + tr("In use"), style = MaterialTheme.typography.labelLarge, color = MrTokens.SemanticEmerald, maxLines = 1)
}

@Composable
private fun VoiceRow(v: CoachVoice, s: VoiceStatus, selected: Boolean, playing: Boolean, store: VoiceStore, onPreview: () -> Unit) = VoiceCard(selected) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onPreview) { Icon(if (playing) Icons.Filled.StopCircle else Icons.Filled.PlayCircle, if (playing) "Stop the sample" else "Listen to ${v.name}", Modifier.size(34.dp), tint = MrTokens.AccentPrimary) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(v.name, fontWeight = FontWeight.Bold)
            Text("${v.character} · ${v.accent}", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)
        }
        if (selected) InUse()
        if (s == VoiceStatus.Installed) IconButton({ store.delete(v) }) { Icon(Icons.Filled.DeleteOutline, "Delete ${v.name}", tint = MrTokens.TextSecondary) }
    }
    when (s) {
        is VoiceStatus.Downloading -> Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                LinearProgressIndicator(progress = { s.done / s.total.toFloat() }, Modifier.fillMaxWidth().height(6.dp), color = MrTokens.AccentPrimary, trackColor = MrTokens.AccentPrimaryContainer, drawStopIndicator = {})
                Text(
                    if (s.unpacking) tr("Installing…") else "${megabytes(s.done)} of ${megabytes(s.total)} · ${s.done * 100 / s.total}%",
                    Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium.tabular(), color = MrTokens.TextSecondary,
                )
            }
            Spacer(Modifier.width(10.dp))
            SecondaryButton({ store.cancel(v) }, contentPadding = TightButtonPadding) { ButtonLabel("Cancel") }
        }
        is VoiceStatus.Failed -> {
            Text(s.why, style = MaterialTheme.typography.bodySmall, color = MrTokens.SemanticCrimson)
            GradientButton({ store.download(v) }, Modifier.fillMaxWidth(), contentPadding = TightButtonPadding) { ButtonLabel("Try again") }
        }
        VoiceStatus.Available -> SecondaryButton({ store.download(v) }, Modifier.fillMaxWidth(), contentPadding = TightButtonPadding) {
            Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)); ButtonLabel("Download · ${megabytes(v.archiveBytes)}")
        }
        VoiceStatus.Installed -> if (!selected) GradientButton({ store.select(v.id) }, Modifier.fillMaxWidth(), contentPadding = TightButtonPadding) { ButtonLabel("Use") }
    }
}
