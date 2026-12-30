package com.aliedu.app.moviyan.core

object Text {
    private val YEAR = Regex("(19|20)\\d{2}")

    fun year(raw: String?): String? =
        raw?.let { YEAR.find(it)?.value }

    fun stripEmojis(input: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < input.length) {
            val cp = input.codePointAt(i)
            val remove = (cp in 0x1F000..0x1FAFF) || (cp in 0x2600..0x27BF) ||
                (cp in 0x2300..0x23FF) || (cp in 0x2B00..0x2BFF) ||
                cp == 0xFE0F || cp == 0x200D
            if (!remove) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    fun clean(raw: String?): String {
        if (raw == null) return ""
        return stripEmojis(raw).replace(Regex("\\s+"), " ").trim()
    }

    fun parseSize(text: String?): Long? {
        if (text == null) return null
        val match = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*(TB|TIB|GB|GIB|MB|MIB|KB|KIB)", RegexOption.IGNORE_CASE)
            .find(text) ?: return null
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        return when (match.groupValues[2].uppercase()) {
            "TB", "TIB" -> (value * 1_099_511_627_776.0).toLong()
            "GB", "GIB" -> (value * 1_073_741_824.0).toLong()
            "MB", "MIB" -> (value * 1_048_576.0).toLong()
            "KB", "KIB" -> (value * 1024.0).toLong()
            else -> null
        }
    }

    fun quality(text: String?): String? {
        val lower = text?.lowercase() ?: return null
        return when {
            lower.contains("2160p") || lower.contains("4k") || lower.contains("uhd") -> "2160p"
            lower.contains("1080p") -> "1080p"
            lower.contains("720p") -> "720p"
            lower.contains("480p") -> "480p"
            lower.contains("360p") -> "360p"
            else -> null
        }
    }

    fun codec(text: String?): String? {
        val compact = text?.lowercase()?.replace(Regex("[.\\s_-]"), "") ?: return null
        return when {
            compact.contains("av1") -> "AV1"
            compact.contains("x265") || compact.contains("hevc") || compact.contains("h265") -> "HEVC"
            compact.contains("x264") || compact.contains("h264") || compact.contains("avc") -> "H.264"
            else -> null
        }
    }

    fun language(text: String?): String? {
        val lower = text?.lowercase() ?: return null
        return when {
            lower.contains("hindi") -> "Hindi"
            lower.contains("bengali") || lower.contains("bangla") -> "Bengali"
            lower.contains("tamil") -> "Tamil"
            lower.contains("telugu") -> "Telugu"
            lower.contains("malayalam") -> "Malayalam"
            lower.contains("korean") -> "Korean"
            lower.contains("japanese") -> "Japanese"
            lower.contains("dual") -> "Dual Audio"
            lower.contains("multi") -> "Multi Audio"
            lower.contains("english") -> "English"
            else -> null
        }
    }

    fun seasonEpisode(text: String?): Pair<Int, Int>? {
        if (text == null) return null
        Regex("S(\\d{1,2})\\s*[.\\-_ ]?\\s*E(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                return m.groupValues[1].toIntOrNull()?.let { s ->
                    m.groupValues[2].toIntOrNull()?.let { e -> s to e }
                }
            }
        Regex("Season\\s*(\\d{1,2}).*?Episode\\s*(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                return m.groupValues[1].toIntOrNull()?.let { s ->
                    m.groupValues[2].toIntOrNull()?.let { e -> s to e }
                }
            }
        return null
    }

    fun episodeNumber(text: String?): Int? {
        if (text == null) return null
        seasonEpisode(text)?.let { return it.second }
        Regex("(?:^|[^0-9])E(?:P|pisode)?\\s*[._-]?(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(text)?.let { return it.groupValues[1].toIntOrNull() }
        return null
    }

    fun resolutionFromLink(link: String): String? {
        val match = Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE).find(link) ?: return null
        return match.groupValues[1] + "p"
    }

    fun cleanTitle(raw: String): String =
        raw.replace(Regex("\\s*[\\[(].*?[\\])]\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Title with language tags and trailing season ranges removed, keeping
     * spaces: `Interstellar [Hindi]` and `MobLand S1-S2` both become the base
     * name that search endpoints recognise.
     */
    fun searchTitle(raw: String): String =
        raw.replace(Regex("\\s*[\\[(].*?[\\])]\\s*"), " ")
            .replace(Regex("\\s+S\\d{1,2}(?:\\s*[-–]\\s*S?\\d{1,2})?\\s*$", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Punctuation-free key used to match the same title across providers. */
    fun baseTitle(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return searchTitle(raw)
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
    }

    /**
     * Scene filenames are dotted, suffixed with the site that hosts them and
     * padded with codec noise. The source list shows this readable version so
     * a row starts with the film instead of `-DL.DUAL.DDP5.1...`.
     */
    fun prettyName(raw: String): String {
        val base = raw
            .replace(Regex("\\.(mkv|mp4|avi|webm|m4v|mov|ts)$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[-_.\\s]*(?:4k)?hdhub(?:\\.[a-z]+)*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[._]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '.', '_')
        val cleaned = base
            .replace(Regex("\\b(2160p|1080p|720p|480p|360p|4k|uhd)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b(hevc|h[\\s.]?265|x265|h[\\s.]?264|x264|avc|av1)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(
                Regex("\\b(web[\\s-]?dl|webrip|bluray|blu[\\s-]?ray|hdrip|dvdrip|remux|proper|repack|nf|amzn|dsnp|dl)\\b", RegexOption.IGNORE_CASE),
                " ",
            )
            .replace(Regex("\\b(ddp|dd|aac|ac3|dts)[\\s.]?\\d(?:[\\s.]\\d)?\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\s+-\\s*"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '.', '_', ',')
        return cleaned.ifBlank { base.ifBlank { raw } }
    }
}
