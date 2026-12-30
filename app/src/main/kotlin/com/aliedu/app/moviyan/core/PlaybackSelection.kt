package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.Release

/**
 * Chooses a source for playback. Providers sort releases by resolution, which
 * makes the default "auto" pick a 4K HEVC/Dolby Vision remux even on devices
 * whose decoders reject it. Prefer the most widely decodable codec first and
 * fall back to resolution only within the same codec tier.
 */
object PlaybackSelection {
    const val VIDEO_H264 = "video/avc"
    const val VIDEO_HEVC = "video/hevc"
    const val VIDEO_AV1 = "video/av01"

    fun choose(
        releases: List<Release>,
        preferredQuality: String,
        supportedMimes: Set<String>,
    ): Release? = ranked(releases, preferredQuality, supportedMimes).firstOrNull()

    /**
     * All releases in the order playback should try them: the preferred
     * quality first when this device can decode it, then other compatible
     * files, and only then codecs the device reports as unsupported. Used as
     * a fallback chain when the first release cannot produce a playable
     * stream (for example a mirror that only serves an extracted archive).
     */
    fun ranked(
        releases: List<Release>,
        preferredQuality: String,
        supportedMimes: Set<String>,
    ): List<Release> {
        if (releases.isEmpty()) return emptyList()
        val quality = preferredQuality.trim()
        val matching = if (quality.isBlank() || quality.equals("auto", true)) {
            releases
        } else {
            releases.filter { it.quality?.equals(quality, true) == true }
        }
        val compatible = releases.filter { codecRank(it.codec, supportedMimes) > 0 }
        val primary = when {
            matching.isEmpty() -> compatible.ifEmpty { releases }
            // The requested quality exists but only in codecs this device
            // cannot decode: fall back to a compatible file rather than
            // handing ExoPlayer a guaranteed format error.
            matching.any { codecRank(it.codec, supportedMimes) > 0 } ->
                matching.filter { codecRank(it.codec, supportedMimes) > 0 }
            compatible.isNotEmpty() -> compatible
            else -> releases
        }
        val comparator = ranking(supportedMimes, descendingResolution = true)
        val primaryKeys = primary.mapTo(mutableSetOf()) { it.key }
        return buildList {
            addAll(primary.sortedWith(comparator))
            addAll(
                compatible.filterNot { it.key in primaryKeys }.sortedWith(comparator)
            )
            addAll(
                releases.filterNot { it.key in primaryKeys }
                    .filter { codecRank(it.codec, supportedMimes) == 0 }
                    .sortedWith(comparator)
            )
        }.distinctBy { it.key }
    }

    /** Lightest decodable release, used for the muted inline preview. */
    fun chooseLightest(
        releases: List<Release>,
        supportedMimes: Set<String>,
    ): Release? {
        if (releases.isEmpty()) return null
        return releases.sortedWith(ranking(supportedMimes, descendingResolution = false)).firstOrNull()
    }

    internal fun codecRank(codec: String?, supportedMimes: Set<String>): Int {
        val supported = supportedMimes.mapTo(mutableSetOf()) { it.lowercase() }
        if (supported.isEmpty()) supported += VIDEO_H264
        return when (codec?.trim()?.uppercase()) {
            "H.264" -> 3
            null, "" -> 2
            "HEVC" -> if (VIDEO_HEVC in supported) 2 else 0
            "AV1" -> if (VIDEO_AV1 in supported) 1 else 0
            else -> 2
        }
    }

    private fun ranking(
        supportedMimes: Set<String>,
        descendingResolution: Boolean,
    ): Comparator<Release> {
        val resolutionOrder = if (descendingResolution) {
            compareByDescending<Release> { it.resolution }
        } else {
            compareBy<Release> { it.resolution }
        }
        return compareByDescending<Release> { codecRank(it.codec, supportedMimes) }
            .then(resolutionOrder)
            .thenByDescending { it.sizeBytes ?: 0L }
    }
}
