package com.galaxyportal.app.ui.overlay

import android.graphics.Bitmap
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.ImageRepository
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.core.ScreenAnalyzer
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.QrCodeResult
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CropDragHandle {
    NONE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE, NEW_BOX
}

/**
 * Xiaomi Portal-inspired image extraction & freeform crop screen:
 * - Auto-detected page images strip (1-tap snap crop to any picture on screen!)
 * - Freeform draggable/resizable Samsung One UI crop frame
 * - Save to Gallery, Crop OCR, Crop QR scan, Visual Search (搜同款), Share Image
 */
@Composable
fun ImageExtractView(
    screenshot: Bitmap?,
    detectedRegions: List<ImageRegion>,
    initialSelectedRegion: ImageRegion? = null,
    onExtractedOcrText: (String) -> Unit,
    onQrCodesFound: (List<QrCodeResult>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Normalized crop box in image coordinates [0f..1f]
    val targetInitial = initialSelectedRegion ?: detectedRegions.firstOrNull()
    val initialRect = remember(screenshot, targetInitial) {
        if (screenshot != null && targetInitial != null && screenshot.width > 0 && screenshot.height > 0) {
            NormalizedRect(
                left = (targetInitial.bounds.left.toFloat() / screenshot.width).coerceIn(0f, 0.9f),
                top = (targetInitial.bounds.top.toFloat() / screenshot.height).coerceIn(0f, 0.9f),
                right = (targetInitial.bounds.right.toFloat() / screenshot.width).coerceIn(0.1f, 1f),
                bottom = (targetInitial.bounds.bottom.toFloat() / screenshot.height).coerceIn(0.1f, 1f)
            )
        } else {
            NormalizedRect(0.10f, 0.18f, 0.90f, 0.68f)
        }
    }

    var cropRect by remember(screenshot, targetInitial) { mutableStateOf(initialRect) }
    var selectedRegionId by remember(screenshot, targetInitial) { mutableStateOf(targetInitial?.id) }
    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }
    var scannedQrBanner by remember { mutableStateOf<QrCodeResult?>(null) }

    val imageBitmap = remember(screenshot) {
        screenshot?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    // Pre-generate crisp thumbnails for auto-detected page images
    val regionThumbnails = remember(screenshot, detectedRegions) {
        if (screenshot == null || screenshot.isRecycled) emptyList()
        else detectedRegions.mapNotNull { region ->
            val cropped = ImageRepository.cropBitmap(screenshot, region.bounds) ?: return@mapNotNull null
            region to cropped.asImageBitmap()
        }
    }

    fun buildCroppedBitmap(): Bitmap? {
        val src = screenshot ?: return null
        val rect = Rect(
            (cropRect.left * src.width).roundToInt(),
            (cropRect.top * src.height).roundToInt(),
            (cropRect.right * src.width).roundToInt(),
            (cropRect.bottom * src.height).roundToInt()
        )
        return ImageRepository.cropBitmap(src, rect)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (imageBitmap != null && screenshot != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = if (regionThumbnails.isNotEmpty()) 172.dp else 108.dp, top = 66.dp)
            ) {
                val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val imgW = screenshot.width.toFloat().coerceAtLeast(1f)
                val imgH = screenshot.height.toFloat().coerceAtLeast(1f)

                val scale = minOf(boxW / imgW, boxH / imgH)
                val dispW = imgW * scale
                val dispH = imgH * scale
                val offX = (boxW - dispW) / 2f
                val offY = (boxH - dispH) / 2f

                var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }
                var newBoxAnchor by remember { mutableStateOf(Offset.Zero) }

                Image(
                    bitmap = imageBitmap,
                    contentDescription = "框选提图画面",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(dispW, dispH, offX, offY) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    selectedRegionId = null
                                    val l = offX + cropRect.left * dispW
                                    val t = offY + cropRect.top * dispH
                                    val r = offX + cropRect.right * dispW
                                    val b = offY + cropRect.bottom * dispH
                                    val hitRadius = 64f

                                    activeHandle = when {
                                        hypot(start.x - l, start.y - t) <= hitRadius -> CropDragHandle.TOP_LEFT
                                        hypot(start.x - r, start.y - t) <= hitRadius -> CropDragHandle.TOP_RIGHT
                                        hypot(start.x - l, start.y - b) <= hitRadius -> CropDragHandle.BOTTOM_LEFT
                                        hypot(start.x - r, start.y - b) <= hitRadius -> CropDragHandle.BOTTOM_RIGHT
                                        start.x in l..r && start.y in t..b -> CropDragHandle.MOVE
                                        else -> {
                                            newBoxAnchor = start
                                            CropDragHandle.NEW_BOX
                                        }
                                    }
                                },
                                onDragEnd = { activeHandle = CropDragHandle.NONE },
                                onDragCancel = { activeHandle = CropDragHandle.NONE },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x / dispW
                                    val dy = dragAmount.y / dispH
                                    val minSize = 0.08f

                                    cropRect = when (activeHandle) {
                                        CropDragHandle.TOP_LEFT -> cropRect.copy(
                                            left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minSize),
                                            top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - minSize)
                                        )

                                        CropDragHandle.TOP_RIGHT -> cropRect.copy(
                                            right = (cropRect.right + dx).coerceIn(cropRect.left + minSize, 1f),
                                            top = (cropRect.top + dy).coerceIn(0f, cropRect.bottom - minSize)
                                        )

                                        CropDragHandle.BOTTOM_LEFT -> cropRect.copy(
                                            left = (cropRect.left + dx).coerceIn(0f, cropRect.right - minSize),
                                            bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minSize, 1f)
                                        )

                                        CropDragHandle.BOTTOM_RIGHT -> cropRect.copy(
                                            right = (cropRect.right + dx).coerceIn(cropRect.left + minSize, 1f),
                                            bottom = (cropRect.bottom + dy).coerceIn(cropRect.top + minSize, 1f)
                                        )

                                        CropDragHandle.MOVE -> {
                                            val w = cropRect.right - cropRect.left
                                            val h = cropRect.bottom - cropRect.top
                                            val newL = (cropRect.left + dx).coerceIn(0f, 1f - w)
                                            val newT = (cropRect.top + dy).coerceIn(0f, 1f - h)
                                            NormalizedRect(newL, newT, newL + w, newT + h)
                                        }

                                        CropDragHandle.NEW_BOX -> {
                                            val ax = ((newBoxAnchor.x - offX) / dispW).coerceIn(0f, 1f)
                                            val ay = ((newBoxAnchor.y - offY) / dispH).coerceIn(0f, 1f)
                                            val cx = ((change.position.x - offX) / dispW).coerceIn(0f, 1f)
                                            val cy = ((change.position.y - offY) / dispH).coerceIn(0f, 1f)
                                            val nl = minOf(ax, cx)
                                            val nr = maxOf(ax, cx).coerceAtLeast((nl + minSize).coerceAtMost(1f))
                                            val nt = minOf(ay, cy)
                                            val nb = maxOf(ay, cy).coerceAtLeast((nt + minSize).coerceAtMost(1f))
                                            NormalizedRect(nl, nt, nr, nb)
                                        }

                                        CropDragHandle.NONE -> cropRect
                                    }
                                }
                            )
                        }
                ) {
                    val l = offX + cropRect.left * dispW
                    val t = offY + cropRect.top * dispH
                    val r = offX + cropRect.right * dispW
                    val b = offY + cropRect.bottom * dispH
                    val scrim = Color.Black.copy(alpha = 0.56f)

                    // Dimmed areas outside the crop box
                    drawRect(scrim, Offset(0f, 0f), Size(size.width, t.coerceAtLeast(0f)))
                    drawRect(scrim, Offset(0f, b), Size(size.width, (size.height - b).coerceAtLeast(0f)))
                    drawRect(scrim, Offset(0f, t), Size(l.coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
                    drawRect(scrim, Offset(r, t), Size((size.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

                    // Subtle rule-of-thirds guide lines
                    val thirdW = (r - l) / 3f
                    val thirdH = (b - t) / 3f
                    val guideColor = Color.White.copy(alpha = 0.25f)
                    for (i in 1..2) {
                        drawLine(guideColor, Offset(l + thirdW * i, t), Offset(l + thirdW * i, b), strokeWidth = 1.5f)
                        drawLine(guideColor, Offset(l, t + thirdH * i), Offset(r, t + thirdH * i), strokeWidth = 1.5f)
                    }

                    // Crisp frame outline
                    drawRect(
                        color = Color.White.copy(alpha = 0.88f),
                        topLeft = Offset(l, t),
                        size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                        style = Stroke(width = 3f)
                    )

                    // Signature One UI glowing corner brackets
                    val cornerLen = minOf(44f, (r - l) * 0.35f, (b - t) * 0.35f)
                    val cornerColor = Color(0xFF3E9BFF)
                    val strokeW = 10f
                    // Top-Left
                    drawLine(cornerColor, Offset(l, t), Offset(l + cornerLen, t), strokeW, StrokeCap.Round)
                    drawLine(cornerColor, Offset(l, t), Offset(l, t + cornerLen), strokeW, StrokeCap.Round)
                    // Top-Right
                    drawLine(cornerColor, Offset(r - cornerLen, t), Offset(r, t), strokeW, StrokeCap.Round)
                    drawLine(cornerColor, Offset(r, t), Offset(r, t + cornerLen), strokeW, StrokeCap.Round)
                    // Bottom-Left
                    drawLine(cornerColor, Offset(l, b), Offset(l + cornerLen, b), strokeW, StrokeCap.Round)
                    drawLine(cornerColor, Offset(l, b - cornerLen), Offset(l, b), strokeW, StrokeCap.Round)
                    // Bottom-Right
                    drawLine(cornerColor, Offset(r - cornerLen, b), Offset(r, b), strokeW, StrokeCap.Round)
                    drawLine(cornerColor, Offset(r, b - cornerLen), Offset(r, b), strokeW, StrokeCap.Round)
                }
            }
        }

        // Bottom controls container (QR Banner + Auto-Detected Image Strip + Action Dock)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Instant QR Result Banner
            AnimatedVisibility(visible = scannedQrBanner != null) {
                val qr = scannedQrBanner
                if (qr != null) {
                    val isUrl = qr.rawValue.startsWith("http", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xF01C2636),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF3E9BFF))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "识别到${qr.formatLabel}",
                                    color = Color(0xFF68B6FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = qr.displayValue,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (isUrl) PortalActions.openUrl(context, qr.rawValue)
                                        else PortalActions.copyText(context, qr.rawValue, "已复制二维码内容")
                                    }
                            ) {
                                Text(
                                    text = if (isUrl) "打开" else "复制",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Auto-detected Page Image Thumbnails Strip ("提图")
            if (regionThumbnails.isNotEmpty() && screenshot != null) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xCC181B22)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .size(width = 52.dp, height = 52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selectedRegionId == "FULL") MaterialTheme.colorScheme.primary
                                            else Color(0xFF2B303C)
                                        )
                                        .clickable {
                                            selectedRegionId = "FULL"
                                            cropRect = NormalizedRect(0f, 0f, 1f, 1f)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = Icons.Rounded.CropFree,
                                            contentDescription = "全屏",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text("全屏", color = Color.White, fontSize = 10.sp)
                                    }
                                }
                            }

                            items(regionThumbnails, key = { it.first.id }) { (region, thumb) ->
                                val isSelected = selectedRegionId == region.id
                                Image(
                                    bitmap = thumb,
                                    contentDescription = region.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) Color(0xFF3E9BFF) else Color.White.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            selectedRegionId = region.id
                                            cropRect = NormalizedRect(
                                                left = (region.bounds.left.toFloat() / screenshot.width).coerceIn(0f, 0.92f),
                                                top = (region.bounds.top.toFloat() / screenshot.height).coerceIn(0f, 0.92f),
                                                right = (region.bounds.right.toFloat() / screenshot.width).coerceIn(0.08f, 1f),
                                                bottom = (region.bounds.bottom.toFloat() / screenshot.height).coerceIn(0.08f, 1f)
                                            )
                                        }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom 5-Action One UI Image Toolbar
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xEB1A1D24),
                shadowElevation = 14.dp
            ) {
                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(busyLabel, color = Color.White, fontSize = 13.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ImageToolButton(
                            icon = Icons.Rounded.Download,
                            label = "存相册",
                            accent = true,
                            onClick = {
                                val cropped = buildCroppedBitmap() ?: return@ImageToolButton
                                isBusy = true
                                busyLabel = "正在保存图片到相册…"
                                scope.launch {
                                    val res = ImageRepository.saveToGallery(context, cropped)
                                    isBusy = false
                                    res.onSuccess {
                                        Toast.makeText(context, "已保存到相册 Pictures/GalaxyPortal", Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )

                        ImageToolButton(
                            icon = Icons.Rounded.DocumentScanner,
                            label = "图内取字",
                            onClick = {
                                val cropped = buildCroppedBitmap() ?: return@ImageToolButton
                                isBusy = true
                                busyLabel = "正在离线 OCR 识别框选区域…"
                                scope.launch {
                                    val text = ScreenAnalyzer.recognizePlainText(cropped)
                                    isBusy = false
                                    if (text.isBlank()) {
                                        Toast.makeText(context, "框选区域内未识别到文字", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onExtractedOcrText(text)
                                    }
                                }
                            }
                        )

                        ImageToolButton(
                            icon = Icons.Rounded.QrCodeScanner,
                            label = "扫二维码",
                            onClick = {
                                val cropped = buildCroppedBitmap() ?: return@ImageToolButton
                                isBusy = true
                                busyLabel = "正在扫描图中二维码…"
                                scope.launch {
                                    val qrs = ScreenAnalyzer.scanBarcodes(cropped)
                                    isBusy = false
                                    if (qrs.isEmpty()) {
                                        Toast.makeText(context, "框选区域未发现二维码或条码", Toast.LENGTH_SHORT).show()
                                    } else {
                                        scannedQrBanner = qrs.first()
                                        onQrCodesFound(qrs)
                                    }
                                }
                            }
                        )

                        ImageToolButton(
                            icon = Icons.Rounded.ImageSearch,
                            label = "搜同款",
                            onClick = {
                                val cropped = buildCroppedBitmap() ?: return@ImageToolButton
                                isBusy = true
                                busyLabel = "正在准备识图搜同款…"
                                scope.launch {
                                    val res = ImageRepository.createShareUri(context, cropped)
                                    isBusy = false
                                    res.onSuccess { uri ->
                                        PortalActions.openVisualSearchChooser(context, uri)
                                    }.onFailure {
                                        Toast.makeText(context, "识图准备失败：${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )

                        ImageToolButton(
                            icon = Icons.Rounded.Share,
                            label = "分享",
                            onClick = {
                                val cropped = buildCroppedBitmap() ?: return@ImageToolButton
                                isBusy = true
                                busyLabel = "正在导出图片…"
                                scope.launch {
                                    val res = ImageRepository.createShareUri(context, cropped)
                                    isBusy = false
                                    res.onSuccess { uri ->
                                        PortalActions.shareImage(context, uri)
                                    }.onFailure {
                                        Toast.makeText(context, "分享失败：${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

private data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

@Composable
private fun ImageToolButton(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (accent) MaterialTheme.colorScheme.primary else Color(0xFF2D3340)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            color = Color(0xFFE6EBF5),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
