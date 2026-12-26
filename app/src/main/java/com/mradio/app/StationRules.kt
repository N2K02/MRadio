package com.mradio.app

/** Items the player can hold that are not stations in the library. */
internal object TransientStations {
    const val ALARM_TONE = "alarm:tone"
    fun isAlarm(id: String?): Boolean = id == ALARM_TONE
    fun isTransient(id: String?): Boolean = isAlarm(id) || id?.startsWith("external:") == true
}

/** Stations accepted from a backup file. */
internal object BackupRules {
    private const val MAX_STREAMS = 60

    /** Streema stations are saved before their stream link is known, so theirs may be empty. */
    fun validStreams(station: Station): Boolean =
        (station.streams.isNotEmpty() || station.streemaSlug != null) &&
            station.streams.size <= MAX_STREAMS &&
            station.streams.all { url ->
                url.length <= 2048 && (url.startsWith("https://", true) || url.startsWith("http://", true))
            }
}

/** Stations for "Recently played" on Home. Favourites are already listed just below it. */
internal object RecentStations {
    const val LIMIT = 10

    fun forHome(
        recent: List<Station>, favouriteIds: Collection<String>, hiddenNames: Set<String>, currentId: String?,
    ): List<Station> = recent.filterNot {
        it.id == currentId || it.id in favouriteIds || normalizeName(it.name) in hiddenNames ||
            TransientStations.isTransient(it.id)
    }.distinctBy { it.id }.take(LIMIT)
}
