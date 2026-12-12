package com.galaxyportal.app.ui.overlay

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.ImageRepository
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.core.ScreenAnalyzer
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.QrCodeResult
import kotlinx.coroutines.launch

/**
 * Xiaomi Portal-style floating image extraction card: pops up immediately when the user
 * taps any detected picture directly on the frozen screen.
 */
@Composable
fun ImagePreviewPopup(
    screenshot: Bitmap,
    region: ImageRegion,
    onExtractedOcrText: (String) -> Unit,
    onQrCodesFound: (List<QrCodeResult>) -> Unit,
    onRefineCrop: (ImageRegion) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val croppedBitmap = remember(screenshot, region.bounds) {
        ImageRepository.cropBitmap(screenshot, region.bounds)
    }
    val previewImage = remember(croppedBitmap) {
        croppedBitmap?.asImageBitmap()
    }

    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp,
            shadowElevation = 22.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "已提取图片",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (croppedBitmap != null) {
                            Text(
                                text = "${croppedBitmap.width} × ${croppedBitmap.height} px",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onRefineCrop(region) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Crop,
                                    contentDescription = "微调裁剪",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "微调边框",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "关闭",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }

                if (previewImage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp, max = 340.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF10131A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = previewImage,
                            contentDescription = "提取的图片预览",
                            modifier = Modifier.fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                if (isBusy) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(busyLabel, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (croppedBitmap != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PopupImgAction(Icons.Rounded.Download, "保存原图", primary = true) {
                            isBusy = true
                            busyLabel = "正在保存到相册…"
                            scope.launch {
                                val res = ImageRepository.saveToGallery(context, croppedBitmap)
                                isBusy = false
                                res.onSuccess {
                                    Toast.makeText(context, "已保存到相册 Pictures/GalaxyPortal", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        PopupImgAction(Icons.Rounded.DocumentScanner, "图内识字") {
                            isBusy = true
                            busyLabel = "正在离线 OCR 识别…"
                            scope.launch {
                                val text = ScreenAnalyzer.recognizePlainText(croppedBitmap)
                                isBusy = false
                                if (text.isBlank()) {
                                    Toast.makeText(context, "图片中未识别到文字", Toast.LENGTH_SHORT).show()
                                } else {
                                    onExtractedOcrText(text)
                                }
                            }
                        }

                        PopupImgAction(Icons.Rounded.QrCodeScanner, "扫二维码") {
                            isBusy = true
                            busyLabel = "正在扫描二维码…"
                            scope.launch {
                                val qrs = ScreenAnalyzer.scanBarcodes(croppedBitmap)
                                isBusy = false
                                if (qrs.isEmpty()) {
                                    Toast.makeText(context, "未识别到二维码", Toast.LENGTH_SHORT).show()
                                } else {
                                    onQrCodesFound(qrs)
                                    val first = qrs.first().rawValue
                                    if (first.startsWith("http", ignoreCase = true)) {
                                        PortalActions.openUrl(context, first)
                                    } else {
                                        PortalActions.copyText(context, first, "已复制二维码：$first")
                                    }
                                }
                            }
                        }

                        PopupImgAction(Icons.Rounded.ImageSearch, "搜同款") {
                            isBusy = true
                            busyLabel = "正在准备搜同款…"
                            scope.launch {
                                val res = ImageRepository.createShareUri(context, croppedBitmap)
                                isBusy = false
                                res.onSuccess { PortalActions.openVisualSearchChooser(context, it) }
                            }
                        }

                        PopupImgAction(Icons.Rounded.Share, "分享") {
                            isBusy = true
                            busyLabel = "正在导出分享…"
                            scope.launch {
                                val res = ImageRepository.createShareUri(context, croppedBitmap)
                                isBusy = false
                                res.onSuccess { PortalActions.shareImage(context, it) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupImgAction(
    icon: ImageVector,
    label: String,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (primary) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (primary) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
