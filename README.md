# Gridline

A free, ad-free companion for open-wheel racing fans, built with Compose Multiplatform for Android, iOS and desktop.

- **Spoiler guard:** a finished race stays hidden everywhere until you open its result or watch its replay.
- **Replay:** any finished race since 2023, lap by lap, on the real circuit.
- **Timing:** every car on one screen, with gap, last lap, three sectors and tyre.
- **Race weekend:** the fastest lap painted onto the circuit by speed, and sessions in your own time zone.
- **Standings:** play the season round by round.

Gridline is unofficial. It is not associated in any way with the Formula 1 companies, the FIA, or any team or driver. F1, FORMULA 1, GRAND PRIX and related marks are trademarks of Formula One Licensing B.V.

**Status:** In development. Every pull request is built for Android, desktop and iOS.

## Run it

| Target  | Command |
|---------|---------|
| Desktop | `./gradlew :composeApp:run` |
| Android | `./gradlew :composeApp:installDebug` |
| iOS     | Open `iosApp/iosApp.xcodeproj` in Xcode 26 or later, choose your team under Signing & Capabilities, and run. To install a build of your own, change the bundle ID in `iosApp/Configuration/Config.xcconfig`. |

The versions in `gradle/libs.versions.toml` are a set known to work together. To move to newer ones, take the whole set from the KMP wizard at once.

## Where the data comes from

| What | Source | Terms |
|------|--------|-------|
| Calendar, results, sprint results, standings | Jolpica (`api.jolpi.ca/ergast/f1`), the Ergast successor | CC BY-NC-SA 4.0, non-commercial only. Run by volunteers and rate-limited: `Api.download()` spaces calls 350 ms apart and waits as long as `Retry-After` asks. |
| Team colours, car numbers, laps, tyre stints, car speed | OpenF1 (`api.openf1.org/v1`) | CC BY-NC-SA 4.0, non-commercial only. Historical data from 2023 needs no key. Live timing needs their paid plan, so the app replays finished races instead: any round from 2023 on. |
| Circuit outlines | `bacinger/f1-circuits` GeoJSON, MIT licence | Converted to `composeResources/files/circuits.json`: 128 points per circuit, all drawn in the same direction so any two blend smoothly. Each round is matched to the nearest outline by coordinates. |
| Font | Archivo and Archivo Italic variable fonts, SIL Open Font License | `composeResources/font`, with OFL.txt beside it. |

## Keeping trademarks off the screen

- Titles are the town (Melbourne, Suzuka), never the event name.
- `Repository.clean()` strips "Grand Prix", "Formula 1/One" and "F1" from every circuit and team name before display.
- The car is drawn for this app (`ui/Cars.kt`): no real chassis, livery, sponsor or photo.
- No championship logo, typeface or broadcast graphic. Kerbs, start lights, tyre letters and purple/green/yellow times are common to all motorsport.
- Driver and team names are real, and used only to say who raced.

## Spoilers

A race that finishes stays hidden until its result is opened or its replay reaches the flag.

- `Season.guarded()` strips hidden results before any screen gets the season, so nothing can flash up while loading.
- Standings and driver pages stop at the round before the first hidden one.
- The choice is saved in `prefs.json` on every change. A failed or partial load never switches it off.
- Reminders are scheduled on the phone, from the calendar only. There is no push server, so no message can carry a result.
- If a session is moved, its reminder moves too, the next time the app is opened with a connection. A reminder for a cancelled race is removed.
- To see it working out of season: open any result, then tap "Hide again".

## Release

`fastlane ios upload` builds the iPhone app and fills in the App Store page. See [fastlane/SETUP.md](fastlane/SETUP.md).

## Between seasons

Jolpica moves "current" to the new year on 1 January, before it has a calendar or a result.

- With no calendar, the app keeps showing last season.
- With a calendar but no results, Races opens on the new season with a button to last season. Replay and Standings use last season.
- After the first race, last season drops out.

## Map

```
composeApp/src/commonMain/kotlin/app/undercut/
  App.kt             tabs, the shared circuit, the colour field, the asphalt reveal
  AppModel.kt        loading, preferences, reminders
  Store.kt           small files on disk (platform code in Platform.*.kt)
  data/Api.kt        the two data services, with saved copies for offline use
  data/Repository.kt turns the responses into Season, Round, Replay and SpeedTrace
  data/Model.kt      the model, and the spoiler guard
  data/Replay.kt     race order, gaps, sector times and their colours at any moment
  data/Circuits.kt   bundled outlines, venue matching, finding the start line from speed
  data/Prefs.kt      everything the person has chosen
  ui/Stage.kt        the circuit: road, kerbs, start line, cars, speed colours, 3D pose
  ui/Cars.kt         the two car drawings
  ui/RacesScreen.kt, WeekendSheet.kt, ReplayScreen.kt, StandingsScreen.kt, DriverScreen.kt, Chrome.kt
```

## Good to know

- Reminders use an inexact alarm on Android, so they can be a few minutes late in battery saver.
- The outlines don't mark the start line. `Circuits.align()` finds it by matching a lap's speed to the corners, so the chequered line only shows once a speed trace has loaded.
- Live timing needs OpenF1's paid plan and is not built.

## Licence

The code is under the [MIT licence](LICENSE). Race data, circuit outlines and fonts keep their own terms: see [THIRD_PARTY.md](THIRD_PARTY.md). The app shows the full licence texts under About.

What the app does with personal data is in the [privacy policy](PRIVACY.md).
