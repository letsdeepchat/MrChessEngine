package com.mrchess.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.premium.CodeUnlock
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.SecondaryButton

/** Something Premium that was tapped while locked; [then] runs once it is open. */
class LockedFeature(val title: String, val text: String, val then: () -> Unit = {})

/** The code entry reaches every Premium lock without being passed through the screens in between. */
val LocalCodeUnlock = staticCompositionLocalOf<CodeUnlock?> { null }

/**
 * The one unlock-code entry of the app, shown in every Premium lock: the unlock sheet, the locked
 * cards and the Premium plans. A wrong code only shows an error under the field; the right one opens
 * everything at once. While the code is in force the field gives way to a quiet button that takes it back.
 */
@Composable
internal fun UnlockCodeEntry(modifier: Modifier = Modifier) {
    val unlock = LocalCodeUnlock.current ?: return
    val on by unlock.on.collectAsStateWithLifecycle()
    if (on) {
        TextButton(unlock::relock, modifier) { Text(tr("Relock Premium (QA)"), style = MaterialTheme.typography.labelMedium, color = MrTokens.TextMuted) }
        return
    }
    var code by rememberSaveable { mutableStateOf("") }
    // The error belongs to what was submitted; typing on clears it.
    var refused by rememberSaveable { mutableStateOf<String?>(null) }
    val wrong = refused == code && code.isNotBlank()
    val submit = { if (code.isNotBlank() && !unlock.submit(code)) refused = code }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            code, { code = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(tr("Unlock code")) }, singleLine = true, isError = wrong,
            supportingText = if (wrong) ({ Text(tr("That code isn't valid. Nothing was unlocked.")) }) else null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
        )
        SecondaryButton(submit, Modifier.fillMaxWidth(), enabled = code.isNotBlank()) { ButtonLabel("Unlock with code") }
    }
}

/** What every locked feature opens instead of working: what it is, the plans, or a code. Closes by itself once unlocked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnlockSheet(f: LockedFeature, unlocked: Boolean, onPlans: () -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(unlocked) { if (unlocked) { onDismiss(); f.then() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, null, tint = MrTokens.AccentPrimaryLight)
                Spacer(Modifier.width(10.dp))
                Text("Unlock “${f.title}”", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(f.text, style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
            GradientButton({ onDismiss(); onPlans() }, Modifier.fillMaxWidth()) { ButtonLabel("See Premium plans") }
            HorizontalDivider(color = MrTokens.BorderSubtle)
            UnlockCodeEntry()
        }
    }
}
