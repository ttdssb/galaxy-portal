package com.galaxyportal.app.core

import com.galaxyportal.app.data.SegmentMode
import com.galaxyportal.app.data.WordToken
import java.util.Locale

/**
 * High-accuracy Chinese/English word & character segmenter for Big Bang ("炸词").
 *
 * Strategy:
 * 1. Protect structured atomic tokens first (URLs, emails, BV IDs, phone/tracking numbers,
 *    dates, decimals/prices, hashtags, mentions, English words).
 * 2. Segment CJK spans via Android's built-in ICU dictionary BreakIterator (CJDict) when
 *    running on Android, falling back gracefully on plain JVM unit tests.
 * 3. Support instant toggle between SMART_WORD ("智能分词") and SINGLE_CHAR ("按字拆").
 */
object TextSegmenter {

    private val atomicRegex = Regex(
        buildString {
            append("""https?://[^\s\u4e00-\u9fa5"'<>()（）【】《》]+""")
            append("""|www\.[A-Za-z0-9\-._~:/?#\[\]@!$&'()*+,;=%]+""")
            append("""|[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
            append("""|BV1[0-9A-Za-z]{9}""")
            append("""|#[0-9A-Fa-f]{6}\b""")
            append("""|\d{4}[-/年]\d{1,2}[-/月]\d{1,2}日?""")
            append("""|[¥￥$€£]\s?\d+(?:\.\d+)?""")
            append("""|(?:\+?86[-\s]?)?1[3-9]\d{9}""")
            append("""|[A-Za-z]{2,4}\d{9,16}""")
            append("""|\d+(?:\.\d+)?[A-Za-z%]+""")
            append("""|\d+(?:\.\d+)?""")
            append("""|[A-Za-z][A-Za-z0-9]*(?:['’\-][A-Za-z0-9]+)*""")
        }
    )

    private val punctuationChars = setOf(
        '，', '。', '、', '！', '？', '：', '；', '“', '”', '‘', '’',
        '（', '）', '【', '】', '《', '》', '—', '…', '·', '「', '」', '『', '』',
        ',', '.', '!', '?', ':', ';', '"', '\'', '(', ')', '[', ']', '{', '}',
        '<', '>', '/', '\\', '|', '~', '`', '@', '#', '$', '%', '^', '&', '*',
        '_', '+', '=', '-'
    )

    fun segment(
        rawText: String,
        mode: SegmentMode = SegmentMode.SMART_WORD,
        includePunctuation: Boolean = false
    ): List<WordToken> {
        val cleaned = rawText.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (cleaned.isEmpty()) return emptyList()

        val tokens = mutableListOf<WordToken>()
        var nextId = 0

        val lines = cleaned.split('\n')
        lines.forEachIndexed { lineIdx, line ->
            val trimmedLine = line.trim()
            if (trimmedLine.isNotEmpty()) {
                segmentLine(trimmedLine, mode, includePunctuation).forEach { (text, isPunct) ->
                    tokens += WordToken(
                        id = nextId++,
                        text = text,
                        isPunctuation = isPunct,
                        isLineBreak = false
                    )
                }
                if (lineIdx < lines.lastIndex && tokens.isNotEmpty() && !tokens.last().isLineBreak) {
                    tokens += WordToken(
                        id = nextId++,
                        text = "\n",
                        isPunctuation = true,
                        isLineBreak = true
                    )
                }
            }
        }
        return tokens
    }

    private fun segmentLine(
        line: String,
        mode: SegmentMode,
        includePunctuation: Boolean
    ): List<Pair<String, Boolean>> {
        val result = mutableListOf<Pair<String, Boolean>>()
        var cursor = 0

        for (match in atomicRegex.findAll(line)) {
            if (match.range.first > cursor) {
                val gap = line.substring(cursor, match.range.first)
                segmentPlainSpan(gap, mode, includePunctuation, result)
            }
            val atom = match.value.trim()
            if (atom.isNotEmpty()) {
                if (mode == SegmentMode.SINGLE_CHAR && atom.length <= 4 && atom.all { isCjk(it) }) {
                    atom.forEach { ch -> result += ch.toString() to false }
                } else {
                    result += atom to false
                }
            }
            cursor = match.range.last + 1
        }

        if (cursor < line.length) {
            segmentPlainSpan(line.substring(cursor), mode, includePunctuation, result)
        }
        return result
    }

    private fun segmentPlainSpan(
        span: String,
        mode: SegmentMode,
        includePunctuation: Boolean,
        out: MutableList<Pair<String, Boolean>>
    ) {
        if (span.isBlank()) return

        if (mode == SegmentMode.SINGLE_CHAR) {
            for (ch in span) {
                if (ch.isWhitespace()) continue
                val isPunct = isPunctuation(ch)
                if (!isPunct || includePunctuation) {
                    out += ch.toString() to isPunct
                }
            }
            return
        }

        // SMART_WORD mode: try Android ICU dictionary word iterator first
        val icuPieces = segmentWithIcuIfAvailable(span)
        val pieces = icuPieces ?: segmentJvmFallback(span)
        for (piece in pieces) {
            val trimmed = piece.trim()
            if (trimmed.isEmpty()) continue
            val isPunct = trimmed.all { isPunctuation(it) }
            if (!isPunct || includePunctuation) {
                out += trimmed to isPunct
            }
        }
    }

    private fun segmentWithIcuIfAvailable(text: String): List<String>? {
        return try {
            val cls = Class.forName("android.icu.text.BreakIterator")
            val getWordInstance = cls.getMethod("getWordInstance", Locale::class.java)
            val iterator = getWordInstance.invoke(null, Locale.SIMPLIFIED_CHINESE)
            val setText = cls.getMethod("setText", String::class.java)
            val first = cls.getMethod("first")
            val next = cls.getMethod("next")
            setText.invoke(iterator, text)

            val pieces = mutableListOf<String>()
            var start = first.invoke(iterator) as Int
            var end = next.invoke(iterator) as Int
            while (end != -1) {
                val part = text.substring(start, end)
                if (part.isNotBlank()) {
                    pieces += part
                }
                start = end
                end = next.invoke(iterator) as Int
            }
            pieces
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Fallback used only in JVM unit tests where android.icu.text.BreakIterator is absent.
     */
    private fun segmentJvmFallback(text: String): List<String> {
        val iterator = java.text.BreakIterator.getWordInstance(Locale.SIMPLIFIED_CHINESE)
        iterator.setText(text)
        val pieces = mutableListOf<String>()
        var start = iterator.first()
        var end = iterator.next()
        while (end != java.text.BreakIterator.DONE) {
            val part = text.substring(start, end)
            if (part.isNotBlank()) {
                // Plain JDK BreakIterator often groups long CJK runs; split into 2-char chunks if >4 chars
                if (part.length > 4 && part.all { isCjk(it) }) {
                    var i = 0
                    while (i < part.length) {
                        val step = if (part.length - i == 3) 3 else minOf(2, part.length - i)
                        pieces += part.substring(i, i + step)
                        i += step
                    }
                } else {
                    pieces += part
                }
            }
            start = end
            end = iterator.next()
        }
        return pieces
    }

    /**
     * Joins selected tokens into clean, human-readable text:
     * inserts spaces only between adjacent Latin/digit words, never between Chinese characters.
     */
    fun joinTokens(tokens: List<WordToken>): String {
        val visible = tokens.filter { !it.isLineBreak }
        if (visible.isEmpty()) return ""
        val sb = StringBuilder()
        var prevText: String? = null
        for (token in visible) {
            val cur = token.text
            if (prevText != null && needsSpaceBetween(prevText, cur)) {
                sb.append(' ')
            }
            sb.append(cur)
            prevText = cur
        }
        return sb.toString()
    }

    private fun needsSpaceBetween(prev: String, cur: String): Boolean {
        if (prev.isEmpty() || cur.isEmpty()) return false
        val lastChar = prev.last()
        val firstChar = cur.first()
        if (isPunctuation(lastChar) || isPunctuation(firstChar)) return false
        val prevLatinOrDigit = lastChar.code < 128 && lastChar.isLetterOrDigit()
        val curLatinOrDigit = firstChar.code < 128 && firstChar.isLetterOrDigit()
        return prevLatinOrDigit && curLatinOrDigit
    }

    private fun isPunctuation(ch: Char): Boolean {
        if (ch in punctuationChars) return true
        val type = Character.getType(ch)
        return type == Character.CONNECTOR_PUNCTUATION.toInt() ||
            type == Character.DASH_PUNCTUATION.toInt() ||
            type == Character.START_PUNCTUATION.toInt() ||
            type == Character.END_PUNCTUATION.toInt() ||
            type == Character.OTHER_PUNCTUATION.toInt() ||
            type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.FINAL_QUOTE_PUNCTUATION.toInt()
    }

    fun isCjk(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0xF900..0xFAFF)
    }

    fun isPrimarilyChinese(text: String): Boolean {
        var cjk = 0
        var latin = 0
        for (ch in text) {
            if (isCjk(ch)) cjk++
            else if (ch in 'A'..'Z' || ch in 'a'..'z') latin++
        }
        if (cjk == 0) return false
        return cjk * 2 >= latin
    }
}
