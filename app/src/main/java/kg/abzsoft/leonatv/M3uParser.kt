package kg.abzsoft.leonatv

/**
 * Minimal parser for M3U/M3U8 playlists.
 *
 * Supports the tags that IPTV playlists usually contain:
 * `#EXTINF` (with `tvg-logo`, `group-title`, `tvg-id` attributes), `#EXTGRP`
 * and optional `#EXTVLCOPT` lines between the channel info and its URL.
 */
object M3uParser {

    private val ATTRIBUTE_REGEX = Regex("([A-Za-z0-9_-]+)\\s*=\\s*\"([^\"]*)\"")

    fun parse(content: String): List<Movie> {
        val movies = ArrayList<Movie>()
        var pendingName: String? = null
        var pendingLogo: String? = null
        var pendingGroup: String? = null
        var id = 0L

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    val payload = line.substringAfter(':', "")
                    val (attributesPart, name) = splitAttributesAndName(payload)

                    val attributes = ATTRIBUTE_REGEX.findAll(attributesPart)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2] }

                    pendingName = name.ifBlank { null }
                    pendingLogo = attributes["tvg-logo"]?.takeIf { it.isNotBlank() }
                    pendingGroup = attributes["group-title"]
                        ?.takeIf { it.isNotBlank() && !it.equals("No Group", ignoreCase = true) }
                }

                line.startsWith("#EXTGRP", ignoreCase = true) -> {
                    val group = line.substringAfter(':', "").trim()
                    if (group.isNotEmpty() && !group.equals("No Group", ignoreCase = true)) {
                        pendingGroup = group
                    }
                }

                line.startsWith("#") -> {
                    // #EXTM3U, #EXTVLCOPT, #EXT-X-* and other tags are not needed here.
                }

                else -> {
                    val movie = Movie()
                    movie.id = id++
                    movie.title = pendingName ?: "Channel ${id}"
                    movie.description = null
                    movie.studio = pendingGroup
                    movie.group = pendingGroup
                    movie.cardImageUrl = pendingLogo
                    movie.videoUrl = line
                    movies.add(movie)

                    pendingName = null
                    pendingLogo = null
                    pendingGroup = null
                }
            }
        }

        return movies
    }

    /**
     * Splits the text after `#EXTINF:` into the attribute part and the channel name.
     * The name starts after the last comma that is not inside quotes.
     */
    private fun splitAttributesAndName(payload: String): Pair<String, String> {
        var inQuotes = false
        var lastComma = -1
        for (index in payload.indices) {
            when (payload[index]) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) lastComma = index
            }
        }
        return if (lastComma >= 0) {
            payload.substring(0, lastComma) to payload.substring(lastComma + 1).trim()
        } else {
            "" to payload.trim()
        }
    }
}
