package com.galaxyportal.app.core

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.galaxyportal.app.data.EntityType
import com.galaxyportal.app.data.SearchEngine
import com.galaxyportal.app.data.SmartEntity
import java.net.URLEncoder

object PortalActions {

    fun copyText(context: Context, text: String, toastMessage: String = "已复制到剪贴板") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("GalaxyPortal", text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun shareText(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startChooserSafely(context, intent, "分享文字")
    }

    fun shareImage(context: Context, imageUri: Uri, chooserTitle: String = "分享图片") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, imageUri)
            clipData = ClipData.newRawUri("PortalImage", imageUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startChooserSafely(context, intent, chooserTitle)
    }

    /**
     * Visual search ("识图 / 搜同款"):
     * Shares the extracted image straight to installed visual-search handlers (Google Lens, 淘宝拍立淘,
     * 百度识图, 微信扫一扫, 三星识物, etc.) via Android's native image intent chooser.
     */
    fun openVisualSearchChooser(context: Context, imageUri: Uri) {
        shareImage(context, imageUri, "选择识图 / 搜同款应用（如淘宝、百度、Google 镜头）")
    }

    fun openUrl(context: Context, url: String) {
        val normalized = if (url.startsWith("http://", ignoreCase = true) ||
            url.startsWith("https://", ignoreCase = true)
        ) url else "https://$url"
        openUriSafely(context, Uri.parse(normalized))
    }

    fun searchText(context: Context, query: String, engine: SearchEngine) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val encoded = URLEncoder.encode(trimmed, "UTF-8")

        // Try native deep link for selected Chinese apps first, then fall back to web
        val deepLinkUri: Uri? = when (engine) {
            SearchEngine.AMAP -> Uri.parse("androidamap://poi?sourceApplication=GalaxyPortal&keywords=$encoded&dev=0")
            SearchEngine.BILIBILI -> Uri.parse("bilibili://search?keyword=$encoded")
            else -> null
        }

        if (deepLinkUri != null && tryOpenUri(context, deepLinkUri)) {
            return
        }

        val webUrl = String.format(engine.urlTemplate, encoded)
        openUrl(context, webUrl)
    }

    fun executeEntity(
        context: Context,
        entity: SmartEntity,
        onTranslateRequest: ((String) -> Unit)? = null
    ) {
        when (entity.type) {
            EntityType.QR_CODE -> {
                val raw = entity.value
                if (raw.startsWith("http://", ignoreCase = true) ||
                    raw.startsWith("https://", ignoreCase = true)
                ) {
                    openUrl(context, raw)
                } else {
                    copyText(context, raw, "已复制二维码内容")
                }
            }

            EntityType.URL -> openUrl(context, entity.value)

            EntityType.BILIBILI_VIDEO -> {
                val bv = entity.value
                val appUri = Uri.parse("bilibili://video/$bv")
                if (!tryOpenUri(context, appUri)) {
                    openUrl(context, "https://www.bilibili.com/video/$bv")
                }
            }

            EntityType.EXPRESS_TRACKING -> {
                val encoded = URLEncoder.encode(entity.value, "UTF-8")
                copyText(context, entity.value, "已复制单号并查询物流")
                openUrl(context, "https://m.kuaidi100.com/result.jsp?nu=$encoded")
            }

            EntityType.PHONE -> {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${entity.value}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivitySafely(context, dialIntent)
            }

            EntityType.EMAIL -> {
                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${entity.value}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (!startActivitySafely(context, mailIntent)) {
                    copyText(context, entity.value, "已复制邮箱地址")
                }
            }

            EntityType.ADDRESS -> {
                val encoded = URLEncoder.encode(entity.value, "UTF-8")
                val amapUri = Uri.parse("androidamap://poi?sourceApplication=GalaxyPortal&keywords=$encoded&dev=0")
                val baiduUri = Uri.parse("baidumap://map/geocoder?address=$encoded&src=GalaxyPortal")
                val geoUri = Uri.parse("geo:0,0?q=$encoded")
                when {
                    tryOpenUri(context, amapUri) -> Unit
                    tryOpenUri(context, baiduUri) -> Unit
                    tryOpenUri(context, geoUri) -> Unit
                    else -> openUrl(context, "https://uri.amap.com/search?keyword=$encoded")
                }
            }

            EntityType.BOOK_OR_MOVIE -> {
                searchText(context, entity.value, SearchEngine.DOUBAN)
            }

            EntityType.TAOBAO_CODE -> {
                copyText(context, entity.value, "已复制口令，正在打开淘宝")
                val launchTaobao = context.packageManager.getLaunchIntentForPackage("com.taobao.taobao")
                if (launchTaobao != null) {
                    launchTaobao.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivitySafely(context, launchTaobao)
                } else {
                    searchText(context, entity.value, SearchEngine.TAOBAO)
                }
            }

            EntityType.COLOR_HEX -> {
                copyText(context, entity.value, "已复制颜色值 ${entity.value}")
            }

            EntityType.ENGLISH_PHRASE -> {
                if (onTranslateRequest != null) {
                    onTranslateRequest(entity.value)
                } else {
                    copyText(context, entity.value)
                }
            }
        }
    }

    private fun tryOpenUri(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun openUriSafely(context: Context, uri: Uri) {
        if (!tryOpenUri(context, uri)) {
            Toast.makeText(context, "未找到可打开该链接的应用", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startActivitySafely(context: Context, intent: Intent): Boolean {
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun startChooserSafely(context: Context, intent: Intent, title: String) {
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!startActivitySafely(context, chooser)) {
            Toast.makeText(context, "没有可用的分享目标应用", Toast.LENGTH_SHORT).show()
        }
    }
}
