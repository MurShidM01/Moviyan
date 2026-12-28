package com.aliedu.app.moviyan.core

/**
 * Shared guard for user-supplied hosts (Stremio add-ons and mirror pages).
 * Rejects loopback, link-local, private-network and mDNS names so a saved
 * URL cannot be reused to probe the device's local network at request time.
 */
fun isLocalOrPrivateHost(rawHost: String): Boolean {
    val host = rawHost.trim().lowercase().trimStart('[').trimEnd(']').trimEnd('.')
    if (host.isEmpty()) return true
    if (host == "localhost" || host.endsWith(".localhost")) return true
    if (host.endsWith(".local") ||
        host.endsWith(".internal") ||
        host.endsWith(".lan") ||
        host.endsWith(".home.arpa")
    ) return true
    // Single-label names only resolve through local search domains.
    if (!host.contains('.') && !host.contains(':')) return true
    parseIpv4(host)?.let { return isPrivateIpv4(it) }
    if (host.contains(':')) {
        // Malformed IPv6 literals cannot be trusted to resolve publicly.
        val bytes = parseIpv6(host) ?: return true
        return isPrivateIpv6(bytes)
    }
    return false
}

/** Parses inet_aton-style IPv4 (decimal, octal `0177`, hex `0x7f`, 1-4 parts). */
private fun parseIpv4(host: String): ByteArray? {
    if (host.isEmpty()) return null
    val parts = host.split('.')
    if (parts.size !in 1..4) return null
    val values = LongArray(parts.size)
    for ((index, part) in parts.withIndex()) {
        val value = parseIpv4Part(part) ?: return null
        val max = if (index == parts.lastIndex) {
            (1L shl (8 * (5 - parts.size))) - 1
        } else {
            255L
        }
        if (value !in 0L..max) return null
        values[index] = value
    }
    var address = values[0]
    for (index in 1 until parts.size) {
        val shift = if (index == parts.lastIndex) 8 * (5 - parts.size) else 8
        address = (address shl shift) or values[index]
    }
    return byteArrayOf(
        ((address shr 24) and 0xFF).toByte(),
        ((address shr 16) and 0xFF).toByte(),
        ((address shr 8) and 0xFF).toByte(),
        (address and 0xFF).toByte(),
    )
}

private fun parseIpv4Part(part: String): Long? = when {
    part.startsWith("0x") -> part.substring(2)
        .takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
        ?.toLongOrNull(16)
    part.length > 1 && part[0] == '0' -> part
        .takeIf { it.all { c -> c in '0'..'7' } }
        ?.toLongOrNull(8)
    else -> part
        .takeIf { it.all { c -> c in '0'..'9' } }
        ?.toLongOrNull(10)
}

private fun parseIpv6(host: String): ByteArray? {
    if (host.isEmpty() || host.contains('%')) return null
    val doubleColon = host.indexOf("::")
    if (doubleColon >= 0 && host.indexOf("::", doubleColon + 1) >= 0) return null
    val headPart = if (doubleColon >= 0) host.substring(0, doubleColon) else host
    val tailPart = if (doubleColon >= 0) host.substring(doubleColon + 2) else ""
    val head = parseHextets(headPart, allowIpv4 = doubleColon < 0) ?: return null
    val tail = if (doubleColon >= 0) {
        parseHextets(tailPart, allowIpv4 = true) ?: return null
    } else {
        emptyList()
    }
    val total = head.size + tail.size
    if (doubleColon >= 0) {
        if (total > 7) return null
    } else if (total != 8) {
        return null
    }
    val groups = IntArray(8)
    head.forEachIndexed { index, value -> groups[index] = value }
    val zeros = 8 - total
    tail.forEachIndexed { index, value -> groups[head.size + zeros + index] = value }
    val bytes = ByteArray(16)
    for (index in 0 until 8) {
        bytes[index * 2] = (groups[index] shr 8).toByte()
        bytes[index * 2 + 1] = (groups[index] and 0xFF).toByte()
    }
    return bytes
}

private fun parseHextets(part: String, allowIpv4: Boolean): List<Int>? {
    if (part.isEmpty()) return emptyList()
    val tokens = part.split(':')
    val result = ArrayList<Int>(tokens.size + 1)
    tokens.forEachIndexed { index, token ->
        if (token.isEmpty()) return null
        if (token.contains('.')) {
            if (!allowIpv4 || index != tokens.lastIndex) return null
            val v4 = parseIpv4(token) ?: return null
            result += ((v4[0].toInt() and 0xFF) shl 8) or (v4[1].toInt() and 0xFF)
            result += ((v4[2].toInt() and 0xFF) shl 8) or (v4[3].toInt() and 0xFF)
        } else {
            if (token.length > 4 || !token.all { it in '0'..'9' || it in 'a'..'f' }) return null
            result += token.toInt(16)
        }
    }
    return result
}

private fun isPrivateIpv4(bytes: ByteArray): Boolean {
    val a = bytes[0].toInt() and 0xFF
    val b = bytes[1].toInt() and 0xFF
    val c = bytes[2].toInt() and 0xFF
    return when {
        a == 0 || a == 10 || a == 127 -> true
        a == 100 && b in 64..127 -> true
        a == 169 && b == 254 -> true
        a == 172 && b in 16..31 -> true
        a == 192 && b == 168 -> true
        a == 192 && b == 0 && c == 2 -> true
        a == 198 && b in 18..19 -> true
        a == 198 && b == 51 && c == 100 -> true
        a == 203 && b == 0 && c == 113 -> true
        a >= 224 -> true
        else -> false
    }
}

private fun isPrivateIpv6(bytes: ByteArray): Boolean {
    val first = bytes[0].toInt() and 0xFF
    val second = bytes[1].toInt() and 0xFF
    val allZeroPrefix12 = (0 until 12).all { bytes[it].toInt() == 0 }
    if (allZeroPrefix12) {
        // ::, ::1 and IPv4-compatible addresses.
        return isPrivateIpv4(bytes.copyOfRange(12, 16))
    }
    // IPv4-mapped ::ffff:0:0/96.
    if ((0 until 10).all { bytes[it].toInt() == 0 } &&
        (bytes[10].toInt() and 0xFF) == 0xFF &&
        (bytes[11].toInt() and 0xFF) == 0xFF
    ) {
        return isPrivateIpv4(bytes.copyOfRange(12, 16))
    }
    // NAT64 64:ff9b::/96 embedding a private IPv4 address.
    if (first == 0x00 &&
        second == 0x64 &&
        (bytes[2].toInt() and 0xFF) == 0xFF &&
        (bytes[3].toInt() and 0xFF) == 0x9B &&
        (4 until 12).all { bytes[it].toInt() == 0 }
    ) {
        return isPrivateIpv4(bytes.copyOfRange(12, 16))
    }
    // Link-local fe80::/10 and deprecated site-local fec0::/10.
    if (first == 0xFE && (second and 0xC0) == 0x80) return true
    if (first == 0xFE && (second and 0xC0) == 0xC0) return true
    // Unique local fc00::/7.
    if ((first and 0xFE) == 0xFC) return true
    // Multicast ff00::/8.
    if (first == 0xFF) return true
    return false
}
