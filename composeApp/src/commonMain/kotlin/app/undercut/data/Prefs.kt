package app.undercut.data

import app.undercut.Store
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/**
 * Everything the person has chosen. Written to disk on every change, so an update or a restart
 * never switches the spoiler guard off.
 */
@Serializable
data class Prefs(
    val guard: Boolean = true,
    /** Races finished after this moment start hidden. Set once, a week before the first launch. */
    val since: Long = 0,
    /** Rounds whose result has been opened or replayed to the flag, as "2026-14". */
    val opened: Set<String> = emptySet(),
    /** Rounds hidden again by hand. */
    val hidden: Set<String> = emptySet(),
    val following: Set<String> = emptySet(),
    val reminders: Map<String, Reminder> = emptyMap(),
) {
    fun isHidden(key: String, raceStart: Long) = guard && (key in hidden || (raceStart > since && key !in opened))
    fun open(key: String) = copy(opened = opened + key, hidden = hidden - key)
    fun hide(key: String) = copy(guard = true, opened = opened - key, hidden = hidden + key)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun load(store: Store): Prefs {
            val saved = store.read("prefs.json")?.let { runCatching { json.decodeFromString<Prefs>(it) }.getOrNull() }
            return saved ?: Prefs(since = (Clock.System.now() - 7.days).toEpochMilliseconds()).also { it.save(store) }
        }
    }

    fun save(store: Store) = store.write("prefs.json", json.encodeToString(serializer(), this))
}

/** A session reminder. It only ever says that something is about to start. */
@Serializable
data class Reminder(val title: String, val text: String, val at: Long)
