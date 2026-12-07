package com.galaxyportal.app.core

import com.galaxyportal.app.data.EntityType
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.SmartEntity

/**
 * Extracts actionable MIUI Portal ("传送门") smart entity cards from screen text and QR scans.
 */
object EntityExtractor {

    private val urlRegex = Regex("""(?:https?://|www\.)[^\s\u4e00-\u9fa5"'<>()（）【】《》]+""")
    private val bvRegex = Regex("""\b(BV1[0-9A-Za-z]{9})\b""")
    private val emailRegex = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
    private val mobilePhoneRegex = Regex("""(?<!\d)(?:\+?86[-\s]?)?(1[3-9]\d{9})(?!\d)""")
    private val hotlineRegex = Regex("""(?<!\d)(400[-\s]?\d{3}[-\s]?\d{4}|0\d{2,3}-\d{7,8})(?!\d)""")

    // Express tracking patterns (SF, JD, YTO, ZTO, STO, YD, J&T, EMS, Cainiao)
    private val trackingPrefixRegex = Regex("""(?<![A-Za-z0-9])(SF\d{12,15}|JD[A-Z0-9]{10,15}|YT\d{13}|JT\d{13}|DPK\d{12}|CN\d{11,14}|7[3578]\d{12}|4[36]\d{12}|31\d{11}|98\d{11})(?!\d)""")

    // Chinese address heuristics
    private val addressRegex = Regex(
        """(?:[\u4e00-\u9fa5]{2,5}(?:省|市|自治区|特别行政区))?(?:[\u4e00-\u9fa5]{2,5}(?:市|区|县|旗))?[\u4e00-\u9fa50-9]{2,16}(?:路|街|大道|巷|弄|广场|大厦|中心|科技园|产业园|大学|学院|医院|机场|火车站|高铁站|地铁站|酒店|园区|写字楼)(?:[\u4e00-\u9fa50-9号栋座室楼层\-]{0,12})"""
    )

    private val bookMovieRegex = Regex("""《([^《》\n]{2,24})》""")
    private val taobaoCodeRegex = Regex("""[￥$₴€£¢]([A-Za-z0-9]{8,14})[￥$₴€£¢]""")
    private val colorHexRegex = Regex("""(?<![A-Za-z0-9])#([0-9A-Fa-f]{6})\b""")
    private val englishPhraseRegex = Regex("""[A-Za-z][A-Za-z0-9'’,\-\s]{4,80}[A-Za-z.!?]""")

    fun extract(
        text: String,
        qrCodes: List<QrCodeResult> = emptyList(),
        maxEntities: Int = 12
    ): List<SmartEntity> {
        val entities = mutableListOf<SmartEntity>()
        val seenKeys = hashSetOf<String>()

        fun addUnique(entity: SmartEntity) {
            if (entities.size >= maxEntities) return
            val dedupKey = "${entity.type.name}:${entity.value.trim().lowercase()}"
            if (seenKeys.add(dedupKey)) {
                entities += entity
            }
        }

        // 1. QR / Barcodes always take highest priority
        qrCodes.forEachIndexed { idx, qr ->
            val raw = qr.rawValue.trim()
            if (raw.isNotEmpty()) {
                val isUrl = raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true)
                addUnique(
                    SmartEntity(
                        id = "qr_$idx",
                        type = EntityType.QR_CODE,
                        title = if (isUrl) "图中二维码链接" else "图中${qr.formatLabel}",
                        value = raw,
                        subtitle = raw.take(64),
                        actionLabel = if (isUrl) "打开链接" else "复制内容"
                    )
                )
            }
        }

        if (text.isBlank()) return entities

        // 2. Bilibili BV IDs
        bvRegex.findAll(text).forEach { match ->
            val bv = match.groupValues[1]
            addUnique(
                SmartEntity(
                    id = "bv_$bv",
                    type = EntityType.BILIBILI_VIDEO,
                    title = "B站视频 $bv",
                    value = bv,
                    subtitle = "直达哔哩哔哩播放或查看详情",
                    actionLabel = "打开B站"
                )
            )
        }

        // 3. URLs
        urlRegex.findAll(text).forEach { match ->
            val cleaned = match.value.trimEnd('.', ',', ';', '!', '?', ')', ']', '}', '。', '，')
            val fullUrl = if (cleaned.startsWith("http", ignoreCase = true)) cleaned else "https://$cleaned"
            addUnique(
                SmartEntity(
                    id = "url_${fullUrl.hashCode()}",
                    type = EntityType.URL,
                    title = extractHostLabel(fullUrl),
                    value = fullUrl,
                    subtitle = fullUrl.take(56),
                    actionLabel = "打开网页"
                )
            )
        }

        // 4. Taobao / shopping share codes
        taobaoCodeRegex.findAll(text).forEach { match ->
            val code = match.value
            addUnique(
                SmartEntity(
                    id = "tb_${code.hashCode()}",
                    type = EntityType.TAOBAO_CODE,
                    title = "淘口令 / 商品口令",
                    value = code,
                    subtitle = "复制口令并跳转淘宝查看",
                    actionLabel = "去淘宝"
                )
            )
        }

        // 5. Express tracking numbers
        trackingPrefixRegex.findAll(text).forEach { match ->
            val code = match.groupValues[1]
            // Avoid mistaking plain timestamps or phones
            if (code.length >= 11) {
                val carrier = guessCarrierName(code)
                addUnique(
                    SmartEntity(
                        id = "exp_$code",
                        type = EntityType.EXPRESS_TRACKING,
                        title = "$carrier · $code",
                        value = code,
                        subtitle = "一键查询物流进度",
                        actionLabel = "查快递"
                    )
                )
            }
        }

        // 6. Phone numbers & hotlines
        mobilePhoneRegex.findAll(text).forEach { match ->
            val phone = match.groupValues[1]
            addUnique(
                SmartEntity(
                    id = "tel_$phone",
                    type = EntityType.PHONE,
                    title = formatPhoneDisplay(phone),
                    value = phone,
                    subtitle = "手机号码 · 拨号或复制",
                    actionLabel = "拨打"
                )
            )
        }
        hotlineRegex.findAll(text).forEach { match ->
            val phone = match.groupValues[1].replace(" ", "")
            addUnique(
                SmartEntity(
                    id = "hotline_$phone",
                    type = EntityType.PHONE,
                    title = phone,
                    value = phone,
                    subtitle = "服务电话 / 座机",
                    actionLabel = "拨打"
                )
            )
        }

        // 7. Emails
        emailRegex.findAll(text).forEach { match ->
            val email = match.value
            addUnique(
                SmartEntity(
                    id = "mail_$email",
                    type = EntityType.EMAIL,
                    title = email,
                    value = email,
                    subtitle = "电子邮箱 · 写邮件或复制",
                    actionLabel = "发邮件"
                )
            )
        }

        // 8. Addresses / POIs
        addressRegex.findAll(text).forEach { match ->
            val addr = match.value.trim()
            if (addr.length >= 4 && !addr.startsWith("http")) {
                addUnique(
                    SmartEntity(
                        id = "addr_${addr.hashCode()}",
                        type = EntityType.ADDRESS,
                        title = addr,
                        value = addr,
                        subtitle = "识别到地点/地址 · 高德导航",
                        actionLabel = "去这里"
                    )
                )
            }
        }

        // 9. Books / Movies / Shows in 《》
        bookMovieRegex.findAll(text).forEach { match ->
            val name = match.groupValues[1].trim()
            if (name.length >= 2) {
                addUnique(
                    SmartEntity(
                        id = "media_${name.hashCode()}",
                        type = EntityType.BOOK_OR_MOVIE,
                        title = "《$name》",
                        value = name,
                        subtitle = "影视 / 书籍 / 作品 · 豆瓣搜索",
                        actionLabel = "搜豆瓣"
                    )
                )
            }
        }

        // 10. Hex Colors
        colorHexRegex.findAll(text).forEach { match ->
            val hex = "#${match.groupValues[1].uppercase()}"
            addUnique(
                SmartEntity(
                    id = "color_$hex",
                    type = EntityType.COLOR_HEX,
                    title = "色值 $hex",
                    value = hex,
                    subtitle = "点击复制十六进制颜色",
                    actionLabel = "复制色值"
                )
            )
        }

        // 11. Prominent English sentence/phrase for 1-tap translate
        val bestEnglish = englishPhraseRegex.findAll(text)
            .map { it.value.trim() }
            .filter { candidate ->
                candidate.count { it in 'A'..'Z' || it in 'a'..'z' } >= 8 &&
                    !candidate.contains("http", ignoreCase = true) &&
                    !candidate.contains("www.", ignoreCase = true) &&
                    !candidate.contains("@") &&
                    !candidate.startsWith("BV1") &&
                    candidate.contains(' ')
            }
            .maxByOrNull { it.length }

        if (bestEnglish != null) {
            addUnique(
                SmartEntity(
                    id = "en_${bestEnglish.hashCode()}",
                    type = EntityType.ENGLISH_PHRASE,
                    title = bestEnglish.take(36) + if (bestEnglish.length > 36) "…" else "",
                    value = bestEnglish,
                    subtitle = "检测到英文片段 · 一键翻译",
                    actionLabel = "翻译"
                )
            )
        }

        return entities
    }

    private fun extractHostLabel(url: String): String {
        val withoutScheme = url.substringAfter("://", url)
        val host = withoutScheme.substringBefore('/').substringBefore('?')
        return host.removePrefix("www.").ifBlank { "网页链接" }
    }

    private fun guessCarrierName(code: String): String = when {
        code.startsWith("SF") -> "顺丰速运"
        code.startsWith("JD") -> "京东物流"
        code.startsWith("YT") -> "圆通速递"
        code.startsWith("JT") -> "极兔速递"
        code.startsWith("DPK") -> "德邦快递"
        code.startsWith("CN") -> "菜鸟裹裹"
        code.startsWith("75") || code.startsWith("78") || code.startsWith("73") -> "中通快递"
        code.startsWith("77") -> "申通快递"
        code.startsWith("43") || code.startsWith("46") || code.startsWith("31") -> "韵达快递"
        code.startsWith("98") -> "中国邮政"
        else -> "快递单号"
    }

    private fun formatPhoneDisplay(phone: String): String {
        return if (phone.length == 11) {
            "${phone.substring(0, 3)} ${phone.substring(3, 7)} ${phone.substring(7)}"
        } else phone
    }
}
