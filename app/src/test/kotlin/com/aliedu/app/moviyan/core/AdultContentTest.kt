package com.aliedu.app.moviyan.core

import com.aliedu.app.moviyan.data.model.CatalogItem
import com.aliedu.app.moviyan.data.model.MediaDetails
import com.aliedu.app.moviyan.data.model.MediaId
import com.aliedu.app.moviyan.data.model.MediaType
import com.aliedu.app.moviyan.data.model.ProviderKind
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdultContentTest {

    private fun details(
        title: String,
        genres: List<String> = emptyList(),
        rating: String? = null,
        description: String? = null,
        tagline: String? = null,
    ) = MediaDetails(
        id = MediaId(ProviderKind.MOVIEBOX, "x"),
        title = title,
        type = MediaType.MOVIE,
        genres = genres,
        rating = rating,
        description = description,
        tagline = tagline,
    )

    private fun item(
        title: String,
        rating: String? = null,
        genres: List<String> = emptyList(),
    ) = CatalogItem(
        id = MediaId(ProviderKind.MOVIEBOX, "x"),
        title = title,
        type = MediaType.MOVIE,
        rating = rating,
        genres = genres,
    )

    // ---- Original tests (kept) ----------------------------------------

    @Test
    fun ordinaryTitlesPass() {
        assertFalse(AdultContent.isAdult("Inception"))
        assertFalse(AdultContent.isAdult("Adult Swim Nights"))
        assertFalse(AdultContent.isAdult("The Last of Us", listOf("Drama")))
    }

    @Test
    fun explicitTitlesAreCaught() {
        assertTrue(AdultContent.isAdult("XXX: Return of Xander Cage"))
        assertTrue(AdultContent.isAdult("Sex Education"))
        assertTrue(AdultContent.isAdult("Some NSFW Collection"))
        assertTrue(AdultContent.isAdult("18+ Desi Shorts"))
    }

    @Test
    fun adultGenreIsEnough() {
        assertTrue(AdultContent.isAdult("Untitled", listOf("Adult")))
        assertTrue(AdultContent.isAdult("Untitled", listOf("Erotica")))
    }

    @Test
    fun missingTitleIsNotAdult() {
        assertFalse(AdultContent.isAdult(null))
        assertFalse(AdultContent.isAdult("  "))
    }

    // ---- New keyword tests --------------------------------------------

    @Test
    fun newExplicitKeywordsAreCaught() {
        assertTrue(AdultContent.isAdult("Softcore Nights"))
        assertTrue(AdultContent.isAdult("Hardcore Action"))
        assertTrue(AdultContent.isAdult("Uncensored Web Series"))
        assertTrue(AdultContent.isAdult("Blue Film Special"))
        assertTrue(AdultContent.isAdult("B-Grade Bollywood"))
        assertTrue(AdultContent.isAdult("Desi MMS Leak"))
        assertTrue(AdultContent.isAdult("Savita Bhabhi Episode 1"))
        assertTrue(AdultContent.isAdult("Stepmom Diaries"))
        assertTrue(AdultContent.isAdult("Voyeur Cam"))
        assertTrue(AdultContent.isAdult("Swingers Club"))
        assertTrue(AdultContent.isAdult("Threesome Story"))
        assertTrue(AdultContent.isAdult("Sexploitation Classic"))
    }

    @Test
    fun suggestivePhrasesAreCaught() {
        assertTrue(AdultContent.isAdult("Hot Movie Night"))
        assertTrue(AdultContent.isAdult("Wild Nights Uncut"))
        assertTrue(AdultContent.isAdult("Private Sessions"))
        assertTrue(AdultContent.isAdult("Sensual Massage"))
        assertTrue(AdultContent.isAdult("Lust Stories"))
        assertTrue(AdultContent.isAdult("Forbidden Desires"))
        assertTrue(AdultContent.isAdult("Midnight Confessions"))
        assertTrue(AdultContent.isAdult("After Dark Series"))
        assertTrue(AdultContent.isAdult("Desi Hot Web Series"))
        assertTrue(AdultContent.isAdult("Aunty Special"))
        assertTrue(AdultContent.isAdult("Bhabhi Web Series"))
    }

    // ---- Rating-based detection ---------------------------------------

    @Test
    fun adultRatingsAreCaught() {
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "NC-17"))
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "R-18"))
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "18+"))
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "X-18+"))
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "AO"))
        assertTrue(AdultContent.isAdult("Some Title", emptyList(), "nc-17"))
    }

    @Test
    fun ordinaryRatingsPass() {
        assertFalse(AdultContent.isAdult("Some Title", emptyList(), "PG-13"))
        assertFalse(AdultContent.isAdult("Some Title", emptyList(), "R"))
        assertFalse(AdultContent.isAdult("Some Title", emptyList(), "PG"))
        assertFalse(AdultContent.isAdult("Some Title", emptyList(), "16+"))
        assertFalse(AdultContent.isAdult("Some Title", emptyList(), null))
    }

    @Test
    fun catalogItemRatingIsChecked() {
        assertTrue(AdultContent.isAdult(item("Clean Title", "NC-17")))
        assertTrue(AdultContent.isAdult(item("Clean Title", "18+")))
        assertFalse(AdultContent.isAdult(item("Clean Title", "PG-13")))
    }

    @Test
    fun catalogItemGenreIsChecked() {
        assertTrue(AdultContent.isAdult(item("Clean Title", genres = listOf("Adult"))))
        assertTrue(AdultContent.isAdult(item("Clean Title", genres = listOf("Drama", "Erotica"))))
        assertFalse(AdultContent.isAdult(item("Clean Title", genres = listOf("Drama"))))
    }

    @Test
    fun leakedKeywordAtStartIsCaught() {
        assertTrue(AdultContent.isAdult("Leaked Video Vol. 3"))
        assertTrue(AdultContent.isAdult("Leaked: Private Tape"))
        assertTrue(AdultContent.isAdult("The Leaked Secret"))
        assertFalse(AdultContent.isAdult("Unleaked Footage"))
    }

    // ---- Description-based detection ----------------------------------

    @Test
    fun descriptionWithExplicitKeywordsIsCaught() {
        assertTrue(AdultContent.isAdult(details(
            "Clean Title", description = "A film with explicit sex scenes and nudity."
        )))
        assertTrue(AdultContent.isAdult(details(
            "Clean Title", description = "An erotic thriller with full nudity."
        )))
        assertTrue(AdultContent.isAdult(details(
            "Clean Title", description = "Adult film classic from the 80s."
        )))
    }

    @Test
    fun descriptionWithBorderlineWordsPasses() {
        // "hot" and "wild" alone in a description are not enough.
        assertFalse(AdultContent.isAdult(details(
            "Clean Title", description = "A hot and wild summer adventure."
        )))
        assertFalse(AdultContent.isAdult(details(
            "Clean Title", description = "A drama about passion and intimacy."
        )))
    }

    // ---- False-positive guards ----------------------------------------

    @Test
    fun borderlineOrdinaryTitlesPass() {
        assertFalse(AdultContent.isAdult("Hot Fuzz"))
        assertFalse(AdultContent.isAdult("Saving Private Ryan"))
        assertFalse(AdultContent.isAdult("Wild Animals"))             // not a matched phrase
        assertFalse(AdultContent.isAdult("The Private Life of Henry"))
        assertFalse(AdultContent.isAdult("Passion of the Christ"))
        assertFalse(AdultContent.isAdult("Intimate Stranger"))          // not a matched phrase
        assertFalse(AdultContent.isAdult("Forbidden Planet"))
        assertFalse(AdultContent.isAdult("Midnight in Paris"))
    }

    @Test
    fun afterDarkPhraseIsCaught() {
        assertTrue(AdultContent.isAdult("After Dark Series"))
        assertTrue(AdultContent.isAdult("Tales After Dark"))
    }

    @Test
    fun adultGenreVariationsAreCaught() {
        assertTrue(AdultContent.isAdult("Untitled", listOf("Softcore")))
        assertTrue(AdultContent.isAdult("Untitled", listOf("Bollywood Adult")))
        assertTrue(AdultContent.isAdult("Untitled", listOf("Blue Movie")))
    }

    // ---- Advanced normalisation / expanded layers ----------------------

    @Test
    fun leetspeakAndSeparatorObfuscationIsCaught() {
        assertTrue(AdultContent.isAdult("P0rn Collection"))
        assertTrue(AdultContent.isAdult("S3x Tape"))
        assertTrue(AdultContent.isAdult("s3xy Nights"))
        assertTrue(AdultContent.isAdult("p.o.r.n stars"))
        assertTrue(AdultContent.isAdult("s e x videos"))
        assertTrue(AdultContent.isAdult("F.U.C.K compilation"))
        assertTrue(AdultContent.isAdult("x x x classics"))
        assertFalse(AdultContent.isAdult("S.E.C.R.E.T Agent"))
        assertFalse(AdultContent.isAdult("A B C"))
    }

    @Test
    fun expandedAdultBrandsAndTermsAreCaught() {
        assertTrue(AdultContent.isAdult("Pornhub Originals"))
        assertTrue(AdultContent.isAdult("Brazzers Collection"))
        assertTrue(AdultContent.isAdult("Chaturbate Live"))
        assertTrue(AdultContent.isAdult("Rule34 Compilation"))
        assertTrue(AdultContent.isAdult("Nhentai Anthology"))
        assertTrue(AdultContent.isAdult("Desi Chudai"))
        assertTrue(AdultContent.isAdult("Tamil Aunty Special"))
        assertTrue(AdultContent.isAdult("Cumshot Compilation"))
        assertTrue(AdultContent.isAdult("Deepthroat Challenge"))
        assertTrue(AdultContent.isAdult("Orgy Weekend"))
    }

    @Test
    fun expandedSuggestivePhrasesAreCaught() {
        assertTrue(AdultContent.isAdult("Private Videos"))
        assertTrue(AdultContent.isAdult("Wife Swap"))
        assertTrue(AdultContent.isAdult("Hot Teacher"))
        assertTrue(AdultContent.isAdult("Live Sex Show"))
        assertTrue(AdultContent.isAdult("Sex Party"))
        assertTrue(AdultContent.isAdult("Hot Girls Wanted"))
    }

    @Test
    fun expandedRatingsAreCaught() {
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "R18+"))
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "A18"))
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "MA18"))
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "18"))
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "XXX"))
        assertTrue(AdultContent.isAdult("Clean", emptyList(), "Adults Only"))
        assertFalse(AdultContent.isAdult("Clean", emptyList(), "8.8"))
        assertFalse(AdultContent.isAdult("Clean", emptyList(), "2018"))
    }

    @Test
    fun expandedGenresAreCaught() {
        assertTrue(AdultContent.isAdult("Clean", listOf("Pornography")))
        assertTrue(AdultContent.isAdult("Clean", listOf("NSFW")))
        assertTrue(AdultContent.isAdult("Clean", listOf("Hardcore")))
        assertTrue(AdultContent.isAdult("Clean", listOf("18+")))
        assertTrue(AdultContent.isAdult("Clean", listOf("Hentai")))
        assertTrue(AdultContent.isAdult("Clean", listOf("Erotic_Drama")))
        assertFalse(AdultContent.isAdult("Clean", listOf("Drama", "Sci-Fi")))
    }

    @Test
    fun expandedDescriptionAndTaglineAreCaught() {
        assertTrue(AdultContent.isAdult(details(
            "Clean Title",
            description = "The documentary explores the porn industry and its workers."
        )))
        assertTrue(AdultContent.isAdult(details(
            "Clean Title",
            description = "Features unsimulated sex and full frontal nudity."
        )))
        assertTrue(AdultContent.isAdult(details(
            "Clean Title",
            description = "Shot entirely inside a strip club."
        )))
        assertTrue(AdultContent.isAdult(details(
            "Clean Title",
            tagline = "An erotic journey through desire."
        )))
        assertFalse(AdultContent.isAdult(details(
            "Clean Title",
            description = "A story set in Essex about friendship and growing up."
        )))
        assertFalse(AdultContent.isAdult(details(
            "Clean Title",
            description = "A documentary about the history of animation."
        )))
    }

    @Test
    fun expandedFalsePositiveGuardsPass() {
        assertFalse(AdultContent.isAdult("No Strings Attached"))
        assertFalse(AdultContent.isAdult("Friends with Benefits"))
        assertFalse(AdultContent.isAdult("The Internship"))
        assertFalse(AdultContent.isAdult("Blue Planet"))
        assertFalse(AdultContent.isAdult("Scandal"))
        assertFalse(AdultContent.isAdult("Pegasus"))
        assertFalse(AdultContent.isAdult("Analytics of a Murder"))
        assertFalse(AdultContent.isAdult("Hot Fuzz"))
        assertFalse(AdultContent.isAdult("Forbidden Planet"))
        assertFalse(AdultContent.isAdult("Midnight in Paris"))
        assertFalse(AdultContent.isAdult("The Naked Gun"))
        assertFalse(AdultContent.isAdult("The Roommate"))
        assertFalse(AdultContent.isAdult("The Girl Next Door"))
        assertFalse(AdultContent.isAdult("Virgin River"))
        assertFalse(AdultContent.isAdult("Taboo"))
        assertFalse(AdultContent.isAdult("Happy Ending"))
        assertFalse(AdultContent.isAdult("The First Time"))
        assertFalse(AdultContent.isAdult("Swallow"))
    }
}
