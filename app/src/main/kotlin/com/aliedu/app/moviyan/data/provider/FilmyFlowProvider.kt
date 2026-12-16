package com.aliedu.app.moviyan.data.provider

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.HomeRow
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.PlaybackSource
import com.aliedu.app.moviyan.data.model.ProviderKind
import com.aliedu.app.moviyan.data.model.Release
import com.aliedu.app.moviyan.data.model.Subtitle
import com.aliedu.app.moviyan.data.provider.filmyflow.FilmyFlowApi

class FilmyFlowProvider : Provider {
    override val kind = ProviderKind.FILMYFLOW
    private val api = FilmyFlowApi()

    override suspend fun search(query: String, page: Int): List<CatalogItem> =
        api.search(query, page)

    override suspend fun home(page: Int): List<HomeRow> = api.home(page)

    override suspend fun recommendations(id: String, page: Int): List<CatalogItem> =
        api.recommendations(id, page)

    override suspend fun details(id: String): MediaDetails = api.details(id)

    override suspend fun releases(id: String, season: Int, episode: Int): List<Release> =
        api.releases(id, season, episode)

    override suspend fun subtitles(details: MediaDetails, release: Release): List<Subtitle> {
        val resourceId = release.resourceId ?: return emptyList()
        val path = release.directUrl
            ?.substringBefore('?')
            ?.substringBefore('#')
            ?.lowercase()
            .orEmpty()
        val isDash = path.endsWith(".mpd") || path.endsWith(".m3u8")
        return api.subtitles(details.id.value, resourceId, isDash)
    }

    override suspend fun resolve(release: Release): PlaybackSource? {
        val mirror = release.mirrors.firstOrNull() ?: return null
        return PlaybackSource(
            url = mirror.url,
            headers = mirror.headers,
            label = mirror.label,
            mimeHint = if (mirror.url.contains(".mpd")) "application/dash+xml" else null,
        )
    }
}
