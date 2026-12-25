package app.undercut.data

import kotlin.math.abs
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** How long before a session its reminder appears. */
private val Notice = 10.minutes

/** A session reminder still makes sense only while its moment lies ahead. */
fun Slot.canRemind(now: Instant) = start - Notice > now

fun reminderId(round: Round, slot: Slot) = "${round.key}-${slot.name}"

fun reminderFor(round: Round, slot: Slot) =
    Reminder("${slot.name}, ${round.place}", "Starts in 10 minutes", (slot.start - Notice).toEpochMilliseconds())

/**
 * [saved] reminders moved to where the calendar in [rounds] has their sessions now.
 *
 * They're found by session and place first, because round numbers shift when a race is called off. A reminder
 * goes when its session has gone or is too close, and one for a season that isn't loaded stays as it is.
 */
fun followCalendar(saved: Map<String, Reminder>, rounds: List<Round>, now: Instant): Map<String, Reminder> {
    val years = rounds.mapTo(HashSet()) { it.year }
    val sessions = rounds.flatMap { r -> r.slots.map { Triple(reminderId(r, it), reminderFor(r, it), it) } }
    val out = LinkedHashMap<String, Reminder>()
    for ((id, old) in saved) {
        if (id.substringBefore('-') !in years) {
            if (old.at > now.toEpochMilliseconds()) out[id] = old
            continue
        }
        val named = sessions.filter { it.second.title == old.title }
        val found = named.firstOrNull { it.first == id }
            ?: named.minByOrNull { abs(it.second.at - old.at) }
            // The place was only renamed: same round, same session, same time.
            ?: sessions.firstOrNull { it.first == id && it.second.at == old.at }
        if (found != null && found.third.canRemind(now)) out[found.first] = found.second
    }
    return out
}
