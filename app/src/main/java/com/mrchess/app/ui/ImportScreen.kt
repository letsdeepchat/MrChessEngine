package com.mrchess.app.ui

import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.ButtonLabel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.mrchess.app.ui.theme.MrChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.mrchess.app.ui.theme.MrSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.ads.AdBanner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.text.style.TextOverflow
import com.mrchess.app.ui.theme.ButtonKind
import com.mrchess.app.ui.theme.TightButtonPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

@Composable
fun ImportScreen(vm: MainViewModel, s: ImportState, menu: List<MenuGroup>) {
    val g by vm.gamesImport.state.collectAsStateWithLifecycle()
    val platform = g.source.platform
    if (platform != null) {
        val games by vm.gamesImport.games.collectAsStateWithLifecycle()
        val quota by vm.quota.collectAsStateWithLifecycle()
        ImportGamesScreen(g, games, vm.gamesImport, platform, quota, onBack = { vm.onBack() }, onReview = vm::reviewImported) { AdBanner(vm.ads, Modifier.padding(vertical = 8.dp)) }
        return
    }
    ManualImport(vm, s, menu)
}

/** "PGN / FEN": paste a game or position, or read one from a picture. */
@Composable
private fun ManualImport(vm: MainViewModel, s: ImportState, menu: List<MenuGroup>) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.importImage(uri)
    }
    val r = s.recognition
    val fen = vm.recognizedFen()
    // The board shows what would be opened: the recognised picture, a pasted FEN, or the start position.
    val shown = remember(fen, s.text) {
        (fen ?: s.text.trim().takeIf { t -> t.count { it == '/' } == 7 && '[' !in t && '\n' !in t })?.let { runCatching { Position.fromFen(it) }.getOrNull() } ?: Position.start()
    }
    BoardScaffold(
        header = { ScreenHeader("Import", onBack = { vm.onBack() }, menu = menu) },
        above = {
            StickyTabs(ImportSource.entries, ImportSource.MANUAL, ImportSource::label, onSelect = vm.gamesImport::setSource)
            OutlinedTextField(
                value = s.text, onValueChange = vm::setImportText,
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp),
                label = { Text("Paste FEN or PGN") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            )
            Text(
                s.error ?: if (r != null) "Is this the position in your picture?" else "Paste a game or a position, or choose a board screenshot.",
                color = if (s.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp),
            )
        },
        below = {
            Row(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GradientButton(if (r != null) vm::analyzeRecognized else vm::importText, Modifier.weight(1f), enabled = r != null || s.text.isNotBlank()) { ButtonLabel("Analyze") }
                if (r != null) SecondaryButton({ fen?.let { vm.playFromHere(it, s.sideToMove) } }, Modifier.weight(1f), contentPadding = TightButtonPadding) { ButtonLabel("Play from here") }
                else SecondaryButton({ vm.reviewPgn(s.text) }, Modifier.weight(1f), enabled = s.text.contains('.')) { ButtonLabel("Review PGN") }
            }
            Box(Modifier.fillMaxWidth().height(DockRowH).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                GradientButton(
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth(),
                    kind = if (r != null) ButtonKind.SECONDARY else ButtonKind.PRIMARY, loading = s.recognizing,
                ) { ButtonLabel(if (s.recognizing) "Detecting board and pieces…" else "Choose image…") }
            }
        },
        panel = {
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r == null) Text(
                    "Pick a saved image of a 2D board, or share one to this app. Recognition runs on this phone; nothing is uploaded.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                ) else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MrChip(s.sideToMove == Side.WHITE, { vm.setImportSide(Side.WHITE) }, { Text("White to move") })
                        MrChip(s.sideToMove == Side.BLACK, { vm.setImportSide(Side.BLACK) }, { Text("Black to move") })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Black pieces at bottom of image", Modifier.weight(1f))
                        MrSwitch(s.blackAtBottom, vm::setBlackAtBottom)
                    }
                    fen?.let { Position.validate(it) }?.takeIf { it.isNotEmpty() }?.let { probs ->
                        Text("Needs fixing: ${probs.joinToString("; ")}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        "Mean confidence ${"%.0f".format(r.meanConfidence * 100)}%" +
                            r.lowConfidenceSquares(s.blackAtBottom).let { low -> if (low.isNotEmpty()) " — check: ${low.joinToString()}" else "" },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    fen?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
                    SecondaryButton(vm::editRecognizedAsText) { ButtonLabel("Edit FEN") }
                    Image(r.boardBitmap.asImageBitmap(), "Detected board", Modifier.size(140.dp))
                }
            }
        },
    ) { ChessBoard(shown, Modifier.fillMaxSize()) }
}
