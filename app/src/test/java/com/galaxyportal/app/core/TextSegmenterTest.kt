package com.galaxyportal.app.core

import com.galaxyportal.app.data.SegmentMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSegmenterTest {

    @Test
    fun protectsUrlsEmailsAndBvIdsAsAtomicTokens() {
        val input = "查看 https://www.samsung.com.cn/galaxy 和视频 BV1xx411c7mD 或联系 test@example.com"
        val tokens = TextSegmenter.segment(input, SegmentMode.SMART_WORD)
        val texts = tokens.map { it.text }

        assertTrue("URL should stay intact", "https://www.samsung.com.cn/galaxy" in texts)
        assertTrue("BV ID should stay intact", "BV1xx411c7mD" in texts)
        assertTrue("Email should stay intact", "test@example.com" in texts)
    }

    @Test
    fun singleCharModeSplitsChineseIntoCharacters() {
        val tokens = TextSegmenter.segment("三星手机", SegmentMode.SINGLE_CHAR)
        val texts = tokens.filter { !it.isLineBreak }.map { it.text }
        assertEquals(listOf("三", "星", "手", "机"), texts)
    }

    @Test
    fun joinTokensInsertsSpacesOnlyBetweenLatinWords() {
        val tokens = TextSegmenter.segment("三星Galaxy S25 Ultra支持5G和120Hz很好用", SegmentMode.SMART_WORD)
        val texts = tokens.map { it.text }
        assertTrue("S25 should remain a single token", "S25" in texts)
        assertTrue("5G should remain a single token", "5G" in texts)
        assertTrue("120Hz should remain a single token", "120Hz" in texts)

        val joined = TextSegmenter.joinTokens(tokens)
        assertEquals("三星Galaxy S25 Ultra支持5G和120Hz很好用", joined)
    }

    @Test
    fun detectsPrimaryChineseCorrectly() {
        assertTrue(TextSegmenter.isPrimarilyChinese("小米传送门复刻版"))
        assertFalse(TextSegmenter.isPrimarilyChinese("Galaxy Portal for Samsung One UI"))
    }

    @Test
    fun respectsIncludePunctuationToggle() {
        val withoutPunct = TextSegmenter.segment("你好，三星！", SegmentMode.SMART_WORD, includePunctuation = false)
        val withPunct = TextSegmenter.segment("你好，三星！", SegmentMode.SMART_WORD, includePunctuation = true)

        assertFalse("Comma should be omitted when disabled", withoutPunct.any { it.text == "，" })
        assertTrue("Comma should be kept when enabled", withPunct.any { it.text == "，" })
        assertTrue("Exclamation should be kept when enabled", withPunct.any { it.text == "！" })
    }
}
