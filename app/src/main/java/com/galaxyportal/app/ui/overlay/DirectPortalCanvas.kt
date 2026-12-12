package com.galaxyportal.app.ui.overlay

import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.SmartEntity
import com.galaxyportal.app.data.TranslatedBlockOverlay
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Xiaomi HyperOS / MIUI Portal ("小米传送门") direct-on-screen interactive canvas:
 * - Keeps the frozen captured screen completely unobstructed!
 * - Tap ANY text paragraph directly -> pops compact Big Bang bubble for JUST that paragraph.
 * - Tap ANY detected image card directly -> pops crisp Image Preview card (Save / OCR / QR / Visual Search).
 * - Drag ANYWHERE to lasso a freeform region -> pops instant floating action pill right over your box.
 * - Toggle "全屏翻译" -> overlays translated text directly onto original text positions on screen!
 */
@Composable
fun DirectPortalCanvas(
    screenshot: Bitmap?,
    textBlocks: List<ScreenTextBlock>,
    imageRegions: List<ImageRegion>,
    qrCodes: List<QrCodeResult>,
    entities: List<SmartEntity>,
    isAnalyzing: Boolean,
    isOverlayTranslating: Boolean,
    overlayTranslations: List<TranslatedBlockOverlay>?,
    showOriginalInTranslateMode: Boolean,
    onTapTextBlock: (ScreenTextBlock) -> Unit,
    onTapImageRegion: (ImageRegion) -> Unit,
    onLassoActionOcr: (Rect) -> Unit,
    onLassoActionTranslate: (Rect) -> Unit,
    onLassoActionSave: (Rect) -> Unit,
    onLassoActionVisualSearch: (Rect) -> Unit,
    onLassoActionQr: (Rect) -> Unit,
    onEntityClick: (SmartEntity) -> Unit,
    onOpenFullBigBang: () -> Unit,
    onToggleOverlayTranslate: () -> Unit,
    onToggleShowOriginalInTranslate: () -> Unit,
    onSwapOverlayTranslateLang: () -> Unit,
    onOpenImageExtractMode: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val imageBitmap = remember(screenshot) {
        screenshot?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    // Freeform drag-to-select lasso rectangle in image coordinates
    var activeLassoDisplayStart by remember { mutableStateOf<Offset?>(null) }
    var activeLassoDisplayEnd by remember { mutableStateOf<Offset?>(null) }
    var finalizedLassoImageRect by remember { mutableStateOf<Rect?>(null) }
    var finalizedLassoDisplayCenter by remember { mutableStateOf<Offset?>(null) }

    val isTranslateOverlayActive = overlayTranslations != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (imageBitmap != null && screenshot != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val imgW = screenshot.width.toFloat().coerceAtLeast(1f)
                val imgH = screenshot.height.toFloat().coerceAtLeast(1f)

                val scale = minOf(containerW / imgW, containerH / imgH)
                val dispW = imgW * scale
                val dispH = imgH * scale
                val offX = (containerW - dispW) / 2f
                val offY = (containerH - dispH) / 2f

                fun toImagePoint(displayOffset: Offset): Pair<Int, Int> {
                    val ix = ((displayOffset.x - offX) / scale).roundToInt().coerceIn(0, screenshot.width)
                    val iy = ((displayOffset.y - offY) / scale).roundToInt().coerceIn(0, screenshot.height)
                    return ix to iy
                }

                // 1. Frozen original screen
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "冻结屏幕",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                // 2. Subtle gesture layer: tap empty space or freeform drag-to-lasso any region!
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = if (isTranslateOverlayActive) 0.16f else 0.14f
                            )
                        )
                        .pointerInput(screenshot.width, screenshot.height, textBlocks, imageRegions, qrCodes, isTranslateOverlayActive) {
                            detectTapGestures(
                                onTap = { tapPos ->
                                    if (finalizedLassoImageRect != null) {
                                        finalizedLassoImageRect = null
                                        finalizedLassoDisplayCenter = null
                                        return@detectTapGestures
                                    }
                                    if (isTranslateOverlayActive) return@detectTapGestures

                                    val (ix, iy) = toImagePoint(tapPos)

                                    // Priority 1: QR code hit
                                    val hitQr = qrCodes.firstOrNull { qr ->
                                        qr.bounds?.contains(ix, iy) == true
                                    }
                                    if (hitQr != null) {
                                        if (hitQr.rawValue.startsWith("http", ignoreCase = true)) {
                                            PortalActions.openUrl(context, hitQr.rawValue)
                                        } else {
                                            PortalActions.copyText(context, hitQr.rawValue, "已复制二维码内容")
                                        }
                                        return@detectTapGestures
                                    }

                                    // Priority 2: Text block hit (prefer smallest enclosing block for precision)
                                    val hitText = textBlocks
                                        .filter { b ->
                                            val pad = 16
                                            ix in (b.bounds.left - pad)..(b.bounds.right + pad) &&
                                                iy in (b.bounds.top - pad)..(b.bounds.bottom + pad)
                                        }
                                        .minByOrNull { it.bounds.width().toLong() * it.bounds.height().toLong() }

                                    if (hitText != null) {
                                        onTapTextBlock(hitText)
                                        return@detectTapGestures
                                    }

                                    // Priority 3: Detected image region hit
                                    val hitImg = imageRegions
                                        .filter { it.bounds.contains(ix, iy) }
                                        .minByOrNull { it.bounds.width().toLong() * it.bounds.height().toLong() }

                                    if (hitImg != null) {
                                        onTapImageRegion(hitImg)
                                        return@detectTapGestures
                                    }

                                    // Empty area tap -> gentle hint or dismiss if double tapped; keep safe single-tap dismiss
                                    onDismiss()
                                }
                            )
                        }
                        .pointerInput(screenshot.width, screenshot.height, isTranslateOverlayActive) {
                            if (isTranslateOverlayActive) return@pointerInput
                            detectDragGestures(
                                onDragStart = { start ->
                                    finalizedLassoImageRect = null
                                    finalizedLassoDisplayCenter = null
                                    activeLassoDisplayStart = start
                                    activeLassoDisplayEnd = start
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    activeLassoDisplayEnd = change.position
                                },
                                onDragCancel = {
                                    activeLassoDisplayStart = null
                                    activeLassoDisplayEnd = null
                                },
                                onDragEnd = {
                                    val s = activeLassoDisplayStart
                                    val e = activeLassoDisplayEnd
                                    activeLassoDisplayStart = null
                                    activeLassoDisplayEnd = null
                                    if (s != null && e != null && hypot(e.x - s.x, e.y - s.y) >= 42f) {
                                        val (x1, y1) = toImagePoint(s)
                                        val (x2, y2) = toImagePoint(e)
                                        val rect = Rect(
                                            minOf(x1, x2),
                                            minOf(y1, y2),
                                            maxOf(x1, x2),
                                            maxOf(y1, y2)
                                        )
                                        if (rect.width() >= 36 && rect.height() >= 36) {
                                            finalizedLassoImageRect = rect
                                            finalizedLassoDisplayCenter = Offset(
                                                (s.x + e.x) / 2f,
                                                maxOf(s.y, e.y)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                )

                // 3. Visual indicators on screen (Image frames + Text highlights + Lasso box + Scan Beam)
                val infiniteTransition = rememberInfiniteTransition(label = "scan_beam")
                val scanProgress by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "scan_progress"
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (!isTranslateOverlayActive) {
                        // Subtle Xiaomi-style rounded outlines on detected images (corner brackets)
                        imageRegions.forEach { region ->
                            val l = offX + region.bounds.left * scale
                            val t = offY + region.bounds.top * scale
                            val r = offX + region.bounds.right * scale
                            val b = offY + region.bounds.bottom * scale
                            val corner = minOf(28f, (r - l) * 0.2f, (b - t) * 0.2f)
                            val c = Color(0xCC58B8FF)
                            val sw = 5.5f
                            drawRoundRect(
                                color = Color(0x1458B8FF),
                                topLeft = Offset(l, t),
                                size = Size(r - l, b - t),
                                cornerRadius = CornerRadius(18f, 18f)
                            )
                            drawLine(c, Offset(l, t), Offset(l + corner, t), sw, StrokeCap.Round)
                            drawLine(c, Offset(l, t), Offset(l, t + corner), sw, StrokeCap.Round)
                            drawLine(c, Offset(r - corner, t), Offset(r, t), sw, StrokeCap.Round)
                            drawLine(c, Offset(r, t), Offset(r, t + corner), sw, StrokeCap.Round)
                            drawLine(c, Offset(l, b), Offset(l + corner, b), sw, StrokeCap.Round)
                            drawLine(c, Offset(l, b - corner), Offset(l, b), sw, StrokeCap.Round)
                            drawLine(c, Offset(r - corner, b), Offset(r, b), sw, StrokeCap.Round)
                            drawLine(c, Offset(r, b - corner), Offset(r, b), sw, StrokeCap.Round)
                        }

                        // Subtle translucent highlights on tappable text paragraphs
                        textBlocks.forEach { block ->
                            val l = offX + block.bounds.left * scale - 4f
                            val t = offY + block.bounds.top * scale - 3f
                            val w = (block.bounds.width() * scale + 8f).coerceAtLeast(20f)
                            val h = (block.bounds.height() * scale + 6f).coerceAtLeast(18f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.10f),
                                topLeft = Offset(l, t),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.42f),
                                topLeft = Offset(l, t),
                                size = Size(w, h),
                                cornerRadius = CornerRadius(12f, 12f),
                                style = Stroke(width = 1.6f)
                            )
                        }
                    }

                    // Active or finalized freeform lasso box
                    val lassoRectToDraw = when {
                        activeLassoDisplayStart != null && activeLassoDisplayEnd != null -> {
                            val s = activeLassoDisplayStart!!
                            val e = activeLassoDisplayEnd!!
                            androidx.compose.ui.geometry.Rect(
                                minOf(s.x, e.x),
                                minOf(s.y, e.y),
                                maxOf(s.x, e.x),
                                maxOf(s.y, e.y)
                            )
                        }

                        finalizedLassoImageRect != null -> {
                            val r = finalizedLassoImageRect!!
                            androidx.compose.ui.geometry.Rect(
                                offX + r.left * scale,
                                offY + r.top * scale,
                                offX + r.right * scale,
                                offY + r.bottom * scale
                            )
                        }

                        else -> null
                    }

                    if (lassoRectToDraw != null) {
                        val scrim = Color.Black.copy(alpha = 0.48f)
                        drawRect(scrim, Offset.Zero, Size(size.width, lassoRectToDraw.top.coerceAtLeast(0f)))
                        drawRect(
                            scrim,
                            Offset(0f, lassoRectToDraw.bottom),
                            Size(size.width, (size.height - lassoRectToDraw.bottom).coerceAtLeast(0f))
                        )
                        drawRect(
                            scrim,
                            Offset(0f, lassoRectToDraw.top),
                            Size(lassoRectToDraw.left.coerceAtLeast(0f), lassoRectToDraw.height)
                        )
                        drawRect(
                            scrim,
                            Offset(lassoRectToDraw.right, lassoRectToDraw.top),
                            Size((size.width - lassoRectToDraw.right).coerceAtLeast(0f), lassoRectToDraw.height)
                        )
                        drawRoundRect(
                            color = Color(0xFF3E9BFF),
                            topLeft = lassoRectToDraw.topLeft,
                            size = lassoRectToDraw.size,
                            cornerRadius = CornerRadius(20f, 20f),
                            style = Stroke(width = 5f)
                        )
                    }

                    // Sleek HyperOS-style glowing scan beam while OCR / translation is running
                    if (isAnalyzing || isOverlayTranslating) {
                        val beamY = size.height * scanProgress
                        val beamHeight = 140f
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x553E9BFF),
                                    Color(0x997C4DFF),
                                    Color.Transparent
                                ),
                                startY = beamY - beamHeight,
                                endY = beamY + beamHeight
                            ),
                            topLeft = Offset(0f, (beamY - beamHeight).coerceAtLeast(0f)),
                            size = Size(size.width, beamHeight * 2f)
                        )
                    }
                }

                // 4. Tiny floating "提图" badges at the top-right corner of detected images
                if (!isTranslateOverlayActive && finalizedLassoImageRect == null) {
                    imageRegions.forEach { region ->
                        val badgeX = (offX + region.bounds.right * scale - 76f).coerceIn(12f, containerW - 92f)
                        val badgeY = (offY + region.bounds.top * scale + 10f).coerceIn(12f, containerH - 64f)
                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(badgeX.roundToInt(), badgeY.roundToInt()) }
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onTapImageRegion(region) },
                            color = Color(0xCC161A22),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color(0x8858B8FF))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = "提取图片",
                                    tint = Color(0xFF68B6FF),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "提图",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // QR code floating action badges
                    qrCodes.forEach { qr ->
                        val r = qr.bounds ?: return@forEach
                        val cx = offX + r.centerX() * scale - 46f
                        val cy = offY + r.centerY() * scale - 20f
                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(cx.roundToInt(), cy.roundToInt()) }
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    if (qr.rawValue.startsWith("http", ignoreCase = true)) {
                                        PortalActions.openUrl(context, qr.rawValue)
                                    } else {
                                        PortalActions.copyText(context, qr.rawValue, "已复制二维码内容")
                                    }
                                },
                            color = Color(0xE600A88F),
                            shape = RoundedCornerShape(999.dp),
                            shadowElevation = 6.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "打开二维码",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (qr.rawValue.startsWith("http", true)) "打开码" else "复制码",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // 5. Full-screen In-Place Translation Overlay Cards ("全屏原位覆盖翻译")
                if (overlayTranslations != null && !showOriginalInTranslateMode) {
                    overlayTranslations.forEach { item ->
                        val leftPx = (offX + item.bounds.left * scale - 6f).coerceIn(4f, containerW - 40f)
                        val topPx = (offY + item.bounds.top * scale - 4f).coerceIn(4f, containerH - 36f)
                        val minW = with(density) { (item.bounds.width() * scale + 12f).coerceIn(48f, containerW - leftPx - 8f).toDp() }
                        val minH = with(density) { (item.bounds.height() * scale + 8f).coerceAtLeast(24f).toDp() }
                        val cardBg = Color(item.bgColorArgb)
                        val cardFg = if (item.isDarkBg) Color(0xFFF5F7FB) else Color(0xFF14161A)

                        Surface(
                            modifier = Modifier
                                .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                                .size(width = minW, height = minH)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    PortalActions.copyText(context, item.translatedText, "已复制该句译文")
                                },
                            color = cardBg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            shadowElevation = 2.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = item.translatedText,
                                    color = cardFg,
                                    fontSize = 12.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6. Floating Lasso Action Bubble (appears right when user draws a custom rectangle!)
                val lassoRect = finalizedLassoImageRect
                AnimatedVisibility(
                    visible = lassoRect != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.92f),
                    exit = fadeOut() + scaleOut(targetScale = 0.92f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 86.dp, start = 14.dp, end = 14.dp)
                ) {
                    if (lassoRect != null) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0xF2181C24),
                            border = BorderStroke(1.dp, Color(0x663E9BFF)),
                            shadowElevation = 14.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LassoPillBtn(Icons.Rounded.DocumentScanner, "识字", primary = true) {
                                    finalizedLassoImageRect = null
                                    onLassoActionOcr(lassoRect)
                                }
                                LassoPillBtn(Icons.Rounded.Translate, "翻译") {
                                    finalizedLassoImageRect = null
                                    onLassoActionTranslate(lassoRect)
                                }
                                LassoPillBtn(Icons.Rounded.Download, "存图") {
                                    finalizedLassoImageRect = null
                                    onLassoActionSave(lassoRect)
                                }
                                LassoPillBtn(Icons.Rounded.ImageSearch, "搜同款") {
                                    finalizedLassoImageRect = null
                                    onLassoActionVisualSearch(lassoRect)
                                }
                                LassoPillBtn(Icons.Rounded.QrCodeScanner, "扫码") {
                                    finalizedLassoImageRect = null
                                    onLassoActionQr(lassoRect)
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "取消框选",
                                    tint = Color(0xFFAEB6C5),
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .clickable { finalizedLassoImageRect = null }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top subtle floating guide pill (non-intrusive, disappears once you act)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color(0xCC161A22),
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isAnalyzing || isOverlayTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF58B8FF),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = when {
                            isOverlayTranslating -> "正在全屏原位翻译…"
                            isTranslateOverlayActive -> if (showOriginalInTranslateMode) "原文对照中 · 点击译文可复制" else "全屏翻译已覆盖 · 点译文复制"
                            isAnalyzing -> "正在离线识屏，可直接点选文字或画框…"
                            else -> "点文字炸词 · 点图片保存 · 划动自由圈选"
                        },
                        color = Color(0xFFEAF0FA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (isTranslateOverlayActive) {
                Surface(
                    color = Color(0xD9161A22),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onToggleShowOriginalInTranslate)
                ) {
                    Text(
                        text = if (showOriginalInTranslateMode) "看译文" else "看原文",
                        color = Color(0xFF68B6FF),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    color = Color(0xD9161A22),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onSwapOverlayTranslateLang)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "切换译文方向",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .size(16.dp)
                    )
                }
            }
        }

        // Bottom Area: Compact Smart Entity Pills + Sleek Xiaomi Capsule Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact floating Smart Entity Pills (only if detected & no active lasso)
            AnimatedVisibility(
                visible = entities.isNotEmpty() && finalizedLassoImageRect == null && !isTranslateOverlayActive,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(entities.take(6), key = { it.id }) { entity ->
                        Surface(
                            color = Color(0xDB181D27),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onEntityClick(entity) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = entity.type.badge,
                                    color = Color(0xFF68B6FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = entity.title.take(18),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Sleek Xiaomi HyperOS floating bottom capsule bar
            Surface(
                color = Color(0xEB181C24),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                shadowElevation = 16.dp,
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CapsuleDockBtn(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "全屏炸词",
                        selected = false,
                        onClick = onOpenFullBigBang
                    )
                    CapsuleDockBtn(
                        icon = Icons.Rounded.Translate,
                        label = if (isTranslateOverlayActive) "退出翻译" else "全屏翻译",
                        selected = isTranslateOverlayActive,
                        onClick = {
                            if (textBlocks.isEmpty() && !isTranslateOverlayActive) {
                                Toast.makeText(context, "画面暂未识别到可翻译文字", Toast.LENGTH_SHORT).show()
                            } else {
                                onToggleOverlayTranslate()
                            }
                        }
                    )
                    CapsuleDockBtn(
                        icon = Icons.Rounded.Crop,
                        label = "提图框选",
                        selected = false,
                        onClick = onOpenImageExtractMode
                    )

                    Spacer(modifier = Modifier.width(2.dp))
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭星门",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CapsuleDockBtn(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun LassoPillBtn(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (primary) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(17.dp))
        Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}
