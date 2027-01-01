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
import app.undercut.data.canRemind
import app.undercut.data.followCalendar
import app.undercut.data.reminderFor
import app.undercut.data.reminderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ready<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

/** iOS keeps at most 64 waiting notifications for an app. */
private const val MostScheduled = 60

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
        setReminders(prefs.reminders.filterValues { it.at > now })
    }

    private fun change(f: Prefs.() -> Prefs) { prefs = prefs.f(); prefs.save(store) }

    fun toggleGuard() = change { copy(guard = !guard) }
    fun open(round: Round) = change { open(round.key) }
    fun hide(round: Round) = change { hide(round.key) }
    fun toggleFollow(id: String) = change { copy(following = if (id in following) following - id else following + id) }

    fun hasReminder(round: Round, slot: Slot) = reminderId(round, slot) in prefs.reminders
    fun toggleReminder(round: Round, slot: Slot) {
        val id = reminderId(round, slot)
        if (id in prefs.reminders) setReminders(prefs.reminders - id)
        else if (slot.canRemind(Clock.System.now())) setReminders(prefs.reminders + (id to reminderFor(round, slot)))
    }

    /** Sets every reminder still possible for [round], or clears them if they're all set already. */
    fun toggleWeekend(round: Round) {
        val now = Clock.System.now()
        val all = round.slots.filter { it.canRemind(now) }.associate { reminderId(round, it) to reminderFor(round, it) }
        setReminders(if (prefs.reminders.keys.containsAll(all.keys)) prefs.reminders - all.keys else prefs.reminders + all)
    }

    /** Saves [next] and hands the soonest ones to the phone. The rest get their turn when the app is next opened. */
    private fun setReminders(next: Map<String, Reminder>) {
        val before = prefs.reminders
        if (next != before) change { copy(reminders = next) }
        val soonest = next.entries.sortedBy { it.value.at }.take(MostScheduled)
        val keep = soonest.mapTo(HashSet()) { it.key }
        ((before.keys + next.keys) - keep).forEach(::cancelReminder)
        soonest.forEach { (id, r) -> scheduleReminder(id, r) }
    }

    /** Shows the saved season straight away, then replaces it with a fresh one if there's a connection. */
    fun loadSeason() {
        if (season !is Load.Ready) season = Load.Loading
        scope.launch {
            if (season !is Load.Ready) attempt { repo.season(savedOnly = true) }.let { if (it is Load.Ready) season = it }
            val fresh = attempt { repo.season() }
            if (fresh is Load.Ready || season !is Load.Ready) season = fresh
            // Sessions get moved. Their reminders move with them.
            if (fresh is Load.Ready) {
                val moved = followCalendar(prefs.reminders, fresh.value.rounds, Clock.System.now())
                if (moved != prefs.reminders) setReminders(moved)
            }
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
