package com.galaxyportal.app.ui.overlay

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.ScreenTextBlock
import kotlin.math.roundToInt

/**
 * Interactive frozen-screen overlay: lets users tap directly on any detected text paragraph
 * or QR code right on the captured screen (like Xiaomi Portal / Live Text / Circle to Search).
 */
@Composable
fun ScreenTapPicker(
    screenshot: Bitmap?,
    blocks: List<ScreenTextBlock>,
    qrCodes: List<QrCodeResult>,
    isAnalyzing: Boolean,
    onSendToBigBang: (String, String) -> Unit,
    onCopy: (String) -> Unit,
    onTranslate: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var selectedIds by remember(blocks) { mutableStateOf<List<String>>(emptyList()) }

    val selectedText = remember(selectedIds, blocks) {
        val lookup = blocks.associateBy { it.id }
        selectedIds.mapNotNull { lookup[it]?.text }.joinToString("\n").trim()
    }

    val imageBitmap = remember(screenshot) {
        screenshot?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.88f))
    ) {
        if (imageBitmap != null && screenshot != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val imgW = screenshot.width.toFloat().coerceAtLeast(1f)
                val imgH = screenshot.height.toFloat().coerceAtLeast(1f)

                val scale = minOf(containerW / imgW, containerH / imgH)
                val displayW = imgW * scale
                val displayH = imgH * scale
                val offsetX = (containerW - displayW) / 2f
                val offsetY = (containerH - displayH) / 2f

                Image(
                    bitmap = imageBitmap,
                    contentDescription = "已冻结屏幕",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )

                // Slight veil so text boxes pop clearly
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f))
                )

                // Draw tappable text block boxes
                blocks.forEach { block ->
                    val leftPx = offsetX + block.bounds.left * scale
                    val topPx = offsetY + block.bounds.top * scale
                    val widthPx = (block.bounds.width() * scale).coerceAtLeast(24f)
                    val heightPx = (block.bounds.height() * scale).coerceAtLeast(22f)
                    val isSelected = block.id in selectedIds

                    val widthDp = with(density) { widthPx.toDp() }
                    val heightDp = with(density) { heightPx.toDp() }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(widthDp, heightDp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.36f)
                                } else {
                                    Color.White.copy(alpha = 0.14f)
                                }
                            )
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.White.copy(alpha = 0.62f)
                                },
                                shape = RoundedCornerShape(7.dp)
                            )
                            .clickable {
                                selectedIds = if (isSelected) {
                                    selectedIds - block.id
                                } else {
                                    selectedIds + block.id
                                }
                            }
                    )
                }

                // Highlight detected QR codes on screen
                qrCodes.forEach { qr ->
                    val rect = qr.bounds ?: return@forEach
                    val leftPx = offsetX + rect.left * scale
                    val topPx = offsetY + rect.top * scale
                    val widthDp = with(density) { (rect.width() * scale).coerceAtLeast(48f).toDp() }
                    val heightDp = with(density) { (rect.height() * scale).coerceAtLeast(48f).toDp() }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                            .size(widthDp, heightDp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF00A88F).copy(alpha = 0.25f))
                            .border(2.5.dp, Color(0xFF2BD1B5), RoundedCornerShape(12.dp))
                            .clickable {
                                if (qr.rawValue.startsWith("http", ignoreCase = true)) {
                                    PortalActions.openUrl(context, qr.rawValue)
                                } else {
                                    PortalActions.copyText(context, qr.rawValue, "已复制二维码内容")
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = "打开二维码",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        // Bottom One UI floating action bar
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xE61A1D24),
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isAnalyzing && blocks.isEmpty() -> "正在识别画面文字区域…"
                            selectedIds.isEmpty() -> "点击画面任意文字框精准选取（共 ${blocks.size} 处）"
                            else -> "已选中 ${selectedIds.size} 处文字（${selectedText.length} 字）"
                        },
                        color = Color(0xFFE5EAF3),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (selectedIds.isNotEmpty()) {
                        Text(
                            text = "清空",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedIds = emptyList() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScreenTapActionPill(
                        icon = Icons.Rounded.AutoAwesome,
                        label = "去炸词",
                        primary = true,
                        enabled = selectedText.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = { onSendToBigBang(selectedText, "画面点选(${selectedIds.size}处)") }
                    )
                    ScreenTapActionPill(
                        icon = Icons.Rounded.ContentCopy,
                        label = "复制",
                        enabled = selectedText.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = { onCopy(selectedText) }
                    )
                    ScreenTapActionPill(
                        icon = Icons.Rounded.Translate,
                        label = "翻译",
                        enabled = selectedText.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        onClick = { onTranslate(selectedText) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenTapActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    primary: Boolean = false,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> Color(0xFF2B2F3A).copy(alpha = 0.55f)
        primary -> MaterialTheme.colorScheme.primary
        else -> Color(0xFF2F3542)
    }
    val fg = if (enabled) Color.White else Color(0xFF7B8394)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(text = label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
