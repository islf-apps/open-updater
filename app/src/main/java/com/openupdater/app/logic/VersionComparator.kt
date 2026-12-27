package com.openupdater.app.logic

object VersionComparator {

    private data class ParsedVersion(
        val core: List<Segment>,
        val prerelease: List<Segment>,
    )

    private sealed interface Segment : Comparable<Segment> {
        data class Num(val value: Long) : Segment {
            override fun compareTo(other: Segment): Int = when (other) {
                is Num -> value.compareTo(other.value)
                is Text -> -1
            }
        }

        data class Text(val value: String) : Segment {
            override fun compareTo(other: Segment): Int = when (other) {
                is Num -> 1
                is Text -> value.compareTo(other.value, ignoreCase = true)
            }
        }
    }

    fun normalizeDisplay(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length > 1 && (trimmed[0] == 'v' || trimmed[0] == 'V') && trimmed[1].isDigit()) {
            trimmed.substring(1)
        } else {
            trimmed
        }
    }

    fun compare(versionA: String, versionB: String): Int {
        val a = parse(versionA)
        val b = parse(versionB)

        val maxCore = maxOf(a.core.size, b.core.size)
        for (i in 0 until maxCore) {
            val segA = a.core.getOrElse(i) { Segment.Num(0L) }
            val segB = b.core.getOrElse(i) { Segment.Num(0L) }
            val cmp = segA.compareTo(segB)
            if (cmp != 0) return cmp
        }

        // Release > prerelease when core versions match
        val aPre = a.prerelease
        val bPre = b.prerelease
        if (aPre.isEmpty() && bPre.isEmpty()) return 0
        if (aPre.isEmpty()) return 1
        if (bPre.isEmpty()) return -1

        val maxPre = maxOf(aPre.size, bPre.size)
        for (i in 0 until maxPre) {
            if (i >= aPre.size) return -1
            if (i >= bPre.size) return 1
            val cmp = aPre[i].compareTo(bPre[i])
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun isNewer(remoteVersion: String, installedVersion: String): Boolean {
        return compare(remoteVersion, installedVersion) > 0
    }

    private fun parse(raw: String): ParsedVersion {
        var cleaned = raw.trim()
        // Strip build metadata (+...)
        val plusIdx = cleaned.indexOf('+')
        if (plusIdx >= 0) {
            cleaned = cleaned.substring(0, plusIdx)
        }
        // Strip leading 'v' or 'V' or common prefix before first digit
        val firstDigitIdx = cleaned.indexOfFirst { it.isDigit() }
        if (firstDigitIdx > 0) {
            val prefix = cleaned.substring(0, firstDigitIdx).lowercase()
            if (prefix == "v" || prefix == "ver" || prefix == "version" || prefix.endsWith("-") || prefix.endsWith("_") || prefix.endsWith(" ")) {
                cleaned = cleaned.substring(firstDigitIdx)
            }
        }

        val dashIdx = cleaned.indexOf('-')
        val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""

        return ParsedVersion(
            core = tokenize(corePart),
            prerelease = if (prePart.isBlank()) emptyList() else tokenize(prePart),
        )
    }

    private fun tokenize(input: String): List<Segment> {
        if (input.isBlank()) return emptyList()
        val result = mutableListOf<Segment>()
        val parts = input.split('.', '_', '-')
        for (part in parts) {
            if (part.isEmpty()) continue
            // Split mixed alphanumeric like "rc1" -> ["rc", "1"]
            var idx = 0
            while (idx < part.length) {
                val isDigit = part[idx].isDigit()
                var end = idx + 1
                while (end < part.length && part[end].isDigit() == isDigit) {
                    end++
                }
                val token = part.substring(idx, end)
                if (isDigit) {
                    result.add(Segment.Num(token.toLongOrNull() ?: 0L))
                } else {
                    result.add(Segment.Text(token))
                }
                idx = end
            }
        }
        return result
    }
}
