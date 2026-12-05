package com.aliedu.app.moviyan.core

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Turns a GitHub release body into the handful of blocks the update dialog
 * draws. Release notes are written in Markdown, so the parser keeps only the
 * parts a changelog actually uses and drops the syntax that would otherwise
 * show up as stray `###`, `**` or `-`.
 */
object Changelog {

    sealed interface Block {
        /** A `### Added` style section label. */
        data class Heading(val text: String) : Block

        /** A `- thing` or `1. thing` line. */
        data class Item(val text: String) : Block

        /** Running text between the lists. */
        data class Paragraph(val text: String) : Block
    }

    private val heading = Regex("^#{1,6}\\s+(.*)$")
    private val bullet = Regex("^[-*•]\\s+(.*)$")
    private val numbered = Regex("^\\d+[.)]\\s+(.*)$")
    private val rule = Regex("^[-*_]{3,}$")
    private val bareUrl = Regex("https?://\\S+")

    /**
     * GitHub's generated notes end every line with "by @user in <url>". The
     * dialog shows sentences, so the address, the credit and the dangling
     * "in" all go away.
     */
    private fun tidy(text: String): String = text
        .replace(bareUrl, "")
        .replace(Regex("\\s+by\\s+@[\\w.-]+.*$"), "")
        .replace(Regex("\\s+(in|at|from)\\s*$"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trimEnd('-', '–', ',', ':', '|')

    fun parse(markdown: String?): List<Block> {
        if (markdown.isNullOrBlank()) return emptyList()

        val blocks = mutableListOf<Block>()
        val paragraph = StringBuilder()

        fun flush() {
            val text = tidy(paragraph.toString())
            if (text.isNotEmpty()) blocks += Block.Paragraph(text)
            paragraph.clear()
        }

        var inFence = false
        markdown.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("```") -> {
                    inFence = !inFence
                    flush()
                }
                inFence -> Unit
                line.isEmpty() -> flush()
                // HTML comments and images carry no text worth showing.
                line.startsWith("<!--") -> Unit
                line.startsWith("![") -> Unit
                rule.matches(line) -> flush()
                heading.matches(line) -> {
                    flush()
                    heading.find(line)?.groupValues?.get(1)
                        ?.let(::tidy)
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { blocks += Block.Heading(it) }
                }
                bullet.matches(line) -> {
                    flush()
                    bullet.find(line)?.groupValues?.get(1)
                        ?.let(::tidy)
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { blocks += Block.Item(it) }
                }
                numbered.matches(line) -> {
                    flush()
                    numbered.find(line)?.groupValues?.get(1)
                        ?.let(::tidy)
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { blocks += Block.Item(it) }
                }
                else -> {
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line)
                }
            }
        }
        flush()
        return blocks
    }

    /** "2026-12-05T10:45:37Z" → "5 Dec 2026", or null when unreadable. */
    fun date(iso: String?): String? {
        if (iso.isNullOrBlank()) return null
        return runCatching {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            parser.timeZone = TimeZone.getTimeZone("UTC")
            val parsed = parser.parse(iso) ?: return null
            SimpleDateFormat("d MMM yyyy", Locale.US).format(parsed)
        }.getOrNull()
    }
}
