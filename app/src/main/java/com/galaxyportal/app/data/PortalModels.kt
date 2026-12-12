package com.galaxyportal.app.data

import android.graphics.Bitmap
import android.graphics.Rect

enum class TextSource {
    ACCESSIBILITY,
    OCR,
    MERGED
}

enum class SegmentMode {
    SMART_WORD,
    SINGLE_CHAR
}

enum class EdgeSide {
    RIGHT,
    LEFT,
    BOTH
}

data class ScreenTextBlock(
    val id: String,
    val text: String,
    val bounds: Rect,
    val source: TextSource
)

data class ImageRegion(
    val id: String,
    val bounds: Rect,
    val label: String
)

data class QrCodeResult(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
    val bounds: Rect? = null
)

data class PortalSnapshot(
    val id: Long,
    val capturedAtMs: Long,
    val sourcePackage: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val screenshot: Bitmap?,
    val accessibilityBlocks: List<ScreenTextBlock>,
    val imageRegions: List<ImageRegion>,
    val secureBlocked: Boolean = false,
    val isDemo: Boolean = false
)

data class WordToken(
    val id: Int,
    val text: String,
    val isPunctuation: Boolean = false,
    val isLineBreak: Boolean = false
)

enum class EntityType(val badge: String) {
    QR_CODE("二维码"),
    URL("网址"),
    BILIBILI_VIDEO("B站视频"),
    EXPRESS_TRACKING("快递单号"),
    PHONE("电话号码"),
    EMAIL("电子邮箱"),
    ADDRESS("地址导航"),
    BOOK_OR_MOVIE("影视/书籍"),
    TAOBAO_CODE("口令/好物"),
    COLOR_HEX("色值"),
    ENGLISH_PHRASE("外语快译")
}

data class SmartEntity(
    val id: String,
    val type: EntityType,
    val title: String,
    val value: String,
    val subtitle: String,
    val actionLabel: String
)

enum class SearchEngine(
    val id: String,
    val displayName: String,
    val urlTemplate: String
) {
    BAIDU("baidu", "百度", "https://www.baidu.com/s?wd=%s"),
    BING("bing", "必应", "https://cn.bing.com/search?q=%s"),
    GOOGLE("google", "Google", "https://www.google.com/search?q=%s"),
    ZHIHU("zhihu", "知乎", "https://www.zhihu.com/search?type=content&q=%s"),
    XIAOHONGSHU("xhs", "小红书", "https://www.xiaohongshu.com/search_result?keyword=%s"),
    BILIBILI("bilibili", "B站", "https://search.bilibili.com/all?keyword=%s"),
    TAOBAO("taobao", "淘宝", "https://s.taobao.com/search?q=%s"),
    DOUBAN("douban", "豆瓣", "https://www.douban.com/search?q=%s"),
    AMAP("amap", "高德", "https://uri.amap.com/search?keyword=%s");

    companion object {
        fun fromId(id: String?): SearchEngine = entries.firstOrNull { it.id == id } ?: BAIDU
    }
}

data class TranslationResult(
    val originalText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val engineName: String,
    val dictGloss: String? = null
)

data class TranslatedBlockOverlay(
    val blockId: String,
    val bounds: Rect,
    val originalText: String,
    val translatedText: String,
    val bgColorArgb: Int,
    val isDarkBg: Boolean
)

data class PortalConfig(
    val edgeHandleEnabled: Boolean = false,
    val edgeSide: EdgeSide = EdgeSide.RIGHT,
    val handlePositionPercent: Float = 0.52f,
    val handleHeightDp: Int = 112,
    val handleWidthDp: Int = 18,
    val handleOpacity: Float = 0.34f,
    val hapticFeedback: Boolean = true,
    val hideHandleInLandscape: Boolean = true,
    val showTriggerLauncherIcon: Boolean = true,
    val volumeComboTrigger: Boolean = false,
    val edgePanelDelayMs: Int = 150,
    val showPunctuationInBigBang: Boolean = false,
    val autoCloseAfterCopy: Boolean = false,
    val defaultSegmentMode: SegmentMode = SegmentMode.SMART_WORD,
    val defaultSearchEngine: SearchEngine = SearchEngine.BAIDU,
    val autoScanQrCode: Boolean = true
)
