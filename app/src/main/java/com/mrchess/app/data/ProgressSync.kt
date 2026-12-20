package com.mrchess.app.data

import android.content.Context
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.online.OnlinePlay
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.social.SocialState
import com.mrchess.core.sync.Backoff
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** What the profile's cloud badge shows. */
sealed interface SyncStatus {
    data object SignedOut : SyncStatus
    data object Synced : SyncStatus
    data object Syncing : SyncStatus
    /** Local changes waiting for a connection. */
    data class OfflineQueue(val pending: Int) : SyncStatus
    data class Failed(val message: String) : SyncStatus

    val label: String get() = when (this) {
        SignedOut -> "On this phone"
        Synced -> "Synced"
        Syncing -> "Syncing…"
        is OfflineQueue -> "Offline queue ($pending)"
        is Failed -> "Sync paused"
    }
}

/**
 * Keeps [ProgressStore]'s documents (puzzles, Learn, social) in step with users/{uid}/data/{doc}.
 *
 * On sign-in each document is pulled and merged with the local one (conflict-safe merges in the
 * core models), saved locally, then pushed. Local changes are debounced and pushed in the
 * background; while offline they stay queued ("dirty") and go out when the network returns.
 * Every call has a timeout, and retryable failures back off exponentially with jitter.
 */
class ProgressSync(
    private val context: Context,
    private val scope: CoroutineScope,
    private val store: ProgressStore,
    private val online: OnlinePlay,
    /** Signed-in account e-mail, null when signed out. */
    private val account: StateFlow<String?>,
) {
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.SignedOut)
    val status: StateFlow<SyncStatus> = _status
    private val lock = Mutex()
    private var pushJob: Job? = null
    private var attempt = 0
    /** Account whose cloud state has been pulled and merged in this session. */
    private var pulledFor: String? = null

    private val signedIn get() = online.available && account.value != null

    init {
        scope.launch {
            account.collect { email ->
                store.switchAccount(email)
                if (email == null) { pulledFor = null; _status.value = SyncStatus.SignedOut } else requestSync(immediate = true)
            }
        }
        scope.launch {
            combine(store.dirty, account) { d, a -> d to a }.distinctUntilChanged().collect { (d, _) ->
                if (d.isNotEmpty()) requestSync() else if (signedIn && _status.value !is SyncStatus.Failed) _status.value = SyncStatus.Synced
            }
        }
        if (online.available) Connectivity.onOnline(context) { requestSync(immediate = true) }
    }

    /** Pull (once per sign-in) and push the dirty documents; debounced unless [immediate]. */
    fun requestSync(immediate: Boolean = false) {
        if (!signedIn) return
        if (!Connectivity.isOnline(context)) { _status.value = SyncStatus.OfflineQueue(store.dirty.value.size); return }
        pushJob?.cancel()
        pushJob = scope.launch {
            if (!immediate) delay(DEBOUNCE_MS)
            while (signedIn) {
                val r = runCatching { syncOnce() }
                if (r.isSuccess) { attempt = 0; break }
                val e = r.exceptionOrNull()!!
                if (e is kotlinx.coroutines.CancellationException && e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                if (!Connectivity.isOnline(context)) { _status.value = SyncStatus.OfflineQueue(store.dirty.value.size); break }
                if (!Backoff.isRetryable(e) && e !is kotlinx.coroutines.TimeoutCancellationException) {
                    _status.value = SyncStatus.Failed(e.message ?: "Cloud sync failed"); break
                }
                _status.value = SyncStatus.OfflineQueue(store.dirty.value.size)
                delay(Backoff.delayMs(attempt++))
            }
        }
    }

    private suspend fun syncOnce() = lock.withLock {
        val email = account.value ?: return@withLock
        _status.value = SyncStatus.Syncing
        withTimeout(TIMEOUT_MS) { online.ensureSignedIn().getOrThrow() }
        if (pulledFor != email) {
            for (doc in ProgressStore.DOCS) {
                val remote = withTimeout(TIMEOUT_MS) { online.loadUserData(doc).getOrThrow() }
                if (remote != null) mergeRemote(doc, remote)
            }
            // 1.11 kept the puzzle history in the profile document: merge it once as well.
            withTimeout(TIMEOUT_MS) { online.loadProfile().getOrNull() }?.let { p ->
                PuzzleHistory.fromMap(p)?.let { mergeRemotePuzzles(it) }
            }
            pulledFor = email
        }
        for (doc in store.dirty.value) {
            val snapshot = store.document(doc)
            withTimeout(TIMEOUT_MS) { online.saveUserData(doc, snapshot).getOrThrow() }
            if (store.document(doc) == snapshot) store.markClean(doc)
        }
        _status.value = if (store.dirty.value.isEmpty()) SyncStatus.Synced else SyncStatus.OfflineQueue(store.dirty.value.size)
    }

    private suspend fun mergeRemote(doc: String, remote: Map<String, Any?>) {
        when (doc) {
            ProgressStore.DOC_PUZZLES -> PuzzleHistory.fromMap(remote)?.let(::mergeRemotePuzzles)
            ProgressStore.DOC_LEARN -> {
                val local = store.learn.value
                val merged = LearnProgress.merge(local, LearnProgress.fromMap(remote))
                store.saveLearn(merged, markDirty = merged != LearnProgress.fromMap(remote))
            }
            ProgressStore.DOC_AVATAR -> {
                val at = (remote["updatedAt"] as? Number)?.toLong() ?: 0L
                if (at > store.avatar.value.updatedAt) {
                    val bytes = (remote["data"] as? String)?.let { runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull() }
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { store.saveAvatar(bytes, at, markDirty = false) }
                }
            }
            ProgressStore.DOC_SOCIAL -> {
                val r = SocialState.fromMap(remote)
                val merged = SocialState.merge(store.social.value, r)
                store.saveSocial(merged, markDirty = merged != r)
            }
        }
    }

    private fun mergeRemotePuzzles(remote: PuzzleHistory) {
        val merged = PuzzleHistory.merge(store.puzzles.value, remote, PuzzleSet.all)
        store.savePuzzles(merged, markDirty = merged != remote)
    }

    companion object {
        private const val DEBOUNCE_MS = 2_000L
        private const val TIMEOUT_MS = 20_000L
    }
}
