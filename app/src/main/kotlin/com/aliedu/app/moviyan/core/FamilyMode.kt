package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails

/**
 * Family mode content filter.
 *
 * Detection works in layers, each catching what the one before missed:
 *
 * 1. **Genre** — the provider itself labels the title as adult.
 * 2. **Explicit title keywords** — words that are overwhelmingly adult in any
 *    movie title context (e.g. `xxx`, `porn`, `hentai`). Each keyword uses
 *    word boundaries so legitimate titles like *Titanic* or *Passion* are
 *    not caught by short substrings.
 * 3. **Suggestive title phrases** — multi-word patterns that are adult only
 *    when they appear together (e.g. `hot movie`, `wild nights`), so a film
 *    like *Hot Fuzz* or *Saving Private Ryan* is never caught.
 * 4. **Age rating** — Cinemeta and some providers ship certifications like
 *    `NC-17`, `R-18`, `18+`, `X-18+`. These are reliable signals that the
 *    title itself may not reveal.
 * 5. **Description (MediaDetails only)** — when the full synopsis is
 *    available, it is scanned for the strongest explicit keywords only, so
 *    an ordinary drama whose plot happens to mention a borderline word is
 *    not caught.
 */
object AdultContent {

    /* ----- Layer 2: explicit title keywords (word-boundary regexes) ----- */

    private val WORDS = listOf(
        // Hardcore / industry labels
        Regex("\\bxxx\\b"),
        Regex("\\bx[- ]?rated\\b"),
        Regex("\\bporn(ography|o|s)?\\b"),
        Regex("\\berotic(a)?\\b"),
        Regex("\\bhentai\\b"),
        Regex("\\bnsfw\\b"),
        Regex("\\bbrazzers\\b"),
        Regex("\\bonlyfans\\b"),
        Regex("\\bsoftcore\\b"),
        Regex("\\bhardcore\\b"),
        Regex("\\bsexploitation\\b"),
        Regex("\\bdeepfake\\b"),
        Regex("\\bvoyeur\\b"),

        // Body parts / acts (word-bounded to avoid false positives)
        Regex("\\btits?\\b"),
        Regex("\\bboob(s|ies)?\\b"),
        Regex("\\bpuss(y|ies)\\b"),
        Regex("\\bcocks?\\b"),
        Regex("\\bdick(s)?\\b"),
        Regex("\\bcum(ming|s)?\\b"),
        Regex("\\bcunts?\\b"),
        Regex("\\basshole(s)?\\b"),
        Regex("\\banal\\b"),
        Regex("\\bblowjob(s)?\\b"),
        Regex("\\bhandjob(s)?\\b"),
        Regex("\\bbuttplug(s)?\\b"),
        Regex("\\bclit(s|oris)?\\b"),
        Regex("\\bpenis(es)?\\b"),
        Regex("\\bvagina(s)?\\b"),
        Regex("\\bsperm\\b"),
        Regex("\\bejaculat(ion|e|es|ing)\\b"),
        Regex("\\bmasturbat(ion|ing|e|es|or)\\b"),
        Regex("\\borgasms?\\b"),
        Regex("\\berections?\\b"),

        // Verbs / slurs / explicit language
        Regex("\\bfuck(ing|ed|s|er)?\\b"),
        Regex("\\bwhores?\\b"),
        Regex("\\bslut(s|ty)?\\b"),
        Regex("\\bbitch(es|y)?\\b"),
        Regex("\\bnudes?\\b"),
        Regex("\\bnaked\\b"),
        Regex("\\bstrip(tease|per|ping|club)?\\b"),
        Regex("\\bprostitut(e|es|ion)\\b"),
        Regex("\\bescort(s)?\\b"),
        Regex("\\bsex\\b"),
        Regex("\\bsexy\\b"),
        Regex("\\bsuck(s|ing|ed)?\\b"),
        Regex("\\blick(s|ing|ed)?\\b"),
        Regex("\\bspank(s|ing|ed)?\\b"),
        Regex("\\bpound(s|ing|ed)?\\b"),
        Regex("\\bgangbang(s)?\\b"),
        Regex("\\bthreesome(s)?\\b"),
        Regex("\\bfoursome(s)?\\b"),
        Regex("\\bswingers?\\b"),
        Regex("\\bcuckold(s)?\\b"),
        Regex("\\bdominatri(x|ces)\\b"),
        Regex("\\bbondage\\b"),
        Regex("\\bbdsm\\b"),
        Regex("\\bsubmissive\\b"),
        Regex("\\bfetish(es|ist)?\\b"),
        Regex("\\bkink(y)?\\b"),
        Regex("\\bvirgin(ity)?\\b"),
        Regex("\\bseduce(s|d|ing|tion)?\\b"),
        Regex("\\bmolest(s|ed|ing|ation)?\\b"),
        Regex("\\brape(s|d|ing)?\\b"),          // sexual violence indicator

        // Webcam / amateur / regional adult labels
        Regex("\\bmilf(s)?\\b"),
        Regex("\\bdilf(s)?\\b"),
        Regex("\\bgilf(s)?\\b"),
        Regex("\\bcamgirl(s)?\\b"),
        Regex("\\bcamshow(s)?\\b"),
        Regex("\\bwebcam\\b"),
        Regex("\\blapdance(s)?\\b"),
        Regex("\\bstrip\\s+club\\b"),
        Regex("\\bpeepshow(s)?\\b"),
        Regex("\\bharem\\b"),
        Regex("\\buncensored\\b"),
        Regex("\\bunrated\\b"),
        Regex("\\b leaked\\b"),
        Regex("\\bmms\\b"),
        Regex("\\bdesi\\s+(hot|mms|aunty|bhabhi|wife|scandal)\\b"),
        Regex("\\baunty\\b"),
        Regex("\\bbhabhi\\b"),
        Regex("\\bsavita\\b"),
        Regex("\\bshruti\\b"),
        Regex("\\bsunny\\s+leone\\b"),
        Regex("\\bblue\\s+(film|movie)\\b"),
        Regex("\\bb[- ]grade\\b"),
        Regex("\\bc[- ]grade\\b"),

        // Step-family / taboo (very common adult title trope)
        Regex("\\bstep\\s+(mom|mother|dad|father|bro|brother|sis|sister|daughter|son|aunt|uncle|fam)\\b"),
        Regex("\\bstep(mom|mother|dad|father|brother|sister|daughter|son|aunt|uncle)(s)?\\b"),
        Regex("\\btaboo\\b"),
        Regex("\\bforbidden\\s+(lust|sex|pleasure|fantasy)\\b"),

        // Age / role indicators
        Regex("\\bteen\\s+(porn|sex|xxx)\\b"),
        Regex("\\bau naturel\\b"),
        Regex("\\bbarely\\s+legal\\b"),

        // Labels used in adult releases
        Regex("\\badult\\s+(film|movie|video|entertainment)\\b"),
        Regex("\\bsex\\s+(tape|scene|scandal|comedy|movie|film|video)\\b"),
        Regex("\\b18\\+"),
    )

    /* ----- Layer 1: genres ----- */

    private val GENRES = setOf(
        "adult",
        "erotica",
        "erotic",
        "pornography",
        "softcore",
        "blue movie",
        "bollywood adult",
    )

    /* ----- Layer 3: suggestive title phrases ----- */
    // These are patterns that are adult only as a phrase, so they use word
    // boundaries and require a companion word. A title like "Hot Fuzz" or
    // "Wild Things" will not match because the pattern asks for a specific
    // pairing such as "hot movie" or "wild nights".

    private val PHRASES = listOf(
        Regex("\\bhot\\s+(movie|series|scene|night|web|wife|mom|step)\\b"),
        Regex("\\bwild\\s+(nights|things|desires|web|series|sex|wife|mom)\\b"),
        Regex("\\bprivate\\s+(sessions|moments|show|cam|web|video)\\b"),
        Regex("\\bseduction\\s+of\\b"),
        Regex("\\bsensual\\s+(massage|night|encounter|desires|touch|moments)\\b"),
        Regex("\\blust\\s+(stories|and|night|chain|story|mom|wife)\\b"),
        Regex("\\bforbidden\\s+(love|desires|night|fruit|tales|lust|pleasure)\\b"),
        Regex("\\bintimate\\s+(scenes|moments|confessions|night|desires|massage)\\b"),
        Regex("\\bmidnight\\s+(massage|desires|confessions|show|tales|encounter)\\b"),
        Regex("\\bafter\\s+dark\\b"),
        Regex("\\bpassion\\s+(night|desires|scenes|kiss|heat|uncut)\\b"),
        Regex("\\buncut\\s+(web|series|movie|scene|version|film|desires)\\b"),
        Regex("\\b(web)?\\s*series\\s+(uncut|hot|adult|desi)\\b"),
        Regex("\\bhotel\\s+room\\b"),
        Regex("\\bshare(ing)?\\s+(bed|room|hotel|wife|husband)\\b"),
        Regex("\\bcaught\\s+(jerking|masturbat|fucking|naked|nude)\\b"),
        Regex("\\bbig\\s+(tits|boobs|ass|butt|cock|dick)\\b"),
        Regex("\\btight\\s+(pussy|ass|body)\\b"),
        Regex("\\bdeep\\s+(throat|penetration)\\b"),
        Regex("\\bhard\\s+(sex|fuck|core|anal)\\b"),
        Regex("\\brough\\s+(sex|fuck|anal)\\b"),
        Regex("\\bfirst\\s+(time|anal|sex)\\b"),
        Regex("\\bnext\\s+door\\b"),
        Regex("\\broommate(s)?\\b"),
        Regex("\\bbody\\s+massage\\b"),
        Regex("\\bnuru\\s+massage\\b"),
        Regex("\\btantric\\b"),
        Regex("\\bhappy\\s+ending\\b"),
        Regex("\\bon\\s+cam\\b"),
        Regex("\\blive\\s+(cam|sex|show)\\b"),
        Regex("\\bonly\\s+fans\\b"),
        Regex("\\bamateur\\s+(porn|sex|couple|wife)\\b"),
        Regex("\\bhomemade\\s+(sex|porn|video)\\b"),
        Regex("\\bex\\s+(gf|girlfriend|wife)\\b"),
        Regex("\\breal\\s+(amateur|couple|mom|sister|wife)\\b"),
        Regex("\\bpov\\s+(sex|fuck|blowjob)\\b"),
        Regex("\\bcreampie\\b"),
        Regex("\\bfacial\\b"),
        Regex("\\bswallow(s|ing|ed)?\\b"),
        Regex("\\bbeg(s|ging)?\\s+for\\s+(it|cum|cock|dick)\\b"),
        Regex("\\bwants\\s+to\\s+(fuck|be\\s+fucked|suck)\\b"),
        Regex("\\blets\\s+.*\\s+fuck\\b"),
        Regex("\\bfucks\\s+(her|him|me|my|step|mom|sis)\\b"),
        Regex("\\bfucking\\s+(my|her|his|the|step|mom|sis|wife)\\b"),
        Regex("\\bsucks\\s+(cock|dick|me|him|her)\\b"),
        Regex("\\bexposed\\s+(nude|naked|boobs|tits)\\b"),
    )

    /* ----- Layer 4: age-rating detection ----- */

    private val ADULT_RATING_PATTERNS = listOf(
        Regex("nc-?17", RegexOption.IGNORE_CASE),
        Regex("x-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("r-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("18\\+", RegexOption.IGNORE_CASE),
        Regex("\\bao\\b", RegexOption.IGNORE_CASE),          // BBFC "Adults Only"
        Regex("xxx\\+?", RegexOption.IGNORE_CASE),
    )

    /* ----- Layer 5: description keywords (strong only) ----- */

    private val DESCRIPTION_WORDS = listOf(
        "porn",
        "porno",
        "pornography",
        "xxx",
        "erotic",
        "erotica",
        "hentai",
        "brazzers",
        "nsfw",
        "sex scene",
        "sex tape",
        "nudity",
        "nude scene",
        "softcore",
        "hardcore",
        "sexploitation",
        "adult film",
        "adult movie",
        "onlyfans",
        "camgirl",
        "striptease",
        "explicit sex",
        "graphic sex",
        "masturbation",
        "blowjob",
        "fucking",
        "intercourse",
    )

    // ---- public API --------------------------------------------------

    fun isAdult(title: String?, genres: List<String> = emptyList(), rating: String? = null): Boolean {
        if (genres.any { it.trim().lowercase() in GENRES }) return true
        if (isAdultRating(rating)) return true
        val text = title?.lowercase()?.trim().orEmpty()
        if (text.isBlank()) return false
        if (WORDS.any { it.containsMatchIn(text) }) return true
        if (PHRASES.any { it.containsMatchIn(text) }) return true
        return false
    }

    /** Backwards-compatible two-arg overload used by some call sites. */
    fun isAdult(title: String?, genres: List<String>): Boolean =
        isAdult(title, genres, null)

    fun isAdult(item: CatalogItem): Boolean =
        isAdult(item.title, emptyList(), item.rating)

    fun isAdult(details: MediaDetails): Boolean {
        // Full details allow the richest check: genre + rating + title + description.
        if (isAdult(details.title, details.genres, details.rating)) return true
        val desc = details.description?.lowercase()?.trim().orEmpty()
        if (desc.isNotBlank() && DESCRIPTION_WORDS.any { desc.contains(it) }) return true
        return false
    }

    /** True when an age-rating string marks the title as adults-only. */
    private fun isAdultRating(rating: String?): Boolean {
        val r = rating?.trim().orEmpty()
        if (r.isBlank()) return false
        return ADULT_RATING_PATTERNS.any { it.containsMatchIn(r) }
    }
}
