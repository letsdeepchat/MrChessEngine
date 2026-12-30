package com.mrchess.app.ui

import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.MrTokens
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import com.mrchess.app.ui.theme.MrSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.data.AvatarImages
import com.mrchess.app.data.AvatarPhoto
import com.mrchess.app.data.SyncStatus
import com.mrchess.core.profile.Age
import com.mrchess.core.profile.Avatars
import com.mrchess.core.profile.Countries
import com.mrchess.core.profile.ProfileDetails
import com.mrchess.core.social.SocialState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Edit Profile: avatar (system Photo Picker, presets or initials), @username with a debounced
 * availability check, display name, bio, country, date of birth with the computed age and a
 * "show age" switch. Joined date and sync status are read-only. Saved locally and to the cloud.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    c: ProfileController,
    username: String,
    accountName: String?,
    googlePhoto: String?,
    social: SocialState,
    photo: AvatarPhoto,
    sync: SyncStatus,
) {
    val d = social.details
    var name by remember { mutableStateOf(username) }
    var displayName by remember { mutableStateOf(d.displayName) }
    var bio by remember { mutableStateOf(d.bio) }
    var country by remember { mutableStateOf(d.country) }
    var birth by remember { mutableStateOf(d.birthDate) }
    var showAge by remember { mutableStateOf(d.showAge) }
    var avatar by remember { mutableStateOf(d.avatar) }
    var newPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPhoto by remember { mutableStateOf<ByteArray?>(null) }
    var preparing by remember { mutableStateOf(false) }
    var check by remember { mutableStateOf<UsernameCheck>(UsernameCheck.Idle) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var avatarMenu by remember { mutableStateOf(false) }
    var countryPicker by remember { mutableStateOf(false) }
    var datePicker by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    val birthDate = Age.parse(birth)
    val birthError = birthDate?.let { Age.validate(it, today) }

    BackHandler { c.closeEditor() }
    // Debounced availability check: 400 ms after the last keystroke.
    LaunchedEffect(name) {
        check = UsernameCheck.Idle
        delay(400)
        check = UsernameCheck.Checking
        check = c.checkUsername(name)
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            preparing = true
            scope.launch {
                c.preparePhoto(uri)
                    .onSuccess { pendingPhoto = it }
                    .onFailure { e -> error = e.message ?: "That image couldn't be used." }
                preparing = false
            }
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Edit Profile") },
                navigationIcon = { IconButton(onClick = c::closeEditor) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    GradientButton(
                        loading = saving, enabled = check !is UsernameCheck.Error && birthError == null && !preparing,
                        onClick = {
                            saving = true
                            c.save(ProfileEdit(name, displayName, bio, country, birth, showAge, avatar, newPhoto)) { e -> saving = false; error = e }
                        },
                    ) { ButtonLabel(if (saving) "Saving…" else "Save") }
                },
            )
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // ---- avatar
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.clickable { avatarMenu = true }) {
                        val shown = newPhoto
                        if (shown != null) BytesAvatar(shown, 104) else ProfileAvatar(
                            d.copy(avatar = avatar), photo, googlePhoto, displayName.ifBlank { accountName ?: name }, 104.dp,
                            Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), CircleShape),
                        )
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd).size(32.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                if (preparing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                else Icon(Icons.Filled.CameraAlt, "Change photo", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                SecondaryButton(onClick = { avatarMenu = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { ButtonLabel("Change profile picture") }

                // ---- identity
                OutlinedTextField(
                    name, { name = it.trim().take(21) }, label = { Text("Username") }, prefix = { Text("@") }, singleLine = true,
                    isError = check is UsernameCheck.Error, modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(
                            when (val k = check) {
                                is UsernameCheck.Ok -> k.message
                                is UsernameCheck.Error -> k.message
                                UsernameCheck.Checking -> "Checking…"
                                UsernameCheck.Idle -> "3–20 letters, digits or underscores. Unique, shown to opponents."
                            },
                            color = if (check is UsernameCheck.Ok) MrTokens.SemanticEmerald else Color.Unspecified,
                        )
                    },
                )
                OutlinedTextField(
                    displayName, { displayName = it.take(ProfileDetails.NAME_MAX) }, label = { Text("Display name (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), supportingText = { Text("A friendly name shown beside @$name") },
                )
                OutlinedTextField(
                    bio, { bio = it.take(ProfileDetails.BIO_MAX) }, label = { Text("Bio / status (optional)") }, maxLines = 4,
                    modifier = Modifier.fillMaxWidth(), supportingText = { Text("${bio.length} / ${ProfileDetails.BIO_MAX}") },
                )
                PickerField("Country / region (optional)", Countries.label(country).ifBlank { "Not set" }, onClick = { countryPicker = true }, onClear = if (country.isBlank()) null else ({ country = "" }))

                // ---- date of birth
                PickerField(
                    "Date of birth (private)",
                    birthDate?.let { "${it.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))} · age ${Age.of(it, today)}" } ?: "Not set",
                    onClick = { datePicker = true }, onClear = if (birth.isBlank()) null else ({ birth = ""; showAge = false }),
                )
                birthError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Show age on public profile", style = MaterialTheme.typography.bodyLarge)
                        Text("Only your age is shown, never the date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MrSwitch(showAge, { showAge = it }, enabled = birthDate != null && birthError == null)
                }

                HorizontalDivider()
                ReadOnlyRow("Joined", social.joinedAt.takeIf { it > 0 }?.let { formatDate(it) } ?: "Today")
                ReadOnlyRow("Cloud sync", sync.label)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (avatarMenu) AlertDialog(
        onDismissRequest = { avatarMenu = false },
        title = { Text("Profile picture") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton(onClick = { avatarMenu = false; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.CameraAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Choose a photo")
                }
                Text("Or pick an avatar", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatars.presets.forEach { p ->
                        val key = Avatars.presetKey(p)
                        PresetAvatar(
                            p, 48.dp,
                            Modifier.clip(CircleShape).clickable { avatar = key; newPhoto = null; avatarMenu = false }
                                .then(if (avatar == key) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                        )
                    }
                }
                SecondaryButton(onClick = { avatar = Avatars.INITIALS; newPhoto = null; avatarMenu = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Remove photo (use initials)")
                }
            }
        },
        confirmButton = { GradientButton(onClick = { avatarMenu = false }) { ButtonLabel("Close") } },
    )

    // Crop preview: the photo as it will be saved (centre square, shown round and square).
    pendingPhoto?.let { bytes ->
        AlertDialog(
            onDismissRequest = { pendingPhoto = null },
            title = { Text("Use this photo?") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        BytesAvatar(bytes, 120)
                        BytesAvatar(bytes, 120, square = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Cropped to the centre square, ${bytes.size / 1024} KB.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { GradientButton(onClick = { newPhoto = bytes; avatar = Avatars.PHOTO; pendingPhoto = null }) { ButtonLabel("Use photo") } },
            dismissButton = { SecondaryButton(onClick = { pendingPhoto = null }) { ButtonLabel("Cancel") } },
        )
    }

    if (countryPicker) CountryDialog(onDismiss = { countryPicker = false }, onPick = { country = it; countryPicker = false })

    if (datePicker) {
        val zoneMidnight = { ld: LocalDate -> ld.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = birthDate?.let(zoneMidnight),
            yearRange = (today.year - Age.MAX_AGE)..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= zoneMidnight(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                GradientButton(onClick = {
                    state.selectedDateMillis?.let { ms -> birth = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString() }
                    datePicker = false
                }) { ButtonLabel("OK") }
            },
            dismissButton = { SecondaryButton(onClick = { datePicker = false }) { ButtonLabel("Cancel") } },
        ) { DatePicker(state) }
    }

    error?.let { m -> AlertDialog(onDismissRequest = { error = null }, confirmButton = { GradientButton(onClick = { error = null }) { ButtonLabel("OK") } }, text = { Text(m) }) }
}

private fun formatDate(ms: Long): String =
    Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
private fun PickerField(label: String, value: String, onClick: () -> Unit, onClear: (() -> Unit)?) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = Color.Transparent, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            onClear?.let { DestructiveButton(onClick = it) { ButtonLabel("Clear") } }
        }
    }
}

@Composable
private fun ReadOnlyRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** A just-picked photo (not yet saved), decoded off the main thread. */
@Composable
private fun BytesAvatar(bytes: ByteArray, sizeDp: Int, square: Boolean = false) {
    var bmp by remember(bytes) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(bytes) { bmp = withContext(Dispatchers.Default) { AvatarImages.decode(bytes)?.asImageBitmap() } }
    val shape = if (square) RoundedCornerShape(12.dp) else CircleShape
    val b = bmp
    if (b != null) Image(b, null, Modifier.size(sizeDp.dp).clip(shape), contentScale = ContentScale.Crop)
    else Box(Modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
}

@Composable
private fun CountryDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val all = remember { Countries.all() }
    val shown = remember(q) { if (q.isBlank()) all else all.filter { it.name.contains(q, true) || it.code.equals(q, true) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Country / region") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, label = { Text("Search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it.code }) { co ->
                        Text(co.label, modifier = Modifier.fillMaxWidth().clickable { onPick(co.code) }.padding(vertical = 10.dp))
                    }
                }
            }
        },
        confirmButton = { SecondaryButton(onClick = onDismiss) { ButtonLabel("Cancel") } },
    )
}
