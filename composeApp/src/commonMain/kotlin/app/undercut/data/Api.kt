package app.undercut.data

import app.undercut.AppInfo
import app.undercut.Store
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ApiException(message: String) : Exception(message)

/** An HTTP answer. [retryAfter] is the Retry-After header in seconds, when the server sent one. */
class Reply(val status: Int, val body: String, val retryAfter: Long? = null)

/**
 * Two open sources:
 * - Jolpica (api.jolpi.ca): calendar, results, standings. Volunteer-run and rate-limited, so calls are
 *   spaced out by [gate].
 * - OpenF1 (api.openf1.org): driver colours, laps, stints, car telemetry. Historical data from 2023
 *   is free; live timing needs their paid plan, which is why the app replays finished races.
 *
 * Every response is saved. A fresh copy is used as it is, and an old one is better than an error
 * message when there's no connection.
 */
class Api(private val store: Store, private val fetch: suspend (String) -> Reply = ktorFetch()) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val gate = Mutex()
    private var last = 0L

    /** When each busy service may be asked again, by host. Guarded by [gate]. */
    private val busyUntil = HashMap<String, Long>()

    /** While true, saved copies are used whatever their age, and nothing goes over the network. */
    private suspend fun text(url: String, keep: Duration, savedOnly: Boolean): String {
        val name = "api-" + url.substringAfter("://").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-')
        val saved = store.read(name)
        val body = saved?.substringAfter('\n')
        val age = saved?.substringBefore('\n')?.toLongOrNull()?.let { now() - it }
        if (body != null && (savedOnly || (age != null && age < keep.inWholeMilliseconds))) return body
        if (savedOnly) throw ApiException("Nothing saved yet.")
        return try {
            download(url).also { store.write(name, "${now()}\n$it") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            body ?: throw e
        }
    }

    private suspend fun download(url: String): String {
        val host = url.substringAfter("://").substringBefore('/')
        var refused = 0
        while (true) {
            val hold = gate.withLock {
                ((busyUntil[host] ?: 0L) - now()).also {
                    if (it <= 0) {
                        val wait = 350 - (now() - last) // OpenF1 allows 3 a second, Jolpica 4
                        if (wait > 0) delay(wait.milliseconds)
                        last = now()
                    }
                }
            }
            if (hold > 0) {
                if (hold > LongestWait.inWholeMilliseconds) throw busy(hold)
                delay(hold.milliseconds)
                continue
            }
            val reply = fetch(url)
            when {
                reply.status in 200..299 -> return reply.body
                reply.status == 429 || (reply.status == 503 && reply.retryAfter != null) -> {
                    // The server's own Retry-After wins. Every other call to this host waits too.
                    val pause = reply.retryAfter?.coerceIn(1, 86_400)?.times(1_000) ?: (2_000L shl refused)
                    gate.withLock { busyUntil[host] = maxOf(busyUntil[host] ?: 0L, now() + pause) }
                    if (++refused == 3) throw busy(pause)
                }
                else -> throw ApiException("The data service answered with an error (${reply.status}). Try again in a minute.")
            }
        }
    }

    private fun busy(millis: Long): ApiException {
        val minutes = (millis + 59_999) / 60_000
        return ApiException("The data service is busy. Try again in ${if (minutes <= 1) "a minute" else "$minutes minutes"}.")
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private suspend fun jolpica(path: String, offset: Int, keep: Duration, savedOnly: Boolean): MRData =
        json.decodeFromString<JolpicaEnvelope>(
            text("https://api.jolpi.ca/ergast/f1/$path.json?limit=100&offset=$offset", keep, savedOnly),
        ).data

    /** Pages through a race-table endpoint and merges race entries that span pages. */
    private suspend fun allRaces(path: String, savedOnly: Boolean): List<RaceDto> {
        val out = LinkedHashMap<String, RaceDto>()
        var offset = 0
        while (true) {
            val page = jolpica(path, offset, 30.minutes, savedOnly)
            for (r in page.raceTable?.races.orEmpty()) {
                val prev = out[r.round]
                out[r.round] = if (prev == null) r else RaceDto(
                    r.season, r.round, r.date, r.time, r.circuit,
                    results = prev.results + r.results, sprintResults = prev.sprintResults + r.sprintResults,
                )
            }
            offset += 100
            if (offset >= page.total.toInt()) return out.values.toList()
        }
    }

    suspend fun schedule(season: String = "current", savedOnly: Boolean = false): Pair<String, List<RaceDto>> {
        val table = jolpica(season, 0, 6.hours, savedOnly).raceTable ?: throw ApiException("The calendar came back empty. Try again in a minute.")
        return table.season to table.races
    }
    suspend fun results(season: String, savedOnly: Boolean = false) = allRaces("$season/results", savedOnly)
    suspend fun sprints(season: String, savedOnly: Boolean = false) = allRaces("$season/sprint", savedOnly)

    private suspend inline fun <reified T> openF1(query: String, keep: Duration, savedOnly: Boolean = false): T =
        json.decodeFromString<T>(text("https://api.openf1.org/v1/$query", keep, savedOnly))

    suspend fun raceSessions(year: Int, savedOnly: Boolean = false): List<OfSession> =
        openF1("sessions?year=$year&session_name=Race", 6.hours, savedOnly)
    suspend fun drivers(session: Int, savedOnly: Boolean = false): List<OfDriver> =
        openF1("drivers?session_key=$session", Forever, savedOnly)
    suspend fun laps(session: Int): List<OfLap> = openF1("laps?session_key=$session", Forever)
    suspend fun stints(session: Int): List<OfStint> = openF1("stints?session_key=$session", Forever)

    /**
     * Car telemetry for one driver between two UTC times written with a Z (no + in the query).
     * The caller filters by time again, so the result is right even if the server ignores the range.
     */
    suspend fun carData(session: Int, driver: Int, from: String, to: String): List<OfCarData> =
        openF1("car_data?session_key=$session&driver_number=$driver&date%3E$from&date%3C$to", Forever)

    private companion object {
        /** Finished races don't change. */
        val Forever = Duration.INFINITE

        /** Asked to wait longer than this, show the saved copy or a message instead of a spinner. */
        val LongestWait = 15.seconds
    }
}

private fun ktorFetch(): suspend (String) -> Reply {
    val client = HttpClient {
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
        install(UserAgent) { agent = AppInfo.userAgent }
    }
    return { url -> val r: HttpResponse = client.get(url); Reply(r.status.value, r.bodyAsText(), r.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()) }
}
