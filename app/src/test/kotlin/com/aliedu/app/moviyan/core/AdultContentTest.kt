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
    ) = MediaDetails(
        id = MediaId(ProviderKind.MOVIEBOX, "x"),
        title = title,
        type = MediaType.MOVIE,
        genres = genres,
        rating = rating,
        description = description,
    )

    private fun item(title: String, rating: String? = null) = CatalogItem(
        id = MediaId(ProviderKind.MOVIEBOX, "x"),
        title = title,
        type = MediaType.MOVIE,
        rating = rating,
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
}
