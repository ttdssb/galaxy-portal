package com.galaxyportal.app.core

import com.galaxyportal.app.data.EntityType
import com.galaxyportal.app.data.QrCodeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityExtractorTest {

    @Test
    fun extractsRichPortalEntities() {
        val text = """
            推荐电影《星际穿越》，解析 BV1xx411c7mD
            地址：上海市浦东新区陆家嘴环路1000号
            顺丰单号：SF1428579988123
            联系：13800138000 / hi@galaxy.dev
            网址：https://www.samsung.com.cn
            配色：#0381FE
            Samsung One UI makes daily workflows super smooth.
        """.trimIndent()

        val entities = EntityExtractor.extract(
            text = text,
            qrCodes = listOf(QrCodeResult("https://example.com/qr", "https://example.com/qr", "二维码"))
        )
        val types = entities.map { it.type }.toSet()

        assertTrue(EntityType.QR_CODE in types)
        assertTrue(EntityType.BILIBILI_VIDEO in types)
        assertTrue(EntityType.URL in types)
        assertTrue(EntityType.EXPRESS_TRACKING in types)
        assertTrue(EntityType.PHONE in types)
        assertTrue(EntityType.EMAIL in types)
        assertTrue(EntityType.ADDRESS in types)
        assertTrue(EntityType.BOOK_OR_MOVIE in types)
        assertTrue(EntityType.COLOR_HEX in types)
        assertTrue(EntityType.ENGLISH_PHRASE in types)

        assertEquals(EntityType.QR_CODE, entities.first().type)
    }

    @Test
    fun extractsTaobaoShareCode() {
        val text = "复制打开淘宝 ￥Ab12Cd34Ef56￥ 领券购买"
        val entities = EntityExtractor.extract(text)
        assertTrue(entities.any { it.type == EntityType.TAOBAO_CODE && it.value == "￥Ab12Cd34Ef56￥" })
    }
}
