package app.undercut.data

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Turns the two open data sources into the app's model. */
class Repository(private val api: Api) {
    private var season: Season? = null

    /** The drivers of the season that has results. */
    private val known get() = season?.let { it.last ?: it }?.drivers?.values.orEmpty()
    private val traces = mutableMapOf<String, SpeedTrace?>()
    private val replays = mutableMapOf<String, Replay>()

    /** With [savedOnly], the season as it was last saved, without touching the network. */
    suspend fun season(savedOnly: Boolean = false): Season = withContext(Dispatchers.Default) {
        Circuits.load()
        val (year, races) = api.schedule(savedOnly = savedOnly)
        // The data service moves to the new year on 1 January, before that year has a calendar or a result.
        val before = (year.toInt() - 1).toString()
        val found = if (races.isEmpty()) past(before, savedOnly) else {
            val now = build(year, races, savedOnly)
            if (now.results.isNotEmpty()) now else now.copy(last = try {
                past(before, savedOnly)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null // The new calendar is still worth showing by itself.
            })
        }
        found.also { season = it }
    }

    private suspend fun past(year: String, savedOnly: Boolean): Season {
        val races = api.schedule(year, savedOnly).second
        if (races.isEmpty()) throw ApiException("The calendar came back empty. Try again in a minute.")
        return build(year, races, savedOnly)
    }

    private suspend fun build(year: String, races: List<RaceDto>, savedOnly: Boolean): Season {
        val (results, sprints, colours) = coroutineScope {
            val r = async { api.results(year, savedOnly) }
            val s = async { runCatching { api.sprints(year, savedOnly) }.getOrDefault(emptyList()) }
            val c = async { runCatching { openF1Colours(year.toInt(), savedOnly) }.getOrDefault(emptyMap()) }
            Triple(r.await(), s.await(), c.await())
        }
        val byRound = results.associateBy { it.round.toInt() }
        val sprintByRound = sprints.associateBy { it.round.toInt() }

        val drivers = LinkedHashMap<String, Driver>()
        val teams = LinkedHashMap<String, Team>()
        // The latest entry wins, so a driver who changed team mid-season shows the current one.
        for (r in (results + sprints).sortedBy { it.round.toInt() }) for (x in r.results + r.sprintResults) {
            val d = x.driver
            val of = colours[fold(d.familyName)]
            val team = teams.getOrPut(x.constructor.constructorId) {
                Team(x.constructor.constructorId, x.constructor.name, of?.second ?: fallback(teams.size))
            }
            drivers[d.driverId] = Driver(
                d.driverId, d.givenName, d.familyName, d.code ?: d.familyName.take(3).uppercase(),
                d.permanentNumber?.toIntOrNull() ?: of?.first, team.id, team.name, team.color,
            )
        }

        val scores = byRound.keys.sorted().map { n ->
            val pts = HashMap<String, Double>()
            val pos = HashMap<String, Int>()
            val team = HashMap<String, String>()
            byRound[n]!!.results.forEach {
                pts[it.driver.driverId] = (pts[it.driver.driverId] ?: 0.0) + it.points.toDouble()
                pos[it.driver.driverId] = it.position.toInt(); team[it.driver.driverId] = it.constructor.constructorId
            }
            sprintByRound[n]?.sprintResults?.forEach { pts[it.driver.driverId] = (pts[it.driver.driverId] ?: 0.0) + it.points.toDouble(); team.getOrPut(it.driver.driverId) { it.constructor.constructorId } }
            RoundScore(n, pts, pos, team)
        }

        var nextSeen = false
        val rounds = races.mapIndexed { i, r ->
            val n = r.round.toInt()
            val done = n in byRound
            val state = when { done -> RoundState.Done; !nextSeen -> { nextSeen = true; RoundState.Next }; else -> RoundState.Later }
            toRound(r, i, state, byRound[n])
        }
        return Season(year, rounds, drivers, teams, scores)
    }

    private fun toRound(r: RaceDto, index: Int, state: RoundState, result: RaceDto?): Round {
        val loc = r.circuit.location
        val slots = listOfNotNull(
            r.practice1?.let { Slot("Practice 1", at(it.date, it.time)) },
            r.practice2?.let { Slot("Practice 2", at(it.date, it.time)) },
            r.practice3?.let { Slot("Practice 3", at(it.date, it.time)) },
            r.sprintQualifying?.let { Slot("Sprint qualifying", at(it.date, it.time)) },
            r.sprint?.let { Slot("Sprint", at(it.date, it.time)) },
            r.qualifying?.let { Slot("Qualifying", at(it.date, it.time)) },
            Slot("Race", at(r.date, r.time)),
        ).sortedBy { it.start }
        return Round(
            year = r.season,
            number = r.round.toInt(),
            place = clean(loc.locality),
            country = loc.country,
            circuitName = clean(r.circuit.circuitName),
            circuit = Circuits.near(loc.lat.toDouble(), loc.long.toDouble()),
            raceStart = at(r.date, r.time),
            slots = slots,
            state = state,
            palette = Palettes[index % Palettes.size],
            laps = result?.results?.maxOfOrNull { it.laps.toIntOrNull() ?: 0 },
            podium = result?.results?.sortedBy { it.position.toInt() }?.take(3)?.map { it.driver.driverId }.orEmpty(),
            grid = result?.results?.associate { it.driver.driverId to (it.grid.toIntOrNull()?.takeIf { g -> g > 0 } ?: 99) }.orEmpty(),
        )
    }

    // OpenF1 ------------------------------------------------------------------------------------

    /** Family name (folded) to car number and team colour, from the season's latest race. */
    private suspend fun openF1Colours(year: Int, savedOnly: Boolean): Map<String, Pair<Int, Color>> {
        val s = api.raceSessions(year, savedOnly).sortedBy { it.dateStart }
            .lastOrNull { Instant.parse(it.dateStart) + 3.hours < Clock.System.now() } ?: return emptyMap()
        return api.drivers(s.sessionKey, savedOnly).mapNotNull { d ->
            val c = d.teamColour?.let(::hex) ?: return@mapNotNull null
            fold(d.lastName ?: return@mapNotNull null) to (d.number to c)
        }.toMap()
    }

    /** The OpenF1 session of a finished race, once its laps can be complete. */
    private suspend fun sessionFor(round: Round): OfSession? {
        if (round.raceStart + 3.hours > Clock.System.now()) return null
        fun off(s: OfSession) = (Instant.parse(s.dateStart) - round.raceStart).absoluteValue
        return api.raceSessions(round.year.toInt()).minByOrNull { off(it) }?.takeIf { off(it) < 1.days }
    }

    /** Speed around the fastest race lap of a finished round, or null where OpenF1 has no data. */
    suspend fun speedTrace(round: Round): SpeedTrace? = withContext(Dispatchers.Default) {
        if (round.state != RoundState.Done) return@withContext null
        if (round.key in traces) return@withContext traces[round.key]
        val s = sessionFor(round) ?: return@withContext null
        val lap = api.laps(s.sessionKey).filter { it.duration != null && it.dateStart != null && it.pitOut != true }
            .minByOrNull { it.duration!! } ?: return@withContext null
        val from = Instant.parse(lap.dateStart!!)
        val to = from + lap.duration!!.seconds
        val samples = api.carData(s.sessionKey, lap.number, iso(from), iso(to + 1.seconds))
            .map { Instant.parse(it.date) to it.speed }
            .filter { it.first in from..to }
            .sortedBy { it.first }
        if (samples.size < 20) return@withContext null
        // Distance from speed × time, then speed resampled at 200 even steps of distance.
        val dist = DoubleArray(samples.size)
        for (i in 1 until samples.size) {
            val dt = (samples[i].first - samples[i - 1].first).inWholeMilliseconds / 1000.0
            dist[i] = dist[i - 1] + (samples[i].second + samples[i - 1].second) / 2.0 / 3.6 * dt
        }
        var j = 0
        val kmh = FloatArray(200) { k ->
            val d = dist.last() * k / 200
            while (j < dist.size - 2 && dist[j + 1] < d) j++
            val u = ((d - dist[j]) / (dist[j + 1] - dist[j]).coerceAtLeast(1e-6)).coerceIn(0.0, 1.0)
            (samples[j].second + (samples[j + 1].second - samples[j].second) * u).toFloat()
        }
        val who = known.firstOrNull { it.number == lap.number }?.family
            ?: api.drivers(s.sessionKey).firstOrNull { it.number == lap.number }?.lastName ?: "Car ${lap.number}"
        SpeedTrace(kmh, who, lap.duration!!, Circuits.align(round.circuit, kmh)).also { traces[round.key] = it }
    }

    /** Any finished race from 2023 on, rebuilt lap by lap from OpenF1's historical laps and stints. */
    suspend fun replay(round: Round): Replay = withContext(Dispatchers.Default) {
        replays[round.key]?.let { return@withContext it }
        val s = sessionFor(round) ?: throw ApiException("No lap data for ${round.place} yet. It's usually ready a few hours after the finish.")
        val (ofDrivers, laps, stints) = coroutineScope {
            val a = async { api.drivers(s.sessionKey) }
            val b = async { api.laps(s.sessionKey) }
            val c = async { runCatching { api.stints(s.sessionKey) }.getOrDefault(emptyList()) }
            Triple(a.await(), b.await(), c.await())
        }
        val line = runCatching { speedTrace(round)?.line }.getOrNull() ?: round.circuit.line
        buildReplay(round, known, ofDrivers, laps, stints, line, Instant.parse(s.dateStart)).also { replays[round.key] = it }
    }

    companion object {
        fun buildReplay(
            round: Round, known: Collection<Driver>, ofDrivers: List<OfDriver>, laps: List<OfLap>, stints: List<OfStint>,
            line: LapLine, start: Instant,
        ): Replay {
            val t0 = laps.filter { it.lap == 1 }.mapNotNull { it.dateStart }.minOfOrNull { Instant.parse(it) }
                // Lap 1 often has no start time. Work back from the earliest lap 2 through its lap 1.
                ?: laps.filter { it.lap == 2 && it.dateStart != null }.minByOrNull { it.dateStart!! }?.let { two ->
                    laps.firstOrNull { it.lap == 1 && it.number == two.number }?.duration?.let { Instant.parse(two.dateStart!!) - it.seconds }
                } ?: start
            fun at(iso: String) = (Instant.parse(iso) - t0).inWholeMilliseconds / 1000.0
            val cars = ofDrivers.distinctBy { it.number }.mapNotNull { d ->
                val mine = laps.filter { it.number == d.number }.sortedBy { it.lap }
                if (mine.isEmpty()) return@mapNotNull null
                val starts = ArrayList<Double>()
                val times = ArrayList<LapTimes>()
                var clock = mine.first().dateStart?.let(::at)?.coerceAtLeast(0.0) ?: 0.0
                for ((i, l) in mine.withIndex()) {
                    l.dateStart?.let { iso -> clock = maxOf(at(iso), starts.lastOrNull() ?: 0.0) }
                    val end = mine.getOrNull(i + 1)?.dateStart?.let(::at) ?: l.duration?.let { clock + it } ?: break
                    starts += clock
                    times += LapTimes(l.duration, listOf(l.sector1, l.sector2, l.sector3))
                    clock = maxOf(end, clock + 1)
                }
                if (times.isEmpty()) return@mapNotNull null
                starts += clock
                val driver = known.firstOrNull { fold(it.family) == fold(d.lastName ?: "") } ?: Driver(
                    id = "n${d.number}", given = d.firstName ?: "", family = d.lastName ?: "Car ${d.number}",
                    code = d.acronym ?: "", number = d.number, teamId = d.teamName ?: "", teamName = d.teamName ?: "",
                    color = d.teamColour?.let(::hex) ?: fallback(d.number),
                )
                ReplayCar(driver, round.grid[driver.id] ?: 99, starts.toDoubleArray(), times, stints.filter { it.number == d.number }.mapNotNull { st ->
                    val a = st.lapStart ?: return@mapNotNull null
                    (a..(st.lapEnd ?: 999)) to (st.compound ?: return@mapNotNull null)
                })
            }
            if (cars.isEmpty()) throw ApiException("That race has no lap data yet.")
            return Replay(round, laps.maxOf { it.lap }, cars, line)
        }

        private val dropWords = Regex("""\b(grand prix|formula ?(1|one)|f1)\b""", RegexOption.IGNORE_CASE)

        /** Keeps championship trademarks out of anything shown on screen. */
        fun clean(s: String) = s.replace(dropWords, "").replace(Regex("\\s{2,}"), " ").trim()

        fun fold(s: String) = s.lowercase()
            .replace(Regex("[àáâãäå]"), "a").replace(Regex("[èéêë]"), "e").replace(Regex("[ìíîï]"), "i")
            .replace(Regex("[òóôõöø]"), "o").replace(Regex("[ùúûü]"), "u").replace("ñ", "n").replace("ç", "c")
            .replace(Regex("[^a-z]"), "")

        fun at(date: String, time: String?): Instant = Instant.parse("${date}T${time ?: "12:00:00Z"}")
        fun iso(i: Instant) = i.toString().substringBefore('.').removeSuffix("Z") + "Z"
        fun hex(s: String): Color? = s.removePrefix("#").toLongOrNull(16)?.let { Color(0xFF000000 or it) }
        fun fallback(i: Int) = Fallback[((i % Fallback.size) + Fallback.size) % Fallback.size]

        private val Fallback = listOf(0xFFFFC933, 0xFF57CFEA, 0xFFFF8F52, 0xFF7FDDB0, 0xFFF49AC1, 0xFFD8D2C6, 0xFFB8A6FF, 0xFFFF6B6B, 0xFF9AD94A, 0xFF6FA8FF).map(::Color)
    }
}

