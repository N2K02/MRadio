package com.mradio.app

/** Pure validation/planning before any Library mutation or SharedPreferences write. */
internal object PlaylistImportPolicy {
    const val MAX_STATIONS = 500
    data class Entry(val name: String, val url: String)

    /** Same minimum/maximum and scheme checks as manual station creation. */
    fun validatedHost(url: String, hostWithoutCredentials: (String) -> String?): String {
        require(url.length in 10..2048 &&
            (url.startsWith("http://", true) || url.startsWith("https://", true))
        ) { "Enter a valid HTTP or HTTPS stream URL" }
        return hostWithoutCredentials(url)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Invalid stream host")
    }

    fun plan(
        content: String,
        existingUrls: Set<String>,
        currentStations: Int,
        hostWithoutCredentials: (String) -> String?,
        onNative: () -> Unit = {},
        useNative: Boolean = true,
    ): List<Entry> {
        require(content.length <= BoundedRadioInput.LOCAL_PLAYLIST_BYTES) { "Playlist is too large" }
        val entries = mutableListOf<Entry>()
        fun add(line: String, name: String?) {
            require(entries.size < MAX_STATIONS) { "Too many stations in playlist" }
            val host = validatedHost(line, hostWithoutCredentials)
            val title = name ?: host.take(100)
            require(title.length in 1..100) { "Enter a station name (up to 100 characters)" }
            entries.add(Entry(title, line))
        }
        val spans = if (useNative) NativePlaylist.offsets(content) else null
        if (spans != null) {
            for (i in spans.indices step 4) {
                val name = if (spans[i] < 0) null else content.substring(spans[i], spans[i+1])
                add(content.substring(spans[i+2], spans[i+3]), name)
            }
        } else {
            var upcomingName: String? = null
            content.removePrefix("\uFEFF").lineSequence().forEach { raw ->
                val line = raw.trim()
                if (line.startsWith("#EXTINF:", true)) {
                    upcomingName = line.substringAfter(',', "").trim().take(100).ifBlank { null }
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    add(line, upcomingName)
                    upcomingName = null
                }
            }
        }
        val seen = existingUrls.toMutableSet()
        val fresh = entries.filter { seen.add(it.url) }
        require(currentStations + fresh.size <= MAX_STATIONS) { "Custom station limit reached" }
        if (spans != null) onNative()
        return fresh
    }

    /** Save the entire validated snapshot once; publish observable state only on success. */
    fun commitBatch(count: Int, persist: () -> Boolean, rollback: () -> Unit, publish: () -> Unit): Int {
        require(count >= 0)
        if (count == 0) return 0
        val saved = try { persist() } catch (error: Exception) {
            runCatching(rollback)
            throw error
        }
        if (!saved) {
            runCatching(rollback)
            error("Could not save imported stations")
        }
        publish()
        return count
    }
}
