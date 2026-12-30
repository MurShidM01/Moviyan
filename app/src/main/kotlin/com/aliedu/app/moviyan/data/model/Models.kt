package com.aliedu.app.moviyan.data.model

import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class ProviderKind(val label: String, val short: String) {
    MOVIEBOX("MovieBox", "MovieBox"),
    FILMYFLOW("FilmyFlow", "FilmyFlow"),
    FOURKHDHUB("4KHDHub", "4KHDHub"),
    DRAMACHI("Dramachi", "Dramachi"),
    CINEMETA("Cinemeta", "Cine"),
    CIRCLEFT("CircleFTP", "CircleFTP"),
    DHAKAFLIX("DhakaFlix", "DhakaFlix"),
    ADDONS("Addons", "Addons"),
    LOCAL("On this device", "Local");
}

@Serializable
enum class MediaType { MOVIE, SERIES }

@Serializable
data class MediaId(val provider: ProviderKind, val value: String) {
    val key: String get() = "${provider.name}:$value"
}

@Serializable
data class CatalogItem(
    val id: MediaId,
    val title: String,
    val type: MediaType,
    val year: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val seasonCount: Int? = null,
    val rating: String? = null,
    val genres: List<String> = emptyList(),
)

@Serializable
data class Episode(
    val season: Int,
    val number: Int,
    val title: String? = null,
    val overview: String? = null,
)

@Serializable
data class Season(val number: Int, val episodes: List<Episode>)

@Serializable
data class AudioTrack(val subjectId: String, val language: String, val label: String)

@Serializable
data class MediaDetails(
    val id: MediaId,
    val title: String,
    val type: MediaType,
    val year: String? = null,
    val description: String? = null,
    val tagline: String? = null,
    val rating: String? = null,
    val director: String? = null,
    val stars: String? = null,
    val prints: String? = null,
    val audios: String? = null,
    val poster: String? = null,
    val duration: String? = null,
    val genres: List<String> = emptyList(),
    val seasons: List<Season> = emptyList(),
    val dubs: List<AudioTrack> = emptyList(),
    /** Direct preview/trailer stream, when the provider offers one. */
    val trailerUrl: String? = null,
) {
    val isSeries: Boolean get() = type == MediaType.SERIES || seasons.isNotEmpty()
}

@Serializable
data class Header(val name: String, val value: String)

@Serializable
data class SourceMirror(
    val label: String,
    val url: String,
    val headers: List<Header> = emptyList(),
    val direct: Boolean = false,
)

@Serializable
data class Release(
    val provider: ProviderKind,
    val filename: String,
    val quality: String? = null,
    val codec: String? = null,
    val language: String? = null,
    val sizeBytes: Long? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val mirrors: List<SourceMirror> = emptyList(),
    val resourceId: String? = null,
    val subtitle: String? = null,
) {
    val resolution: Int
        get() {
            val q = quality?.trim()?.lowercase() ?: return 1080
            if (q == "4k" || q == "uhd") return 2160
            return q.trimEnd('p').toIntOrNull() ?: 1080
        }
    /** Mirror name with the site's "Download" verb stripped off. */
    val sourceLabel: String
        get() = (mirrors.firstOrNull()?.label ?: provider.short)
            .replace(Regex("^download\\s+", RegexOption.IGNORE_CASE), "")
            .trim()
    val directUrl: String? get() = mirrors.firstOrNull()?.url

    /**
     * Stable identity for selection sets and deduplication. MovieBox hands out
     * several resources that share one display title (for example a 360p and a
     * 480p file both called "Pathaan"), so the filename alone cannot tell them
     * apart.
     */
    val key: String
        get() = buildString {
            append(provider.name)
            append(':').append(season ?: 0).append('x').append(episode ?: 0)
            append(':').append(quality.orEmpty())
            // Keep the full mirror URL: 4KHDHub's mirrors all share the
            // greenmotors.club host and only differ in the ?id= query, so
            // stripping it collapsed every release into one selection key.
            append(':').append(resourceId ?: directUrl ?: filename)
            append(':').append(filename)
        }
}

/** An adaptive manifest (.mpd / .m3u8) cannot be saved as a single file. */
val Release.isStreamOnly: Boolean
    get() = mirrors.isNotEmpty() && mirrors.all { mirror ->
        val path = mirror.url.substringBefore('?').substringBefore('#').lowercase()
        path.endsWith(".mpd") || path.endsWith(".m3u8")
    }

@Serializable
data class Subtitle(val name: String, val url: String, val lang: String? = null)

data class PlaybackSource(
    val url: String,
    val headers: List<Header> = emptyList(),
    val subtitles: List<Subtitle> = emptyList(),
    val label: String = "",
    val mimeHint: String? = null,
)

data class HomeRow(val title: String, val items: List<CatalogItem>)

data class ProviderFailure(val provider: ProviderKind, val message: String)

data class SearchBundle(
    val items: List<CatalogItem>,
    val failures: List<ProviderFailure> = emptyList(),
)

data class ReleaseBundle(
    val releases: List<Release>,
    val subtitles: List<Subtitle> = emptyList(),
    val failures: List<ProviderFailure> = emptyList(),
)

fun formatSize(bytes: Long?): String? {
    if (bytes == null || bytes <= 0) return null
    val gb = bytes / 1_073_741_824.0
    if (gb >= 1.0) return String.format(Locale.US, "%.1f GB", gb)
    val mb = bytes / 1_048_576.0
    if (mb >= 1.0) return String.format(Locale.US, "%.0f MB", mb)
    return String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}
