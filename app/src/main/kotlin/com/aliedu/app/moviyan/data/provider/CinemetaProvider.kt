package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.core.Net
import com.aliedu.app.moviyan.core.Text
import com.aliedu.app.moviyan.core.array
import com.aliedu.app.moviyan.core.genreList
import com.aliedu.app.moviyan.core.obj
import com.aliedu.app.moviyan.core.runCatchingCancellable
import com.aliedu.app.moviyan.core.str
import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.Episode
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Season
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.net.URLEncoder

/**
 * Cinemeta is Stremio's official metadata catalogue: real mainstream movies and
 * series with IMDb ids, ratings, posters and episode lists. It carries no
 * streams of its own, so [MediaRepository] looks the title up on the enabled
 * source providers when the viewer presses play.
 */
class CinemetaProvider : Provider {
    override val kind = ProviderKind.CINEMETA

    private val base = "https://v3-cinemeta.strem.io"
    private val catalogs = "https://cinemeta-catalogs.strem.io"

    override suspend fun search(query: String, page: Int): List<CatalogItem> = coroutineScope {
        if (query.isBlank()) return@coroutineScope emptyList()
        val q = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
        listOf("movie", "series").map { type ->
            async {
                runCatchingCancellable {
                    val raw = Net.getText("$base/catalog/$type/top/search=$q.json")
                    parseMetas(Net.json.parseToJsonElement(raw))
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten().distinctBy { it.id.key }
    }

    override suspend fun home(page: Int): List<HomeRow> = coroutineScope {
        // Stremio catalogues paginate with a `skip=N` path segment and hand out
        // 50 titles per page, so page two asks for everything after the first
        // fifty. This is what the home screen's infinite scroll walks through.
        val skip = (page.coerceAtLeast(1) - 1) * PAGE_SIZE
        val suffix = if (skip > 0) "/skip=$skip" else ""
        val shelves = listOf(
            "Popular Movies" to "$catalogs/top/catalog/movie/top$suffix.json",
            "Popular Series" to "$catalogs/top/catalog/series/top$suffix.json",
            "IMDb Featured" to "$catalogs/imdbRating/catalog/movie/imdbRating$suffix.json",
            "New Releases" to "$catalogs/year/catalog/movie/year$suffix.json",
        )
        shelves.map { (title, url) ->
            async {
                val items = runCatchingCancellable {
                    parseMetas(Net.json.parseToJsonElement(Net.getText(url)))
                }.getOrDefault(emptyList())
                if (items.isEmpty()) null else HomeRow(title, items)
            }
        }.awaitAll().filterNotNull()
    }

    private companion object {
        /** Titles Cinemeta returns per catalogue page. */
        const val PAGE_SIZE = 50
    }

    override suspend fun details(id: String): MediaDetails {
        val (type, cleanId) = splitId(id)
        val payload = Net.json.parseToJsonElement(Net.getText("$base/meta/$type/$cleanId.json"))
        val meta = payload.obj("meta") ?: error("Cinemeta title not found")

        val seasons = if (type == "series") parseSeasons(meta) else emptyList()

        return MediaDetails(
            id = MediaId(kind, "$type:$cleanId"),
            title = meta.str("name") ?: "Unknown",
            type = if (type == "series") MediaType.SERIES else MediaType.MOVIE,
            year = Text.year(meta.str("releaseInfo")),
            description = meta.str("description"),
            tagline = meta.str("tagline"),
            rating = meta.str("imdbRating"),
            director = names(meta, "director"),
            stars = names(meta, "cast"),
            poster = upgradePoster(meta.str("poster")),
            duration = meta.str("runtime"),
            genres = meta.genreList(),
            seasons = seasons,
        )
    }

    /** Cinemeta has no sources; the repository bridges to real providers. */
    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> = emptyList()

    /**
     * Cinemeta's catalogue can be filtered by genre, which is the closest thing
     * to a recommendation feed that covers every source in the app: a 4KHDHub
     * or Dramachi page can offer mainstream titles in the same genres, and
     * those open normally because a Cinemeta page bridges to every source.
     */
    override suspend fun genreRecommendations(
        genres: List<String>,
        type: MediaType,
    ): List<CatalogItem> = coroutineScope {
        val path = if (type == MediaType.SERIES) "series" else "movie"
        val lists = genres.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .map { genre ->
                async {
                    runCatchingCancellable {
                        val encoded = URLEncoder.encode(genre, "UTF-8").replace("+", "%20")
                        parseMetas(
                            Net.json.parseToJsonElement(
                                Net.getText("$catalogs/top/catalog/$path/top/genre=$encoded.json")
                            )
                        )
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()

        // Interleave the genres so the row mixes them instead of showing a
        // block of one genre followed by a block of the other.
        val mixed = mutableListOf<CatalogItem>()
        val longest = lists.maxOfOrNull { it.size } ?: 0
        for (index in 0 until longest) {
            lists.forEach { list -> list.getOrNull(index)?.let { mixed += it } }
        }
        mixed
    }

    private fun parseSeasons(meta: JsonObject): List<Season> {
        val parsed = meta.array("videos").mapNotNull { video ->
            val season = video.str("season")?.toIntOrNull() ?: return@mapNotNull null
            val number = video.str("number")?.toIntOrNull()
                ?: video.str("episode")?.toIntOrNull()
                ?: return@mapNotNull null
            Triple(season, number, video.str("name") ?: video.str("title"))
        }
        // Skip the specials shelf when real seasons exist.
        val positive = parsed.filter { it.first > 0 }
        val use = positive.ifEmpty { parsed }
        return use.groupBy { it.first }.toSortedMap().map { (number, episodes) ->
            Season(
                number,
                episodes.sortedBy { it.second }.map { Episode(number, it.second, it.third) },
            )
        }
    }

    private fun parseMetas(payload: JsonElement): List<CatalogItem> =
        payload.array("metas").mapNotNull { meta ->
            val id = meta.str("id") ?: return@mapNotNull null
            val type = meta.str("type") ?: "movie"
            val title = meta.str("name") ?: return@mapNotNull null
            CatalogItem(
                id = MediaId(kind, "$type:$id"),
                title = title,
                type = if (type == "series") MediaType.SERIES else MediaType.MOVIE,
                year = Text.year(meta.str("releaseInfo")),
                poster = upgradePoster(meta.str("poster")),
                backdrop = upgradeBackdrop(meta.str("background")),
                rating = meta.str("imdbRating"),
                genres = meta.genreList(),
            )
        }.filter { it.title.isNotBlank() }

    private fun names(meta: JsonObject, key: String): String? =
        meta.array(key).mapNotNull { it.strOrNull() }.joinToString(", ").takeIf { it.isNotBlank() }

    private fun JsonElement.strOrNull(): String? =
        runCatching { (this as? kotlinx.serialization.json.JsonPrimitive)?.content }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "null" }

    /**
     * The `images.metahub.space` edge cache answers large posters with WebP or
     * 307 redirects depending on its cache entry, which some Android image
     * decoders refuse. The `live.metahub.space` origin consistently serves JPEG
     * for both posters and backdrops, so rewrite to it while keeping the
     * higher-resolution asset.
     */
    internal fun upgradePoster(url: String?): String? =
        rewriteMetahub(url) { path ->
            path.replace("/poster/small/", "/poster/large/")
                .replace("/poster/medium/", "/poster/large/")
        }

    internal fun upgradeBackdrop(url: String?): String? =
        rewriteMetahub(url) { path ->
            path.replace("/background/medium/", "/background/large/")
                .replace("/background/small/", "/background/large/")
        }

    private fun rewriteMetahub(url: String?, pathTransform: (String) -> String): String? {
        val trimmed = url?.trim()?.takeIf { it.isNotEmpty() } ?: return url
        val parsed = trimmed.toHttpUrlOrNull() ?: return trimmed
        val host = parsed.host.lowercase()
        if (host != "images.metahub.space" && host != "live.metahub.space") return trimmed
        val rewritten = parsed.newBuilder()
            .scheme("https")
            .host("live.metahub.space")
            .build()
            .toString()
        // The path is already normalised by HttpUrl; apply the size swap on
        // the path portion only so query strings are left untouched.
        val split = rewritten.indexOf('/', 8)
        if (split < 0) return rewritten
        val pathEnd = rewritten.indexOf('?', split).let { if (it < 0) rewritten.length else it }
        val path = rewritten.substring(split, pathEnd)
        return rewritten.substring(0, split) + pathTransform(path) + rewritten.substring(pathEnd)
    }

    private fun splitId(id: String): Pair<String, String> =
        if (id.startsWith("series:")) "series" to id.removePrefix("series:")
        else "movie" to id.removePrefix("movie:")
}
