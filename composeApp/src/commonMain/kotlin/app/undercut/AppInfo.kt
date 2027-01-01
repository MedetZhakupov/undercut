package app.undercut

/** Keep [version] in step with `versionName` in composeApp/build.gradle.kts and iosApp/Configuration/Config.xcconfig. */
object AppInfo {
    const val version = "1.0"
    const val source = "https://github.com/MedetZhakupov/undercut"
    const val privacy = "$source/blob/main/PRIVACY.md"

    /** Sent with every request. Jolpica requires it, so that a bad release can be blocked without blocking the app. */
    const val userAgent = "Gridline/$version (+$source)"
}
