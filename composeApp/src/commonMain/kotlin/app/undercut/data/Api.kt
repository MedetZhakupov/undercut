package app.undercut.data

import app.undercut.AppInfo
import app.undercut.Store
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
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

class ApiException(message: String) : Exception(message)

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
class Api(private val store: Store, private val fetch: suspend (String) -> Pair<Int, String> = ktorFetch()) {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; coerceInputValues = true }
    private val gate = Mutex()
    private var last = 0L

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
        for (attempt in 0 until 3) {
            gate.withLock {
                val wait = 350 - (now() - last) // OpenF1 allows 3 a second, Jolpica 4
                if (wait > 0) delay(wait.milliseconds)
                last = now()
            }
            val (status, body) = fetch(url)
            when (status) {
                in 200..299 -> return body
                429 -> delay((2_000L shl attempt).milliseconds)
                else -> throw ApiException("The data service answered with an error ($status). Try again in a minute.")
            }
        }
        throw ApiException("The data service is busy. Try again in a minute.")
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
    }
}

private fun ktorFetch(): suspend (String) -> Pair<Int, String> {
    val client = HttpClient {
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
        install(UserAgent) { agent = AppInfo.userAgent }
    }
    return { url -> val r: HttpResponse = client.get(url); r.status.value to r.bodyAsText() }
}
