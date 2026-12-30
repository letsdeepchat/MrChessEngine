package com.mrchess.app.ui

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import com.mrchess.app.data.ImportedGameDao
import com.mrchess.app.data.ImportedGameEntity
import com.mrchess.app.data.PublicGamesClient
import com.mrchess.core.importer.ImportException
import com.mrchess.core.importer.ImportRange
import com.mrchess.core.importer.Outcome
import com.mrchess.core.importer.Platform
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.importer.Usernames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The three ways in, left to right. */
enum class ImportSource(val label: String, val platform: Platform?) {
    CHESS_COM("Chess.com", Platform.CHESS_COM), LICHESS("Lichess", Platform.LICHESS), MANUAL("PGN / FEN", null)
}

/** The chips over the list; [outcome] and [timeClass] null = no such filter. */
enum class GameFilter(val label: String, val outcome: Outcome? = null, val timeClass: String? = null) {
    ALL("All"), WON("Won", Outcome.WIN), LOST("Lost", Outcome.LOSS), DRAWN("Drawn", Outcome.DRAW),
    BULLET("Bullet", timeClass = "bullet"), BLITZ("Blitz", timeClass = "blitz"), RAPID("Rapid", timeClass = "rapid"),
    CLASSICAL("Classical", timeClass = "classical"), DAILY("Daily", timeClass = "daily");

    fun matches(g: PublicGame) = (outcome == null || g.outcome == outcome) && (timeClass == null || g.timeClass == timeClass)
}

@Immutable
data class GamesImportState(
    val source: ImportSource = ImportSource.CHESS_COM,
    val usernames: Map<Platform, String> = emptyMap(),
    val range: ImportRange = ImportRange.LATEST.first(),
    /** Non-null while an import runs. */
    val progress: String? = null,
    val imported: Int = 0,
    val notice: String? = null,
    val error: String? = null,
    val filter: GameFilter = GameFilter.ALL,
    val search: String = "",
) {
    fun username(p: Platform) = usernames[p].orEmpty()
    fun shown(all: List<PublicGame>): List<PublicGame> {
        val q = search.trim().removePrefix("@")
        return all.filter { g -> g.platform == source.platform && filter.matches(g) && (q.isEmpty() || g.white.contains(q, true) || g.black.contains(q, true)) }
    }
}

/** More → Import: fetches a player's public games into Room, where they stay readable offline. */
class ImportController(
    private val scope: CoroutineScope, private val dao: ImportedGameDao, private val prefs: SharedPreferences,
    private val isOnline: () -> Boolean, private val client: PublicGamesClient = PublicGamesClient(),
) {
    private val _state = MutableStateFlow(GamesImportState(usernames = Platform.entries.associateWith { prefs.getString(key(it), "").orEmpty() }))
    val state: StateFlow<GamesImportState> = _state
    val games: StateFlow<List<PublicGame>> = dao.observeAll().map { l -> l.map(ImportedGameEntity::toGame) }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var job: Job? = null

    private fun key(p: Platform) = "import_user_${p.id}"

    fun setSource(s: ImportSource) = _state.update { it.copy(source = s, error = null, notice = null, filter = GameFilter.ALL, search = "") }
    fun setUsername(raw: String) { val p = _state.value.source.platform ?: return; _state.update { it.copy(usernames = it.usernames + (p to raw.take(40)), error = null) } }
    fun setRange(r: ImportRange) = _state.update { it.copy(range = r) }
    fun setFilter(f: GameFilter) = _state.update { it.copy(filter = f) }
    fun setSearch(q: String) = _state.update { it.copy(search = q.take(40)) }
    fun clear() { val p = _state.value.source.platform ?: return; scope.launch { dao.clear(p.id) } }

    fun start() {
        val st = _state.value
        val p = st.source.platform ?: return
        if (job?.isActive == true) return
        val user = Usernames.clean(st.username(p))
        if (user == null) { _state.update { it.copy(error = "Enter a ${p.label} username: letters, digits, - and _ only.") }; return }
        if (!isOnline()) { _state.update { it.copy(error = "You're offline. Games imported earlier are still below.") }; return }
        prefs.edit().putString(key(p), user).apply()
        _state.update { it.copy(usernames = it.usernames + (p to user), progress = "Connecting to ${p.label}…", imported = 0, notice = null, error = null) }
        job = scope.launch {
            var n = 0
            try {
                client.fetch(p, user, st.range, onStatus = { s -> _state.update { it.copy(progress = s) } }) { games ->
                    dao.upsertAll(games.map(ImportedGameEntity::of))
                    n += games.size
                    _state.update { it.copy(imported = n, progress = "Imported $n${st.range.latest?.let { m -> " of $m" }.orEmpty()} games") }
                }
                _state.update { it.copy(notice = if (n == 0) "No standard games of @$user in ${st.range.label.replaceFirstChar(Char::lowercase)}." else "Imported $n games of @$user.") }
            } catch (e: CancellationException) {
                _state.update { it.copy(notice = if (n == 0) "Import cancelled." else "Import cancelled. $n games were saved.") }
                throw e
            } catch (e: ImportException) {
                _state.update { it.copy(error = e.message + if (n > 0) " $n games were saved." else "") }
            } catch (e: Exception) {
                _state.update { it.copy(error = "The games could not be saved: ${e.message}") }
            } finally {
                _state.update { it.copy(progress = null) }
            }
        }
    }

    fun cancel() { job?.cancel() }
}
