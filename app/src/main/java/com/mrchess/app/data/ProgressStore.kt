package com.mrchess.app.data

import android.content.Context
import android.content.SharedPreferences
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleRating
import com.mrchess.core.social.ChallengeLink
import com.mrchess.core.social.SocialState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.security.MessageDigest
import java.util.Base64

/** The profile photo bytes (WebP/JPEG) and when it was last changed; null bytes = no photo. */
class AvatarPhoto(val bytes: ByteArray? = null, val updatedAt: Long = 0)

/**
 * Upgrade-safe, per-account local cache of everything that must never be lost: puzzle history,
 * Learn progress (lessons, opening mastery, custom openings) and friends / share history.
 *
 * Each account (the signed-in e-mail, or "guest") has its own SharedPreferences file holding
 * versioned JSON documents, written with commit() so they are on disk before the call returns.
 * Changed documents are flagged "dirty" until the cloud sync confirms them, so offline edits
 * queue up and are pushed when a connection returns. Signing in adopts the progress made as a
 * guest into the account; signing out shows the guest's (empty) progress, and signing back in
 * restores the account's exactly.
 */
class ProgressStore(private val context: Context, private val legacy: SharedPreferences) {
    private val index = context.getSharedPreferences("mrchess_progress_index", Context.MODE_PRIVATE)
    private var owner: String = index.getString(KEY_OWNER, GUEST) ?: GUEST
    private var prefs: SharedPreferences = fileFor(owner)

    private val _owner = MutableStateFlow(owner)
    /** "guest" or the signed-in account's e-mail (lower case). */
    val account: StateFlow<String> = _owner

    private val _puzzles = MutableStateFlow(PuzzleHistory())
    val puzzles: StateFlow<PuzzleHistory> = _puzzles
    private val _learn = MutableStateFlow(LearnProgress())
    val learn: StateFlow<LearnProgress> = _learn
    private val _social = MutableStateFlow(SocialState())
    val social: StateFlow<SocialState> = _social
    private val _avatar = MutableStateFlow(AvatarPhoto())
    /** The player's own profile photo (compressed, ≤ 512 px), cached for offline use. */
    val avatar: StateFlow<AvatarPhoto> = _avatar
    private val _dirty = MutableStateFlow<Set<String>>(emptySet())
    /** Documents changed locally and not yet confirmed by the cloud ([DOC_PUZZLES], [DOC_LEARN], [DOC_SOCIAL]). */
    val dirty: StateFlow<Set<String>> = _dirty

    init {
        migrateLegacyPuzzles()
        load()
    }

    private fun hash(owner: String) = MessageDigest.getInstance("SHA-1").digest(owner.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    private fun fileFor(owner: String): SharedPreferences =
        context.getSharedPreferences("mrchess_progress_${hash(owner)}", Context.MODE_PRIVATE)

    private fun avatarFile(owner: String) = File(File(context.filesDir, "avatars").apply { mkdirs() }, "${hash(owner)}.img")

    private fun load() {
        _puzzles.value = PuzzleHistory.fromMap(JsonMaps.decode(prefs.getString(DOC_PUZZLES, null))) ?: PuzzleHistory()
        _learn.value = LearnProgress.fromMap(JsonMaps.decode(prefs.getString(DOC_LEARN, null)))
        val social = SocialState.fromMap(JsonMaps.decode(prefs.getString(DOC_SOCIAL, null)))
        _social.value = if (social.referralCode.isBlank()) social.copy(referralCode = ChallengeLink.newCode()) else social
        _dirty.value = prefs.getStringSet(KEY_DIRTY, emptySet())!!.toSet()
        val f = avatarFile(owner)
        _avatar.value = AvatarPhoto(runCatching { f.takeIf { it.exists() }?.readBytes() }.getOrNull(), prefs.getLong(KEY_AVATAR_AT, 0))
    }

    /**
     * 1.11 and earlier kept the puzzle history (without per-puzzle records) in mrchess_prefs.
     * Copied once into the current owner's file; the old keys are left in place as a backup.
     */
    private fun migrateLegacyPuzzles() {
        if (index.getInt(KEY_SCHEMA, 0) >= SCHEMA) return
        if (legacy.contains(LEGACY_ELO) && !prefs.contains(DOC_PUZZLES)) {
            val h = PuzzleHistory(
                elo = legacy.getInt(LEGACY_ELO, PuzzleRating.START.toInt()),
                attempts = legacy.getInt(LEGACY_ATTEMPTS, 0),
                solvedCount = legacy.getInt(LEGACY_SOLVED_COUNT, 0),
                solved = legacy.getStringSet(LEGACY_SOLVED, emptySet())!!.toSet(),
                failed = SettingsRepository.decodeFailed(legacy.getString(LEGACY_FAILED, null)),
            )
            prefs.edit().putString(DOC_PUZZLES, JsonMaps.encode(h.toMap()))
                .putStringSet(KEY_DIRTY, setOf(DOC_PUZZLES)).commit()
        }
        index.edit().putInt(KEY_SCHEMA, SCHEMA).commit()
    }

    private fun write(doc: String, map: Map<String, Any?>, markDirty: Boolean) {
        val d = if (markDirty) _dirty.value + doc else _dirty.value
        prefs.edit().putString(doc, JsonMaps.encode(map)).putStringSet(KEY_DIRTY, d).commit()
        _dirty.value = d
    }

    fun savePuzzles(h: PuzzleHistory, markDirty: Boolean = true) { write(DOC_PUZZLES, h.toMap(), markDirty); _puzzles.value = h }
    fun saveLearn(p: LearnProgress, markDirty: Boolean = true) { write(DOC_LEARN, p.toMap(), markDirty); _learn.value = p }
    fun saveSocial(s: SocialState, markDirty: Boolean = true) { write(DOC_SOCIAL, s.toMap(), markDirty); _social.value = s }

    /**
     * Saves (or with null bytes removes) the profile photo. Written to a temp file and renamed, so
     * a crash never leaves half an image. Call off the main thread.
     */
    fun saveAvatar(bytes: ByteArray?, updatedAt: Long, markDirty: Boolean = true) {
        val f = avatarFile(owner)
        if (bytes == null) f.delete() else {
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        val d = if (markDirty) _dirty.value + DOC_AVATAR else _dirty.value
        prefs.edit().putLong(KEY_AVATAR_AT, updatedAt).putStringSet(KEY_DIRTY, d).commit()
        _dirty.value = d
        _avatar.value = AvatarPhoto(bytes, updatedAt)
    }

    inline fun updateLearn(f: (LearnProgress) -> LearnProgress) = saveLearn(f(learn.value))
    inline fun updateSocial(f: (SocialState) -> SocialState) = saveSocial(f(social.value))

    /** The cloud confirmed [doc] as of the state that was pushed. */
    fun markClean(doc: String) {
        val d = _dirty.value - doc
        prefs.edit().putStringSet(KEY_DIRTY, d).commit()
        _dirty.value = d
    }

    /** Current state of a document in its cloud form. */
    fun document(doc: String): Map<String, Any?> = when (doc) {
        DOC_PUZZLES -> _puzzles.value.toMap()
        DOC_LEARN -> _learn.value.toMap()
        DOC_AVATAR -> _avatar.value.let { a -> mapOf("v" to 1, "data" to a.bytes?.let { Base64.getEncoder().encodeToString(it) }, "updatedAt" to a.updatedAt) }
        else -> _social.value.toMap()
    }

    /**
     * Switches the active account. Moving from guest to an account adopts the guest's progress
     * into that account (merged, never overwritten) and clears the guest file.
     */
    fun switchAccount(email: String?) {
        val key = email?.trim()?.lowercase()?.ifBlank { null } ?: GUEST
        if (key == owner) return
        val fromGuest = owner == GUEST
        val guest = Triple(_puzzles.value, _learn.value, _social.value)
        val guestHasData = guest.first.attempts > 0 || guest.second.completed.isNotEmpty() || guest.second.lines.isNotEmpty() ||
            guest.second.custom.isNotEmpty() || guest.third.friends.isNotEmpty() || guest.third.history.isNotEmpty() ||
            guest.third.details.updatedAt > 0
        val guestFile = prefs
        val guestAvatar = _avatar.value
        val guestAvatarFile = avatarFile(owner)
        owner = key
        index.edit().putString(KEY_OWNER, key).commit()
        prefs = fileFor(key)
        load()
        if (fromGuest && key != GUEST && guestHasData) {
            savePuzzles(PuzzleHistory.merge(_puzzles.value, guest.first))
            saveLearn(LearnProgress.merge(_learn.value, guest.second))
            saveSocial(SocialState.merge(_social.value, guest.third.copy(referralCode = "")))
        }
        if (fromGuest && key != GUEST && guestAvatar.updatedAt > _avatar.value.updatedAt) saveAvatar(guestAvatar.bytes, guestAvatar.updatedAt)
        if (fromGuest && key != GUEST && (guestHasData || guestAvatar.updatedAt > 0)) {
            guestFile.edit().clear().commit()
            guestAvatarFile.delete()
        }
        _owner.value = key
    }

    companion object {
        const val GUEST = "guest"
        const val DOC_PUZZLES = "puzzles"
        const val DOC_LEARN = "learn"
        const val DOC_SOCIAL = "social"
        const val DOC_AVATAR = "avatar"
        val DOCS = listOf(DOC_PUZZLES, DOC_LEARN, DOC_SOCIAL, DOC_AVATAR)
        private const val KEY_AVATAR_AT = "avatar_updated_at"

        /** Local schema version of the progress files; bump with a migration step, never by wiping. */
        private const val SCHEMA = 2
        private const val KEY_SCHEMA = "schema_version"
        private const val KEY_OWNER = "owner"
        private const val KEY_DIRTY = "dirty_docs"
        private const val LEGACY_ELO = "user_puzzle_elo"
        private const val LEGACY_ATTEMPTS = "puzzle_attempts"
        private const val LEGACY_SOLVED_COUNT = "puzzle_solved_count"
        private const val LEGACY_SOLVED = "solved_puzzle_ids"
        private const val LEGACY_FAILED = "failed_puzzle_history"
    }
}
