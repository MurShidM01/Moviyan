package com.aliedu.app.moviyan.data.provider

import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FourKHdHubParsingTest {

    private val provider = FourKHdHubProvider()

    @Test
    fun parsesSeriesEpisodesFromLiveEpisodeDownloadMarkup() {
        val html = """
            <div id="episodes">
              <div class="season-item episode-item">
                <div class="episode-header" data-episode-id="3230">
                  <div class="episode-number">S05</div>
                  <h3 class="episode-title">S05 1080p BluRay H265</h3>
                </div>
                <div class="episode-content hidden">
                  <div class="episode-download-item">
                    <div class="episode-file-title">Breaking Bad S05E01 (2012) S05E01 1080p 10bit BluRay HEVC [Hindi + English].mkv</div>
                    <div class="episode-file-info"><span class="badge-psa">Episode-01</span><span class="badge-size">1.65 GB</span></div>
                    <div class="episode-links">
                      <a href="https://greenmotors.club/?id=abc">Download HubCloud</a>
                    </div>
                  </div>
                  <div class="episode-download-item">
                    <div class="episode-file-title">Breaking Bad S05E02 (2012) S05E02 1080p 10bit BluRay HEVC [Hindi + English].mkv</div>
                    <div class="episode-file-info"><span class="badge-psa">Episode-02</span><span class="badge-size">1.64 GB</span></div>
                    <div class="episode-links">
                      <a href="https://greenmotors.club/?id=def">Download HubCloud</a>
                    </div>
                  </div>
                </div>
              </div>
            </div>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://4khdhub.lol/breaking-bad-series-1385/")
        val seasons = provider.parseSeasons(doc)
        assertEquals(1, seasons.size)
        assertEquals(5, seasons.first().number)
        assertEquals(listOf(1, 2), seasons.first().episodes.map { it.number })

        val releases = provider.parseReleases(doc, 5, 2)
        assertEquals(1, releases.size)
        val release = releases.first()
        assertTrue(release.filename.startsWith("Breaking Bad S05E02"))
        assertEquals("1080p", release.quality)
        assertEquals("HEVC", release.codec)
        assertEquals("Hindi", release.language)
        assertEquals(5, release.season)
        assertEquals(2, release.episode)
        assertEquals(1, release.mirrors.size)
        assertEquals("https://greenmotors.club/?id=def", release.mirrors.first().url)
        assertFalse(release.mirrors.first().direct)
    }

    @Test
    fun parsesMovieReleasesAndSkipsCompleteSeasonPacks() {
        val html = """
            <div class="download-item">
              <div class="download-header">Avatar (2160p BluRay HDR HEVC)</div>
              <div class="file-title">Avatar The Way of Water (2022) 2160p UHD BluRay REMUX HEVC [Hindi + English].mkv</div>
              <span class="badge-size">71.4 GB</span>
              <a href="https://greenmotors.club/?id=one">Download HubCloud</a>
              <a href="https://greenmotors.club/?id=two">Download HubDrive</a>
            </div>
            <div class="download-item">
              <div class="file-title">Avatar The Way of Water Complete Season 1080p.zip</div>
              <a href="https://greenmotors.club/?id=pack">Download</a>
            </div>
            <div class="download-item">
              <div class="file-title">Avatar The Way of Water (2022) 1080p BluRay.mkv</div>
              <a href="https://127.0.0.1/private.mp4">Download</a>
              <a href="https://greenmotors.club/?id=three">Download HubCloud</a>
            </div>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://4khdhub.lol/avatar-movie-1/")
        val releases = provider.parseReleases(doc, 0, 0)
        assertEquals(2, releases.size)

        val remux = releases.first { it.quality == "2160p" }
        assertEquals(2, remux.mirrors.size)
        assertTrue(remux.sizeBytes!! > 70_000_000_000L)

        val bluray = releases.first { it.quality == "1080p" }
        assertEquals(listOf("https://greenmotors.club/?id=three"), bluray.mirrors.map { it.url })
    }

    @Test
    fun parsesTboxInlineJsonAndUnescapesMediaZipUrl() {
        val html = """
            <script>
              var T = "Cog_token", S = {"name":"Avatar (2009) 2160p HEVC.mkv","size":64652910470,
              "eta":7980,"now":1798617963,"state":"ready",
              "link":"https:\/\/ddl2.cloudserver-1692964694.workers.dev\/1398\/abc::def\/Avatar (2009) [Hindi].mkv.zip",
              "links":["https:\/\/ddl2.cloudserver-1692964694.workers.dev\/1398\/abc::def\/Avatar (2009) [Hindi].mkv.zip"]};
            </script>
        """.trimIndent()

        val links = provider.parseTboxLinks(html)
        assertEquals(1, links.size)
        assertTrue(links.first().startsWith("https://ddl2.cloudserver-1692964694.workers.dev/1398/abc::def/"))
        assertTrue(links.first().endsWith(".mkv.zip"))
        assertFalse(links.first().contains("\\/"))
        assertTrue(provider.validateUrl(links.first()) != null)
    }

    @Test
    fun ignoresTboxPayloadThatIsNotReady() {
        val html = """<script>var S = {"state":"processing","link":"https:\/\/cdn.example\/a.mkv"};</script>"""
        assertTrue(provider.parseTboxLinks(html).isEmpty())
    }

    @Test
    fun fallsBackToEpisodeHeadersWhenFileTitlesLackEpisodeNumbers() {
        val html = """
            <div id="episodes">
              <div class="episode-item">
                <div class="episode-header"><span class="episode-number">S02</span></div>
                <div class="episode-download-item"><span class="badge-psa">Episode-03</span><span class="badge-psa">Episode-04</span></div>
              </div>
            </div>
        """.trimIndent()
        val seasons = provider.parseSeasons(Jsoup.parse(html, "https://4khdhub.lol/show-series-2/"))
        assertEquals(1, seasons.size)
        assertEquals(2, seasons.first().number)
        assertEquals(listOf(3, 4), seasons.first().episodes.map { it.number })
    }
}
