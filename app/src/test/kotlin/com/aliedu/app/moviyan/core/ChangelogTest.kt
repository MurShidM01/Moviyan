package com.aliedu.app.moviyan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {

    @Test
    fun `headings bullets and paragraphs survive`() {
        val blocks = Changelog.parse(
            """
            ## Highlights
            - Inline player on every title
            - **4K** sources are labelled properly

            A short paragraph.
            """.trimIndent()
        )

        assertEquals(4, blocks.size)
        assertEquals("Highlights", (blocks[0] as Changelog.Block.Heading).text)
        assertEquals("Inline player on every title", (blocks[1] as Changelog.Block.Item).text)
        assertEquals("**4K** sources are labelled properly", (blocks[2] as Changelog.Block.Item).text)
        assertEquals("A short paragraph.", (blocks[3] as Changelog.Block.Paragraph).text)
    }

    @Test
    fun `numbered lines and rules are normalised`() {
        val blocks = Changelog.parse(
            """
            ### Fixes
            1. Downloads resume after a lost connection
            2. Player keeps its position
            ---
            """.trimIndent()
        )

        assertEquals(3, blocks.size)
        assertEquals("Fixes", (blocks[0] as Changelog.Block.Heading).text)
        assertEquals("Downloads resume after a lost connection", (blocks[1] as Changelog.Block.Item).text)
        assertEquals("Player keeps its position", (blocks[2] as Changelog.Block.Item).text)
    }

    @Test
    fun `comments and images are dropped`() {
        val blocks = Changelog.parse(
            """
            <!-- generated -->
            ![screenshot](https://example.com/a.png)
            - Real change
            """.trimIndent()
        )

        assertEquals(1, blocks.size)
        assertEquals("Real change", (blocks[0] as Changelog.Block.Item).text)
    }

    @Test
    fun `generated release links are stripped`() {
        val blocks = Changelog.parse(
            """
            ## What's Changed
            * Fix downloads by @dev in https://github.com/x/y/pull/1
            """.trimIndent()
        )

        assertEquals("What's Changed", (blocks[0] as Changelog.Block.Heading).text)
        assertEquals("Fix downloads by @dev", (blocks[1] as Changelog.Block.Item).text)
    }

    @Test
    fun `blank notes produce no blocks`() {
        assertTrue(Changelog.parse(null).isEmpty())
        assertTrue(Changelog.parse("   \n\n").isEmpty())
    }

    @Test
    fun `release dates are readable`() {
        assertEquals("5 Dec 2026", Changelog.date("2026-12-05T10:45:37Z"))
        assertEquals(null, Changelog.date("not a date"))
    }
}
