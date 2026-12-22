package app.undercut.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Jolpica (Ergast-compatible) responses. Only the fields the app uses.

@Serializable
class JolpicaEnvelope(@SerialName("MRData") val data: MRData)

@Serializable
class MRData(
    val limit: String = "30",
    val offset: String = "0",
    val total: String = "0",
    @SerialName("RaceTable") val raceTable: RaceTable? = null,
)

@Serializable
class RaceTable(val season: String = "", @SerialName("Races") val races: List<RaceDto> = emptyList())

@Serializable
class RaceDto(
    val season: String,
    val round: String,
    val date: String,
    val time: String? = null,
    @SerialName("Circuit") val circuit: CircuitDto,
    @SerialName("FirstPractice") val practice1: SlotDto? = null,
    @SerialName("SecondPractice") val practice2: SlotDto? = null,
    @SerialName("ThirdPractice") val practice3: SlotDto? = null,
    @SerialName("SprintQualifying") val sprintQualifying: SlotDto? = null,
    @SerialName("Sprint") val sprint: SlotDto? = null,
    @SerialName("Qualifying") val qualifying: SlotDto? = null,
    @SerialName("Results") val results: List<ResultDto> = emptyList(),
    @SerialName("SprintResults") val sprintResults: List<ResultDto> = emptyList(),
)

@Serializable
class SlotDto(val date: String, val time: String? = null)

@Serializable
class CircuitDto(
    val circuitId: String,
    val circuitName: String,
    @SerialName("Location") val location: LocationDto,
)

@Serializable
class LocationDto(val lat: String, val long: String, val locality: String, val country: String)

@Serializable
class ResultDto(
    val position: String,
    val points: String = "0",
    val grid: String = "0",
    val laps: String = "0",
    val status: String = "",
    @SerialName("Driver") val driver: DriverDto,
    @SerialName("Constructor") val constructor: ConstructorDto,
)

@Serializable
class DriverDto(
    val driverId: String,
    val permanentNumber: String? = null,
    val code: String? = null,
    val givenName: String,
    val familyName: String,
)

@Serializable
class ConstructorDto(val constructorId: String, val name: String)

// OpenF1 responses (historical endpoints, free without an account).

@Serializable
class OfSession(
    @SerialName("session_key") val sessionKey: Int,
    @SerialName("session_name") val sessionName: String = "",
    @SerialName("session_type") val sessionType: String = "",
    @SerialName("date_start") val dateStart: String,
    @SerialName("date_end") val dateEnd: String? = null,
    val location: String = "",
    @SerialName("country_name") val countryName: String = "",
    val year: Int = 0,
)

@Serializable
class OfDriver(
    @SerialName("driver_number") val number: Int,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    @SerialName("name_acronym") val acronym: String? = null,
    @SerialName("team_name") val teamName: String? = null,
    @SerialName("team_colour") val teamColour: String? = null,
)

@Serializable
class OfLap(
    @SerialName("driver_number") val number: Int,
    @SerialName("lap_number") val lap: Int,
    @SerialName("date_start") val dateStart: String? = null,
    @SerialName("lap_duration") val duration: Double? = null,
    @SerialName("duration_sector_1") val sector1: Double? = null,
    @SerialName("duration_sector_2") val sector2: Double? = null,
    @SerialName("duration_sector_3") val sector3: Double? = null,
    @SerialName("is_pit_out_lap") val pitOut: Boolean? = null,
)

@Serializable
class OfStint(
    @SerialName("driver_number") val number: Int,
    @SerialName("lap_start") val lapStart: Int? = null,
    @SerialName("lap_end") val lapEnd: Int? = null,
    val compound: String? = null,
)

@Serializable
class OfCarData(val date: String, val speed: Int = 0)
