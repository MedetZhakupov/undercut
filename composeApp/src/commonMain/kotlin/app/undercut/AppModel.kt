package app.undercut

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.undercut.data.Api
import app.undercut.data.ApiException
import app.undercut.data.Prefs
import app.undercut.data.Reminder
import app.undercut.data.Replay
import app.undercut.data.Repository
import app.undercut.data.Round
import app.undercut.data.Season
import app.undercut.data.Slot
import app.undercut.data.SpeedTrace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

class AppModel(
    private val scope: CoroutineScope,
    private val store: Store = platformStore(),
    private val repo: Repository = Repository(Api(store)),
) {
    var prefs by mutableStateOf(Prefs.load(store)); private set

    /** The season with every result in it. Screens get [Season.guarded] instead, never this. */
    var season by mutableStateOf<Load<Season>>(Load.Loading); private set

    var replayRound by mutableStateOf<Round?>(null); private set
    var replay by mutableStateOf<Load<Replay>>(Load.Loading); private set
    val traces = mutableStateMapOf<String, Load<SpeedTrace?>>()

    init {
        val now = Clock.System.now().toEpochMilliseconds()
        val ahead = prefs.reminders.filterValues { it.at > now }
        if (ahead.size != prefs.reminders.size) change { copy(reminders = ahead) }
        ahead.forEach { (id, r) -> scheduleReminder(id, r) }
    }

    private fun change(f: Prefs.() -> Prefs) { prefs = prefs.f(); prefs.save(store) }

    fun toggleGuard() = change { copy(guard = !guard) }
    fun open(round: Round) = change { open(round.key) }
    fun hide(round: Round) = change { hide(round.key) }
    fun toggleFollow(id: String) = change { copy(following = if (id in following) following - id else following + id) }

    private fun reminderId(round: Round, slot: Slot) = "${round.key}-${slot.name}"
    fun hasReminder(round: Round, slot: Slot) = reminderId(round, slot) in prefs.reminders
    fun toggleReminder(round: Round, slot: Slot) {
        val id = reminderId(round, slot)
        if (id in prefs.reminders) {
            change { copy(reminders = reminders - id) }
            cancelReminder(id)
        } else {
            val r = Reminder("${slot.name}, ${round.place}", "Starts in 10 minutes", (slot.start - 10.minutes).toEpochMilliseconds())
            change { copy(reminders = reminders + (id to r)) }
            scheduleReminder(id, r)
        }
    }

    /** Shows the saved season straight away, then replaces it with a fresh one if there's a connection. */
    fun loadSeason() {
        if (season !is Load.Ready) season = Load.Loading
        scope.launch {
            if (season !is Load.Ready) attempt { repo.season(savedOnly = true) }.let { if (it is Load.Ready) season = it }
            val fresh = attempt { repo.season() }
            if (fresh is Load.Ready || season !is Load.Ready) season = fresh
        }
    }

    fun loadReplay(round: Round) {
        if (replayRound?.key == round.key && replay !is Load.Failed) return
        replayRound = round
        replay = Load.Loading
        scope.launch {
            val r = attempt { repo.replay(round) }
            if (replayRound?.key == round.key) replay = r
        }
    }

    fun loadTrace(round: Round) {
        if (round.sealed || traces[round.key] is Load.Ready) return
        traces[round.key] = Load.Loading
        scope.launch { traces[round.key] = attempt { repo.speedTrace(round) } }
    }

    private suspend fun <T> attempt(block: suspend () -> T): Load<T> = try {
        Load.Ready(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiException) {
        Load.Failed(e.message ?: "The data service didn't answer. Try again in a minute.")
    } catch (e: Exception) {
        Load.Failed("Couldn't reach the race data. Check your connection and try again.")
    }
}
