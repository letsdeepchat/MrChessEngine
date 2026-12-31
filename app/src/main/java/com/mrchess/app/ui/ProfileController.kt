package com.mrchess.app.ui

import android.content.Context
import com.mrchess.app.data.Connectivity
import com.mrchess.app.data.GameRecordEntity
import com.mrchess.app.data.JsonMaps
import com.mrchess.app.data.AvatarImages
import com.mrchess.app.data.AvatarPhoto
import com.mrchess.app.data.ProgressStore
import com.mrchess.core.profile.Age
import com.mrchess.core.profile.Avatars
import com.mrchess.core.profile.ProfileDetails
import com.mrchess.core.online.ChallengeOffer
import com.mrchess.core.online.OnlinePlay
import com.mrchess.core.online.PublicProfile
import com.mrchess.core.online.TimeControl
import com.mrchess.core.profile.GameCategory
import com.mrchess.core.profile.GameStat
import com.mrchess.core.profile.ModeFilter
import com.mrchess.core.profile.ProfileAnalytics
import com.mrchess.core.profile.ProfileReport
import com.mrchess.core.profile.TimeRange
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.Side
import com.mrchess.core.social.ChallengeLink
import com.mrchess.core.social.Friend
import com.mrchess.core.social.ShareKind
import com.mrchess.core.social.ShareRecord
import com.mrchess.core.social.ShareStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.util.UUID

/** What the profile screen shows; [report] is recomputed off the main thread when a filter changes. */
data class ProfileUiState(
    val range: TimeRange = TimeRange.D30,
    val mode: ModeFilter = ModeFilter.ALL,
    /** Classification filter on the game list (e.g. Brilliant): only games with such a move. */
    val classFilter: MoveQuality? = null,
    val pageSize: Int = PAGE,
    val loading: Boolean = true,
    val report: ProfileReport = ProfileReport(),
    val searchQuery: String = "",
    val searchResults: List<PublicProfile> = emptyList(),
    val searching: Boolean = false,
    val incoming: List<ChallengeOffer> = emptyList(),
    val message: String? = null,
) {
    /** Games in the list after the classification filter, newest first. */
    val listed: List<GameStat> get() = classFilter?.let { q ->
        val ids = report.classMoves[q].orEmpty().map { it.gameId }.toSet()
        report.games.filter { it.id in ids }
    } ?: report.games

    companion object { const val PAGE = 20 }
}

/** The Edit Profile form. [photo] holds a newly picked, compressed photo until it is saved. */
data class ProfileEdit(
    val username: String,
    val displayName: String,
    val bio: String,
    val country: String,
    val birthDate: String,
    val showAge: Boolean,
    val avatar: String,
    val photo: ByteArray? = null,
)

sealed interface UsernameCheck {
    data object Idle : UsernameCheck
    data object Checking : UsernameCheck
    data class Ok(val message: String) : UsernameCheck
    data class Error(val message: String) : UsernameCheck
}

/** A share sheet the screen should open. */
data class ShareIntent(val subject: String, val text: String)

/**
 * Profile: stats (filtered by time range and mode), classification breakdown, skills, history,
 * and the social side (invite, challenges, friends, share history). Aggregation runs on
 * [Dispatchers.Default] and is debounced so fast filter taps don't queue work.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ProfileController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val games: StateFlow<List<GameRecordEntity>>,
    private val store: ProgressStore,
    private val online: OnlinePlay,
    private val account: StateFlow<String?>,
    private val onlineRating: StateFlow<Int>,
    private val username: StateFlow<String>,
    /** Hosts a private room: switch to Play Online and wait for the friend. */
    private val hostRoom: (code: String, tc: TimeControl, color: String?, rated: Boolean) -> Unit,
    /** Stores a new @username on the phone and schedules its cloud backup. */
    private val saveUsername: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state
    val social get() = store.social

    private val filters = MutableStateFlow(TimeRange.D30 to ModeFilter.ALL)
    private var searchJob: Job? = null
    /** Parsed games keyed by id + timestamp so only changed rows are re-parsed. */
    private val statCache = HashMap<String, Pair<Long, GameStat>>()

    init {
        scope.launch {
            combine(games, filters, store.puzzles, store.learn, onlineRating) { g, f, p, l, r -> Inputs(g, f.first, f.second, p, l, r) }
                .debounce(150)
                .collectLatest { inp ->
                    _state.update { it.copy(loading = true) }
                    val report = withContext(Dispatchers.Default) {
                        val stats = inp.games.map(::stat)
                        ProfileAnalytics.report(stats, inp.range, inp.mode, System.currentTimeMillis(), inp.puzzles, inp.learn, inp.rating)
                    }
                    _state.update { it.copy(loading = false, report = report) }
                }
        }
        // Incoming / outgoing in-app challenges while signed in.
        scope.launch {
            account.flatMapLatest { a -> if (a == null || !online.available) emptyFlow() else online.observeChallenges().catch { } }
                .collect { list -> onChallenges(list) }
        }
        // First visit: remember when this profile was created.
        if (store.social.value.joinedAt == 0L) store.updateSocial { it.copy(joinedAt = System.currentTimeMillis()) }
    }

    private data class Inputs(
        val games: List<GameRecordEntity>, val range: TimeRange, val mode: ModeFilter,
        val puzzles: com.mrchess.core.puzzle.PuzzleHistory, val learn: com.mrchess.core.learn.LearnProgress, val rating: Int,
    )

    // ------------------------------------------------------------------ filters

    fun setRange(r: TimeRange) { filters.update { r to it.second }; _state.update { it.copy(range = r, pageSize = ProfileUiState.PAGE) } }
    fun setMode(m: ModeFilter) { filters.update { it.first to m }; _state.update { it.copy(mode = m, classFilter = null, pageSize = ProfileUiState.PAGE) } }
    fun setClassFilter(q: MoveQuality?) = _state.update { it.copy(classFilter = if (it.classFilter == q) null else q, pageSize = ProfileUiState.PAGE) }
    fun loadMore() = _state.update { it.copy(pageSize = it.pageSize + ProfileUiState.PAGE) }
    fun clearMessage() = _state.update { it.copy(message = null) }

    /** First move of [gameId] with the active classification (for "jump to the Brilliant move"). */
    fun plyFor(gameId: String): Int? {
        val q = _state.value.classFilter ?: return null
        return _state.value.report.classMoves[q]?.firstOrNull { it.gameId == gameId }?.ply
    }

    private fun stat(e: GameRecordEntity): GameStat {
        statCache[e.id]?.let { (ts, s) -> if (ts == e.timestamp && s.category.id == (e.category ?: s.category.id)) return s }
        val s = toStat(e)
        statCache[e.id] = e.timestamp to s
        return s
    }

    // ------------------------------------------------------------------ edit profile

    val avatar: StateFlow<AvatarPhoto> get() = store.avatar
    private val _editing = MutableStateFlow(false)
    /** The Edit Profile screen is open. */
    val editing: StateFlow<Boolean> = _editing
    fun openEditor() { _editing.value = true }
    fun closeEditor() { _editing.value = false }

    /** Compresses a picked photo for the avatar (background thread, timeout). */
    suspend fun preparePhoto(uri: android.net.Uri): Result<ByteArray> = AvatarImages.prepare(context, uri)

    /**
     * Format first, then (signed in and online) whether someone else already holds the name.
     * Offline the name is accepted and claimed on the next sync.
     */
    suspend fun checkUsername(raw: String): UsernameCheck {
        val name = Profile.sanitize(raw) ?: return UsernameCheck.Error("Use 3–20 letters, digits or underscores.")
        if (name.equals(username.value, ignoreCase = true)) return UsernameCheck.Ok("This is your username.")
        if (!online.available || account.value == null) return UsernameCheck.Ok("Looks good.")
        if (!Connectivity.isOnline(context)) return UsernameCheck.Ok("Offline: it will be checked when you're back online.")
        val r = withTimeoutOrNull(8_000) { online.usernameAvailable(name) }
        return when (r?.getOrNull()) {
            true -> UsernameCheck.Ok("@$name is available.")
            false -> UsernameCheck.Error("@$name is already taken.")
            null -> UsernameCheck.Ok("Couldn't check right now; it will be checked when saved.")
        }
    }

    /** Saves the Edit Profile form; [onDone] gets null on success or the message to show. */
    fun save(edit: ProfileEdit, onDone: (String?) -> Unit) {
        scope.launch {
            val name = Profile.sanitize(edit.username) ?: return@launch onDone("Use 3–20 letters, digits or underscores.")
            edit.birthDate.takeIf { it.isNotBlank() }?.let { d ->
                val birth = Age.parse(d) ?: return@launch onDone("Pick a valid date of birth.")
                Age.validate(birth, java.time.LocalDate.now())?.let { return@launch onDone(it) }
            }
            if (!name.equals(username.value, ignoreCase = false)) {
                if (online.available && account.value != null && Connectivity.isOnline(context)) {
                    val r = withTimeoutOrNull(10_000) { online.claimUsername(name, onlineRating.value) }
                    val msg = r?.exceptionOrNull()?.message.orEmpty()
                    if (msg.contains("taken", ignoreCase = true)) return@launch onDone("@$name is already taken.")
                }
                saveUsername(name)
            }
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                when {
                    edit.photo != null -> store.saveAvatar(edit.photo, now)
                    edit.avatar != Avatars.PHOTO && store.avatar.value.bytes != null -> store.saveAvatar(null, now)
                }
            }
            store.updateSocial {
                it.copy(
                    details = ProfileDetails(
                        displayName = edit.displayName.trim().take(ProfileDetails.NAME_MAX),
                        bio = edit.bio.trim().take(ProfileDetails.BIO_MAX),
                        country = edit.country,
                        birthDate = edit.birthDate,
                        showAge = edit.showAge && edit.birthDate.isNotBlank(),
                        avatar = edit.avatar,
                        updatedAt = now,
                    ),
                    updatedAt = now,
                )
            }
            _editing.value = false
            onDone(null)
        }
    }

    // ------------------------------------------------------------------ social

    /** The invite text with the download link and the player's referral link. */
    fun invite(channel: String): ShareIntent {
        val now = System.currentTimeMillis()
        val ref = store.social.value.referralCode
        store.updateSocial { it.log(ShareRecord(UUID.randomUUID().toString(), ShareKind.INVITE, true, "friend", createdAt = now, channel = channel, code = ref), now) }
        return ShareIntent("Play chess with me", ChallengeLink.inviteMessage(username.value, ref))
    }

    /**
     * Creates a challenge: a room code and link for the share sheet, an in-app challenge when the
     * friend has an account ([to] found by @username), and the host starts waiting in the room.
     */
    fun challenge(to: String?, toUid: String?, tc: TimeControl, color: String, rated: Boolean, channel: String): ShareIntent {
        val now = System.currentTimeMillis()
        val code = ChallengeLink.newCode()
        val c = ChallengeLink.Challenge(code, username.value, tc, color, rated)
        val id = UUID.randomUUID().toString()
        store.updateSocial { s ->
            var n = s.log(ShareRecord(id, ShareKind.CHALLENGE, true, to ?: "friend", tc.id, color, rated, code, createdAt = now, channel = if (toUid != null) "in-app" else channel), now)
            if (to != null) n = n.addFriend(Friend(to, toUid, "challenge", now), now)
            n
        }
        if (toUid != null && online.available) scope.launch {
            val offer = ChallengeOffer(id, "", username.value, toUid, to ?: "", tc.id, color, rated, code, "pending", now)
            withTimeoutOrNull(15_000) { online.sendChallenge(offer) }?.onFailure { e -> _state.update { it.copy(message = "Couldn't deliver the in-app challenge (${e.message}). Share the link instead.") } }
        }
        hostRoom(code, tc, color.takeIf { it != "random" }, rated)
        return ShareIntent("Chess challenge", ChallengeLink.challengeMessage(c))
    }

    /** Accepts a challenge link or an in-app challenge: joins the room with the opposite colour. */
    fun accept(c: ChallengeLink.Challenge, offerId: String? = null) {
        val now = System.currentTimeMillis()
        val id = offerId ?: "link-${c.code}"
        store.updateSocial { s ->
            s.log(ShareRecord(id, ShareKind.CHALLENGE, false, c.from, c.timeControl.id, c.color, c.rated, c.code, ShareStatus.ACCEPTED, now, channel = if (offerId != null) "in-app" else "link"), now)
                .addFriend(Friend(c.from, null, "challenge", now), now)
        }
        if (offerId != null) scope.launch { withTimeoutOrNull(15_000) { online.updateChallenge(offerId, "accepted") } }
        hostRoom(c.code, c.timeControl, ChallengeLink.acceptorColor(c.color), c.rated)
    }

    fun acceptOffer(o: ChallengeOffer) = accept(ChallengeLink.Challenge(o.code, o.fromName, TimeControl.byId(o.timeControl), o.color, o.rated), o.id)

    fun decline(o: ChallengeOffer) {
        val now = System.currentTimeMillis()
        store.updateSocial { it.log(ShareRecord(o.id, ShareKind.CHALLENGE, false, o.fromName, o.timeControl, o.color, o.rated, o.code, ShareStatus.DECLINED, o.createdAt, channel = "in-app"), now) }
        _state.update { st -> st.copy(incoming = st.incoming.filterNot { it.id == o.id }) }
        scope.launch { withTimeoutOrNull(15_000) { online.updateChallenge(o.id, "declined") } }
    }

    /** "Rematch" / "Challenge again" from the history: same settings, new room. */
    fun rematch(r: ShareRecord): ShareIntent {
        val f = store.social.value.friends[r.counterpart.lowercase()]
        return challenge(r.counterpart.takeIf { it != "friend" }, f?.uid, TimeControl.byId(r.timeControl), r.color ?: "random", r.rated, r.channel)
    }

    fun addFriend(p: PublicProfile) {
        val now = System.currentTimeMillis()
        store.updateSocial { it.addFriend(Friend(p.username, p.uid, "search", now), now) }
        _state.update { it.copy(message = "@${p.username} added to friends.") }
    }

    fun removeFriend(f: Friend) = store.updateSocial { it.removeFriend(f.username, System.currentTimeMillis()) }

    /** A friend picked with the system contact picker (name only; no contacts permission). */
    fun logContactShare(name: String, kind: ShareKind) {
        val now = System.currentTimeMillis()
        store.updateSocial { it.log(ShareRecord(UUID.randomUUID().toString(), kind, true, name, createdAt = now, channel = "contact"), now) }
    }

    /** An online game against [opponent] finished: recent opponents, and a pending room challenge is completed. */
    fun onGameFinished(opponent: String, room: String?) {
        val now = System.currentTimeMillis()
        store.updateSocial { s ->
            var n = s.addFriend(Friend(opponent, null, "opponent", now, lastPlayedAt = now), now)
            if (room != null) s.history.values.filter { it.code == room }.forEach { n = n.setStatus(it.id, ShareStatus.COMPLETED, now) }
            n
        }
        if (room != null) s().incoming.filter { it.code == room }.forEach { o -> scope.launch { withTimeoutOrNull(15_000) { online.updateChallenge(o.id, "completed") } } }
    }

    private fun s() = _state.value

    /** Debounced @username search (300 ms, at most one request in flight). */
    fun search(q: String) {
        _state.update { it.copy(searchQuery = q) }
        searchJob?.cancel()
        val prefix = q.trim().removePrefix("@").lowercase()
        if (prefix.length < 2 || !online.available) { _state.update { it.copy(searchResults = emptyList(), searching = false) }; return }
        searchJob = scope.launch {
            delay(300)
            if (!Connectivity.isOnline(context)) { _state.update { it.copy(message = Connectivity.OFFLINE_MESSAGE) }; return@launch }
            _state.update { it.copy(searching = true) }
            val r = withTimeoutOrNull(10_000) { online.searchUsers(prefix) }
            _state.update { st ->
                st.copy(searching = false, searchResults = r?.getOrNull().orEmpty().filterNot { it.username.equals(username.value, true) },
                    message = if (r == null) "Search timed out." else r.exceptionOrNull()?.let { "Search failed: ${it.message}" } ?: st.message)
            }
        }
    }

    private fun onChallenges(list: List<ChallengeOffer>) {
        val now = System.currentTimeMillis()
        val mine = username.value.lowercase()
        // Statuses of challenges I sent (accepted / declined by the friend) flow into the history.
        store.updateSocial { s ->
            var n = s
            list.filter { it.fromName.lowercase() == mine }.forEach { o ->
                val st = ShareStatus.byId(o.status)
                if (s.history[o.id]?.status != st) n = n.setStatus(o.id, st, now)
            }
            n
        }
        _state.update { it.copy(incoming = list.filter { o -> o.fromName.lowercase() != mine && o.status == "pending" && now - o.createdAt < com.mrchess.core.social.SocialState.EXPIRY_MS }) }
    }

    companion object {
        /** Saved game row → the profile's view of it. */
        fun toStat(e: GameRecordEntity): GameStat {
            val qualities = runCatching {
                val a = JSONArray(e.moveClassificationsJson)
                List(a.length()) { i -> a.optString(i).takeIf { it.isNotEmpty() }?.let { n -> runCatching { MoveQuality.valueOf(n) }.getOrNull() } }
            }.getOrDefault(emptyList())
            val category = GameCategory.byId(e.category) ?: GameCategory.of(e.mode, null)
            val side = when (e.userSide) {
                "w" -> Side.WHITE
                "b" -> Side.BLACK
                else -> when {
                    e.title.startsWith("You vs ") || e.title.startsWith("Player 1 vs ") -> Side.WHITE
                    e.title.endsWith(" vs You") || e.title.endsWith(" vs Player 1") -> Side.BLACK
                    else -> null
                }
            }
            val skills = JsonMaps.decode(e.skillsJson).orEmpty().mapNotNull { (k, v) -> (v as? Number)?.toDouble()?.let { k to it } }.toMap()
            // 1.14 / 1.15 dropped the points columns but kept the prediction tag inside the saved PGN.
            val whiteFirst = e.initialFen.split(' ').getOrNull(1) != "b"
            val lost = if (e.whitePoints == null && MovePoints.TAG in e.pgn)
                MovePoints.decode(Regex("\\[${MovePoints.TAG} \"([^\"]*)\"]").find(e.pgn)?.groupValues?.get(1)) else emptyMap()
            fun hits(white: Boolean) = lost.filterKeys { ((it % 2 == 0) == whiteFirst) == white }.let { m -> m.size to m.count { (i, q) -> qualities.getOrNull(i) == q } }
            val (wg, wc) = if (lost.isEmpty()) e.whiteGuesses to e.whiteCorrect else hits(true)
            val (bg, bc) = if (lost.isEmpty()) e.blackGuesses to e.blackCorrect else hits(false)
            return GameStat(
                id = e.id, timestamp = e.timestamp, category = category, userSide = side, result = e.result,
                opponent = e.opponentLabel, opponentRating = e.opponentRating, userRating = e.userRating,
                eco = e.eco, openingName = e.openingName, whiteAccuracy = e.whiteAccuracy, blackAccuracy = e.blackAccuracy,
                qualities = qualities, whiteMovesFirst = whiteFirst,
                whitePoints = e.whitePoints, blackPoints = e.blackPoints,
                whiteBonus = wc * MovePoints.PREDICTION_BONUS, blackBonus = bc * MovePoints.PREDICTION_BONUS,
                whiteGuesses = wg, whiteCorrect = wc, blackGuesses = bg, blackCorrect = bc,
                skills = skills,
            )
        }
    }
}
