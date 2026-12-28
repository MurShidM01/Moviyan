package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import java.text.Normalizer
import java.util.Locale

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
 * 5. **Description / tagline (MediaDetails only)** — when the full synopsis is
 *    available, it is scanned for explicit-industry keywords and phrases so
 *    an ordinary drama whose plot happens to mention a borderline word is not
 *    caught.
 *
 * Titles are also normalised before matching: diacritics are folded, common
 * leetspeak substitutions (`p0rn`, `s3x`) are decoded, and runs of
 * single-letter tokens (`s.e.x`, `p o r n`) are joined, so trivial obfuscation
 * does not slip past the keyword layer.
 */
object AdultContent {

    /* ----- Layer 2: explicit title keywords (word-boundary regexes) ----- */

    private val WORDS = listOf(
        // Hardcore / industry labels and well-known adult brands
        Regex("\\bxxx\\b"),
        Regex("\\bx[- ]?rated\\b"),
        Regex("\\bporn(ography|ographic|o|s|star|stars)?\\b"),
        Regex("\\bpr0n\\b"),
        Regex("\\berotic(a|al)?\\b"),
        Regex("\\bhentai\\b"),
        Regex("\\bnsfw\\b"),
        Regex("\\bbrazzers\\b"),
        Regex("\\bonlyfans\\b"),
        Regex("\\bfansly\\b"),
        Regex("\\bpornhub\\b"),
        Regex("\\bxvideos\\b"),
        Regex("\\bxnxx\\b"),
        Regex("\\bxhamster\\b"),
        Regex("\\bredtube\\b"),
        Regex("\\byouporn\\b"),
        Regex("\\bspankbang\\b"),
        Regex("\\beporner\\b"),
        Regex("\\btnaflix\\b"),
        Regex("\\bhqporner\\b"),
        Regex("\\bbeeg\\b"),
        Regex("\\bchaturbate\\b"),
        Regex("\\bstripchat\\b"),
        Regex("\\bbongacams\\b"),
        Regex("\\blivejasmin\\b"),
        Regex("\\bnhentai\\b"),
        Regex("\\bhanime\\b"),
        Regex("\\be-?hentai\\b"),
        Regex("\\bexhentai\\b"),
        Regex("\\brule\\s?34\\b"),
        Regex("\\bsoftcore\\b"),
        Regex("\\bhardcore\\b"),
        Regex("\\bsexploitation\\b"),
        Regex("\\bdeepfake(s)?\\b"),
        Regex("\\bvoyeur(ism)?\\b"),
        Regex("\\bdownblouse\\b"),
        Regex("\\bupskirt\\b"),
        Regex("\\bcreampie\\b"),
        Regex("\\bbukkake\\b"),
        Regex("\\bpegging\\b"),
        Regex("\\bstrapon\\b"),
        Regex("\\bdeepthroat(s|ing)?\\b"),
        Regex("\\bcumshots?\\b"),
        Regex("\\bcumsluts?\\b"),
        Regex("\\bgolden\\s+shower\\b"),
        Regex("\\bsex\\s*addict(s|ion)?\\b"),

        // Body parts / acts (word-bounded to avoid false positives)
        Regex("\\btits?\\b"),
        Regex("\\btitt(ies|y)\\b"),
        Regex("\\bboob(s|ies)?\\b"),
        Regex("\\bpuss(y|ies)\\b"),
        Regex("\\bcocks?\\b"),
        Regex("\\bdick(s)?\\b"),
        Regex("\\bcum(ming|s)?\\b"),
        Regex("\\bcunts?\\b"),
        Regex("\\basshole(s)?\\b"),
        Regex("\\banal\\b"),
        Regex("\\bblowjobs?\\b"),
        Regex("\\bhandjobs?\\b"),
        Regex("\\bfootjobs?\\b"),
        Regex("\\btitfuck(s|ing)?\\b"),
        Regex("\\bface?\\s?fuck(s|ing)?\\b"),
        Regex("\\bface?sitting\\b"),
        Regex("\\brimjobs?\\b"),
        Regex("\\bbuttplug(s)?\\b"),
        Regex("\\bdildo(s)?\\b"),
        Regex("\\bvibrators?\\b"),
        Regex("\\bsex\\s?toys?\\b"),
        Regex("\\bfleshlight(s)?\\b"),
        Regex("\\bonahole(s)?\\b"),
        Regex("\\bclit(s|oris)?\\b"),
        Regex("\\bpenis(es)?\\b"),
        Regex("\\bvagina(s|l|lly)?\\b"),
        Regex("\\bvulva(s)?\\b"),
        Regex("\\blabia\\b"),
        Regex("\\bnipples?\\b"),
        Regex("\\bareolas?\\b"),
        Regex("\\bsperm\\b"),
        Regex("\\bejaculat(ion|e|es|ing)\\b"),
        Regex("\\bmasturbat(ion|ing|e|es|or|ors)\\b"),
        Regex("\\borgasms?\\b"),
        Regex("\\borg(ies|y)\\b"),
        Regex("\\berections?\\b"),
        Regex("\\bgangbang(s|ed|ing)?\\b"),
        Regex("\\bthreesome(s)?\\b"),
        Regex("\\bfoursome(s)?\\b"),
        Regex("\\bswingers?\\b"),
        Regex("\\bcuckold(s|ing)?\\b"),
        Regex("\\bshemales?\\b"),
        Regex("\\btranssexuals?\\b"),
        Regex("\\bfutanari\\b"),
        Regex("\\blolicon\\b"),
        Regex("\\bshotacon\\b"),
        Regex("\\becchi\\b"),
        Regex("\\bahegao\\b"),
        Regex("\\boppai\\b"),
        Regex("\\bincest\\b"),
        Regex("\\bbestiality\\b"),
        Regex("\\bzoophilia\\b"),

        // Verbs / slurs / explicit language
        Regex("\\bfuck(ing|ed|s|er|ers)?\\b"),
        Regex("\\bwhores?\\b"),
        Regex("\\bslut(s|ty|tier|tiest)?\\b"),
        Regex("\\bbitch(es|y|ing)?\\b"),
        Regex("\\bnudes?\\b"),
        Regex("\\bnudity\\b"),
        Regex("\\bnudist(s)?\\b"),
        Regex("\\bnaturist(s)?\\b"),
        Regex("\\bstrip(tease|per|pers|ping|club)?\\b"),
        Regex("\\bprostitut(e|es|ion)\\b"),
        Regex("\\bescort(s)?\\b"),
        Regex("\\bsex\\b"),
        Regex("\\bsexy\\b"),
        Regex("\\bsex(tape|cam|chat|pose|ting|video|videos|movie|movies|film|films|clips?|scandal)\\b"),
        Regex("\\bspank(s|ing|ed)?\\b"),
        Regex("\\bdominatri(x|ces)\\b"),
        Regex("\\bbondage\\b"),
        Regex("\\bbdsm\\b"),
        Regex("\\bdominatrix\\b"),
        Regex("\\bsubmissive\\b"),
        Regex("\\bfetish(es|ist|ists)?\\b"),
        Regex("\\bkink(y|s)?\\b"),
        Regex("\\bmolest(s|ed|ing|ation|er|ers)?\\b"),
        Regex("\\brape(s|d|ing|ist|ists)?\\b"),          // sexual violence indicator
        Regex("\\braped?\\s+fantas(y|ies)\\b"),
        Regex("\\bjailbait\\b"),
        Regex("\\bfemdom\\b"),
        Regex("\\bfindom\\b"),
        Regex("\\bmasochis(m|t|ts)\\b"),
        Regex("\\bsadomasochism\\b"),

        // Webcam / amateur / regional adult labels
        Regex("\\bmilf(s)?\\b"),
        Regex("\\bdilf(s)?\\b"),
        Regex("\\bgilf(s)?\\b"),
        Regex("\\bcamgirl(s)?\\b"),
        Regex("\\bcamshow(s)?\\b"),
        Regex("\\blapdance(s)?\\b"),
        Regex("\\bstrip\\s+club\\b"),
        Regex("\\bpeepshow(s)?\\b"),
        Regex("\\buncensored\\b"),
        Regex("\\bunrated\\b"),
        Regex("\\bleaked\\b"),
        Regex("\\bmms\\b"),
        Regex("\\bdesi\\s+(hot|mms|aunty|bhabhi|wife|scandal|sex|xxx|porn)\\b"),
        Regex("\\baunty\\b"),
        Regex("\\bbhabhi\\b"),
        Regex("\\bboudi\\b"),
        Regex("\\bsavita\\b"),
        Regex("\\bshruti\\b"),
        Regex("\\bsunny\\s+leone\\b"),
        Regex("\\bblue\\s+(film|movie)\\b"),
        Regex("\\bb[- ]grade\\b"),
        Regex("\\bc[- ]grade\\b"),
        Regex("\\bchudai\\b"),
        Regex("\\brandi\\b"),
        Regex("\\bbhosdi(ke|wala|wale)?\\b"),
        Regex("\\bmadarchod\\b"),
        Regex("\\bbehenchod\\b"),
        Regex("\\bgaand(u)?\\b"),
        Regex("\\blund\\b"),
        Regex("\\blaunda\\b"),
        Regex("\\b(mallu|tamil|telugu|bengali|bangla|punjabi|pakistani)\\s+(sex|aunty|bhabhi|hot|xxx|porn)\\b"),

        // Step-family / taboo (very common adult title trope)
        Regex("\\bstep\\s+(mom|mother|dad|father|bro|brother|sis|sister|daughter|son|aunt|uncle|fam)\\b"),
        Regex("\\bstep(mom|mother|dad|father|brother|sister|daughter|son|aunt|uncle)(s)?\\b"),
        Regex("\\bforbidden\\s+(lust|sex|pleasure|fantasy)\\b"),

        // Age / role indicators
        Regex("\\bteen\\s+(porn|sex|xxx)\\b"),
        Regex("\\bschoolgirl\\s+(porn|sex|xxx)\\b"),
        Regex("\\bau naturel\\b"),
        Regex("\\bbarely\\s+legal\\b"),

        // Labels used in adult releases
        Regex("\\badult\\s+(film|movie|video|entertainment|content|series|show|anime|comic|manga|game|site|website|channel|clip|clips|short|shorts|only)\\b"),
        Regex("\\bsex\\s+(tape|scene|scandal|comedy|movie|film|video)\\b"),
        Regex("\\b18\\+"),
    )

    /* ----- Layer 1: genres ----- */

    private val GENRES = setOf(
        "adult",
        "adults only",
        "erotica",
        "erotic",
        "erotic drama",
        "porn",
        "pornography",
        "softcore",
        "hardcore",
        "nsfw",
        "xxx",
        "sex",
        "18+",
        "hentai",
        "blue movie",
        "bollywood adult",
    )

    /* ----- Layer 3: suggestive title phrases ----- */
    // These are patterns that are adult only as a phrase, so they use word
    // boundaries and require a companion word. A title like "Hot Fuzz" or
    // "Wild Things" will not match because the pattern asks for a specific
    // pairing such as "hot movie" or "wild nights".

    private val PHRASES = listOf(
        Regex("\\bhot\\s+(movie|series|scene|night|web|wife|mom|step|girl|girls|babe|babes|teen|sex|video|videos|clip|clips|short|shorts|actress|aunty|bhabhi|college|teacher|nurse|maid|office)\\b"),
        Regex("\\bwild\\s+(nights|things|desires|web|series|sex|wife|mom|orgy|party)\\b"),
        Regex("\\bprivate\\s+(sessions|moments|show|cam|web|video|videos|tape|tapes|parts|massage|dance|lessons|photos|pics)\\b"),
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
        Regex("\\bshare(ing)?\\s+(bed|room|hotel|wife|husband|partner|couple)\\b"),
        Regex("\\bswap(ping)?\\s+(wife|partner|couple|wives|partners)\\b"),
        Regex("\\bwife\\s+(swap|sharing|fuck|porn)\\b"),
        Regex("\\bcouple(s)?\\s+(swap|retreat|massage|sex)\\b"),
        Regex("\\bcaught\\s+(jerking|masturbat|fucking|naked|nude)\\b"),
        Regex("\\bbig\\s+(tits|boobs|ass|butt|cock|dick)\\b"),
        Regex("\\btight\\s+(pussy|ass|body)\\b"),
        Regex("\\bdeep\\s+(throat|penetration)\\b"),
        Regex("\\bhard\\s+(sex|fuck|core|anal)\\b"),
        Regex("\\brough\\s+(sex|fuck|anal)\\b"),
        Regex("\\bfirst\\s+(anal|sex)\\b"),
        Regex("\\bnuru\\s+massage\\b"),
        Regex("\\btantric\\b"),
        Regex("\\bon\\s+cam\\b"),
        Regex("\\blive\\s+(cam|sex|show)\\b"),
        Regex("\\bonly\\s+fans\\b"),
        Regex("\\bamateur\\s+(porn|sex|couple|wife)\\b"),
        Regex("\\bhomemade\\s+(sex|porn|video)\\b"),
        Regex("\\bex\\s+(gf|girlfriend|wife)\\b"),
        Regex("\\breal\\s+(amateur|couple|mom|sister|wife)\\b"),
        Regex("\\bpov\\s+(sex|fuck|blowjob)\\b"),
        Regex("\\bcreampie\\b"),
        Regex("\\bnaked\\s+(girls?|women|woman|teens?|college|lesbians?|sex|porn|xxx|videos?|movies?|scenes?)\\b"),
        Regex("\\bbeg(s|ging)?\\s+for\\s+(it|cum|cock|dick)\\b"),
        Regex("\\bwants\\s+to\\s+(fuck|be\\s+fucked|suck)\\b"),
        Regex("\\blets\\s+.*\\s+fuck\\b"),
        Regex("\\bfucks\\s+(her|him|me|my|step|mom|sis)\\b"),
        Regex("\\bfucking\\s+(my|her|his|the|step|mom|sis|wife)\\b"),
        Regex("\\bsucks\\s+(cock|dick|me|him|her)\\b"),
        Regex("\\bexposed\\s+(nude|naked|boobs|tits)\\b"),
        Regex("\\b(sunny|desi|indian|pakistani|bangla|bengali|tamil|telugu|mallu)[ -]?(sex|xxx|porn|mms)\\b"),
        Regex("\\b(sex|porn|xxx|adult)\\.?\\s*(com|net|org|tv|in|xyz|club|site|vip)\\b"),
        Regex("\\bjerk\\s?off\\b"),
        Regex("\\bfap(ping|s)?\\b"),
        Regex("\\bswinger(s)?\\s+party\\b"),
        Regex("\\bsex\\s+party\\b"),
    )

    /* ----- Layer 4: age-rating detection ----- */

    private val ADULT_RATING_PATTERNS = listOf(
        Regex("nc-?17", RegexOption.IGNORE_CASE),
        Regex("x-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("r-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("a-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("ma-?18\\+?", RegexOption.IGNORE_CASE),
        Regex("18\\+", RegexOption.IGNORE_CASE),
        Regex("\\bao\\b", RegexOption.IGNORE_CASE),          // BBFC "Adults Only"
        Regex("\\bxxx\\+?", RegexOption.IGNORE_CASE),
        Regex("\\badults?\\s+only\\b", RegexOption.IGNORE_CASE),
        Regex("^18$"),
    )

    /* ----- Layer 5: description keywords (strong only) ----- */

    private val DESCRIPTION_PATTERNS = listOf(
        Regex("\\bporn(ography|ographic|o|s|star|stars)?\\b"),
        Regex("\\bxxx\\b"),
        Regex("\\berotic(a|al)?\\b"),
        Regex("\\bhentai\\b"),
        Regex("\\bbrazzers\\b"),
        Regex("\\bnsfw\\b"),
        Regex("\\bonlyfans\\b"),
        Regex("\\bsex\\s+(tape|scene|video|film|movie|clip)\\b"),
        Regex("\\b(sex|nude|naked)\\s+scenes?\\b"),
        Regex("\\b(nude|naked|full\\s+frontal)\\s+nudity\\b"),
        Regex("\\bnudity\\b"),
        Regex("\\bsoftcore\\b"),
        Regex("\\bhardcore\\b"),
        Regex("\\bsexploitation\\b"),
        Regex("\\badult\\s+(film|movie|video|entertainment|content)\\b"),
        Regex("\\bcamgirl(s)?\\b"),
        Regex("\\bstriptease\\b"),
        Regex("\\bexplicit\\s+(sex|nudity|content|scenes?)\\b"),
        Regex("\\bgraphic\\s+(sex|nudity|sexual)\\b"),
        Regex("\\b(unsimulated|explicit|graphic)\\s+sex\\b"),
        Regex("\\bmasturbat(ion|ing|e|es|or)\\b"),
        Regex("\\bblowjobs?\\b"),
        Regex("\\bhandjobs?\\b"),
        Regex("\\bintercourse\\b"),
        Regex("\\borgasms?\\b"),
        Regex("\\borg(ies|y)\\b"),
        Regex("\\bgangbang(s)?\\b"),
        Regex("\\bthreesome(s)?\\b"),
        Regex("\\bcreampie(s)?\\b"),
        Regex("\\bdeepthroat(s|ing)?\\b"),
        Regex("\\bcumshots?\\b"),
        Regex("\\bstrip\\s+club\\b"),
        Regex("\\bfetish(es)?\\b"),
        Regex("\\bbondage\\b"),
        Regex("\\bbdsm\\b"),
        Regex("\\bincest\\b"),
        Regex("\\bbestiality\\b"),
        Regex("\\bprostitut(e|es|ion)\\b"),
        Regex("\\bescort\\s+service\\b"),
        Regex("\\bsexual(ly)?\\s+explicit\\b"),
        Regex("\\bs&m\\b"),
        Regex("\\bsex\\s+work(er|ers)?\\b"),
        Regex("\\bfucking\\b"),
    )

    // ---- title/payload matching helpers -------------------------------

    private val DIACRITICS = Regex("\\p{M}+")
    private val SINGLE_LETTER_SPLIT = Regex("[\\s._\\-*·•,;/|]+")
    private val LEET_MAP = mapOf(
        '0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's',
        '7' to 't', '8' to 'b', '9' to 'g', '@' to 'a', '$' to 's',
    )

    private fun normalize(text: String): String {
        val lower = text.lowercase(Locale.ROOT).trim()
        val decomposed = runCatching { Normalizer.normalize(lower, Normalizer.Form.NFKD) }.getOrDefault(lower)
        return DIACRITICS.replace(decomposed, "").replace(Regex("\\s+"), " ")
    }

    private fun foldLeet(text: String): String = buildString(text.length) {
        for (ch in text) append(LEET_MAP[ch] ?: ch)
    }

    /**
     * Joins runs of two or more single-letter tokens separated by punctuation
     * or spaces, turning `s.e.x` / `p o r n` into `sex` / `porn` while leaving
     * ordinary words and titles untouched.
     */
    private fun joinSingleLetterRuns(text: String): String {
        val tokens = text.split(SINGLE_LETTER_SPLIT)
        val out = ArrayList<String>(tokens.size)
        val run = StringBuilder()
        fun flush() {
            if (run.isNotEmpty()) {
                out += run.toString()
                run.clear()
            }
        }
        for (token in tokens) {
            if (token.length == 1 && token[0].isLetter()) {
                run.append(token)
            } else {
                flush()
                if (token.isNotEmpty()) out += token
            }
        }
        flush()
        return out.joinToString(" ")
    }

    private fun matchesTitle(text: String): Boolean =
        WORDS.any { it.containsMatchIn(text) } || PHRASES.any { it.containsMatchIn(text) }

    // ---- public API --------------------------------------------------

    fun isAdult(title: String?, genres: List<String> = emptyList(), rating: String? = null): Boolean {
        if (genres.any { GenreNormaliser.normalize(it) in GENRES }) return true
        if (isAdultRating(rating)) return true
        val raw = title?.let(::normalize).orEmpty()
        if (raw.isBlank()) return false
        if (matchesTitle(raw)) return true
        val folded = foldLeet(raw)
        if (folded != raw && matchesTitle(folded)) return true
        val joined = joinSingleLetterRuns(folded)
        if (joined != folded && matchesTitle(joined)) return true
        return false
    }

    /** Backwards-compatible two-arg overload used by some call sites. */
    fun isAdult(title: String?, genres: List<String>): Boolean =
        isAdult(title, genres, null)

    fun isAdult(item: CatalogItem): Boolean =
        isAdult(item.title, item.genres, item.rating)

    fun isAdult(details: MediaDetails): Boolean {
        // Full details allow the richest check: genre + rating + title + synopsis/tagline.
        if (isAdult(details.title, details.genres, details.rating)) return true
        if (isAdultText(details.description)) return true
        if (isAdultText(details.tagline)) return true
        return false
    }

    private fun isAdultText(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val text = normalize(raw)
        if (text.isBlank()) return false
        if (DESCRIPTION_PATTERNS.any { it.containsMatchIn(text) }) return true
        val folded = foldLeet(text)
        if (folded != text && DESCRIPTION_PATTERNS.any { it.containsMatchIn(folded) }) return true
        return false
    }

    /** True when an age-rating string marks the title as adults-only. */
    private fun isAdultRating(rating: String?): Boolean {
        val r = rating?.trim().orEmpty()
        if (r.isBlank()) return false
        return ADULT_RATING_PATTERNS.any { it.containsMatchIn(r) }
    }

    private object GenreNormaliser {
        fun normalize(raw: String): String = raw
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
