package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails

/**
 * Family mode: a small, deliberately blunt word list. It only ever looks at
 * titles and genres, never at descriptions, because a synopsis of an ordinary
 * drama can mention the same words without the film being adult.
 */
object AdultContent {
    private val WORDS = listOf(
        "xxx",
        "x-rated",
        "x rated",
        "porn",
        "porno",
        "pornography",
        "erotic",
        "erotica",
        "hentai",
        "nsfw",
        "brazzers",
        "onlyfans",
        "milf",
        "bdsm",
        "nude",
        "nudity",
        "naked",
        "sexy",
        "striptease",
        "camgirl",
        "escort service",
        "sex tape",
        "sex scandal",
        "adult film",
        "adult movie",
        "18+",
    )

    private val GENRES = setOf("adult", "erotica", "erotic", "pornography")

    private val SEX = Regex("\\bsex\\b")

    fun isAdult(title: String?, genres: List<String> = emptyList()): Boolean {
        if (genres.any { it.trim().lowercase() in GENRES }) return true
        val text = title?.lowercase()?.trim().orEmpty()
        if (text.isBlank()) return false
        return WORDS.any { text.contains(it) } || SEX.containsMatchIn(text)
    }

    fun isAdult(item: CatalogItem): Boolean = isAdult(item.title)

    fun isAdult(details: MediaDetails): Boolean = isAdult(details.title, details.genres)
}
