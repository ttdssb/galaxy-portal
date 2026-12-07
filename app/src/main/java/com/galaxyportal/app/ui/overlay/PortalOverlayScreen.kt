package com.galaxyportal.app.ui.overlay

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.EntityExtractor
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.core.ScreenAnalyzer
import com.galaxyportal.app.core.TranslationClient
import com.galaxyportal.app.data.PortalPrefs
import com.galaxyportal.app.data.PortalSnapshot
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.SegmentMode
import com.galaxyportal.app.data.TextSource
import com.galaxyportal.app.data.TranslationResult
import kotlinx.coroutines.launch

enum class PortalMode(val label: String, val icon: ImageVector) {
    BIG_BANG("炸词取字", Icons.Rounded.AutoAwesome),
    SCREEN_TAP("画面点选", Icons.Rounded.TouchApp),
    IMAGE_EXTRACT("提图识图", Icons.Rounded.Crop)
}

@Composable
fun PortalOverlayScreen(
    snapshot: PortalSnapshot,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by PortalPrefs.config.collectAsState()

    var currentMode by remember(snapshot.id) { mutableStateOf(PortalMode.BIG_BANG) }
    var isAnalyzing by remember(snapshot.id) { mutableStateOf(snapshot.screenshot != null) }
    var ocrBlocks by remember(snapshot.id) { mutableStateOf<List<ScreenTextBlock>>(emptyList()) }
    var mergedBlocks by remember(snapshot.id) { mutableStateOf(snapshot.accessibilityBlocks) }
    var qrCodes by remember(snapshot.id) { mutableStateOf<List<QrCodeResult>>(emptyList()) }

    var textSource by remember(snapshot.id) { mutableStateOf(TextSource.MERGED) }
    var segmentMode by remember(snapshot.id) { mutableStateOf(config.defaultSegmentMode) }
    var scopedTextOverride by remember(snapshot.id) { mutableStateOf<String?>(null) }
    var scopedSourceLabel by remember(snapshot.id) { mutableStateOf<String?>(null) }

    // Shared translation state
    var isTranslating by remember(snapshot.id) { mutableStateOf(false) }
    var translationResult by remember(snapshot.id) { mutableStateOf<TranslationResult?>(null) }
    var translationError by remember(snapshot.id) { mutableStateOf<String?>(null) }
    var translateTargetOverride by remember(snapshot.id) { mutableStateOf<String?>(null) }

    BackHandler { onDismiss() }

    LaunchedEffect(snapshot.id) {
        if (snapshot.screenshot != null) {
            isAnalyzing = true
            val result = ScreenAnalyzer.analyzeScreen(
                screenshot = snapshot.screenshot,
                accessibilityBlocks = snapshot.accessibilityBlocks,
                scanQr = config.autoScanQrCode
            )
            ocrBlocks = result.ocrBlocks
            mergedBlocks = result.mergedBlocks
            qrCodes = result.qrCodes
            isAnalyzing = false
        } else {
            mergedBlocks = snapshot.accessibilityBlocks
            isAnalyzing = false
        }
    }

    val activeSourceBlocks = remember(textSource, mergedBlocks, ocrBlocks, snapshot.accessibilityBlocks) {
        when (textSource) {
            TextSource.MERGED -> mergedBlocks
            TextSource.OCR -> ocrBlocks
            TextSource.ACCESSIBILITY -> snapshot.accessibilityBlocks
        }
    }

    val effectiveText = remember(scopedTextOverride, activeSourceBlocks) {
        scopedTextOverride ?: activeSourceBlocks.joinToString("\n") { it.text }.trim()
    }

    val entities = remember(effectiveText, qrCodes) {
        EntityExtractor.extract(
            text = effectiveText,
            qrCodes = qrCodes
        )
    }

    fun requestTranslation(text: String, targetLang: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            Toast.makeText(context, "没有可翻译的内容", Toast.LENGTH_SHORT).show()
            return
        }
        translateTargetOverride = targetLang
        isTranslating = true
        translationError = null
        scope.launch {
            val res = TranslationClient.translate(trimmed, targetLang)
            isTranslating = false
            res.onSuccess {
                translationResult = it
                translationError = null
            }.onFailure { err ->
                translationError = err.message ?: "翻译失败"
            }
        }
    }

    val screenshotImageBitmap = remember(snapshot.id) {
        snapshot.screenshot?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Frozen captured screen backdrop
        if (screenshotImageBitmap != null) {
            Image(
                bitmap = screenshotImageBitmap,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0D1422), Color(0xFF070A12))
                        )
                    )
            )
        }

        // Ambient scrim in BIG_BANG mode; tap top dimmed area to dismiss quickly
        if (currentMode == PortalMode.BIG_BANG) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.44f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Main active mode content
        AnimatedContent(
            targetState = currentMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "portal_mode_content",
            modifier = Modifier.fillMaxSize()
        ) { mode ->
            when (mode) {
                PortalMode.BIG_BANG -> {
                    BigBangSheet(
                        rawText = effectiveText,
                        entities = entities,
                        isAnalyzing = isAnalyzing,
                        segmentMode = segmentMode,
                        textSource = textSource,
                        hasOcrBlocks = ocrBlocks.isNotEmpty(),
                        hasAccessibilityBlocks = snapshot.accessibilityBlocks.isNotEmpty(),
                        scopedSourceLabel = scopedSourceLabel,
                        defaultSearchEngine = config.defaultSearchEngine,
                        hapticEnabled = config.hapticFeedback,
                        isTranslating = isTranslating,
                        translationResult = translationResult,
                        translationError = translationError,
                        onSegmentModeToggle = {
                            segmentMode = if (segmentMode == SegmentMode.SMART_WORD) {
                                SegmentMode.SINGLE_CHAR
                            } else {
                                SegmentMode.SMART_WORD
                            }
                        },
                        onTextSourceChange = { newSource ->
                            scopedTextOverride = null
                            scopedSourceLabel = null
                            textSource = newSource
                        },
                        onClearScope = {
                            scopedTextOverride = null
                            scopedSourceLabel = null
                        },
                        onTranslate = { text, targetOverride ->
                            requestTranslation(text, targetOverride)
                        },
                        onDismissTranslation = {
                            translationResult = null
                            translationError = null
                        },
                        onEntityClick = { entity ->
                            PortalActions.executeEntity(
                                context = context,
                                entity = entity,
                                onTranslateRequest = { phrase -> requestTranslation(phrase) }
                            )
                        },
                        onCopyAndOptionallyClose = { text ->
                            PortalActions.copyText(context, text)
                        },
                        onSearch = { text, engine ->
                            PortalActions.searchText(context, text, engine)
                            onDismiss()
                        },
                        onShare = { text ->
                            PortalActions.shareText(context, text)
                        }
                    )
                }

                PortalMode.SCREEN_TAP -> {
                    ScreenTapPicker(
                        screenshot = snapshot.screenshot,
                        blocks = activeSourceBlocks,
                        qrCodes = qrCodes,
                        isAnalyzing = isAnalyzing,
                        onSendToBigBang = { pickedText, label ->
                            scopedTextOverride = pickedText
                            scopedSourceLabel = label
                            translationResult = null
                            currentMode = PortalMode.BIG_BANG
                        },
                        onCopy = { pickedText ->
                            PortalActions.copyText(context, pickedText)
                        },
                        onTranslate = { pickedText ->
                            scopedTextOverride = pickedText
                            scopedSourceLabel = "画面点选区域"
                            currentMode = PortalMode.BIG_BANG
                            requestTranslation(pickedText)
                        }
                    )
                }

                PortalMode.IMAGE_EXTRACT -> {
                    ImageExtractView(
                        screenshot = snapshot.screenshot,
                        detectedRegions = snapshot.imageRegions,
                        onExtractedOcrText = { croppedText ->
                            scopedTextOverride = croppedText
                            scopedSourceLabel = "框选图片 OCR"
                            translationResult = null
                            currentMode = PortalMode.BIG_BANG
                        },
                        onQrCodesFound = { foundQrs ->
                            qrCodes = (foundQrs + qrCodes).distinctBy { it.rawValue }
                        }
                    )
                }
            }
        }

        // Top floating One UI mode switcher & close bar
        TopPortalBar(
            currentMode = currentMode,
            isAnalyzing = isAnalyzing,
            hasScreenshot = snapshot.screenshot != null,
            isDemo = snapshot.isDemo,
            onModeSelect = { mode ->
                if (mode != PortalMode.BIG_BANG && snapshot.screenshot == null) {
                    Toast.makeText(context, "当前页面禁止截屏，无法使用画面点选与提图", Toast.LENGTH_SHORT).show()
                } else {
                    currentMode = mode
                }
            },
            onClose = onDismiss,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun TopPortalBar(
    currentMode: PortalMode,
    isAnalyzing: Boolean,
    hasScreenshot: Boolean,
    isDemo: Boolean,
    onModeSelect: (PortalMode) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Segmented One UI floating pill
        Surface(
            color = Color(0xD91A1D24),
            shape = RoundedCornerShape(999.dp),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                PortalMode.entries.forEach { mode ->
                    val selected = mode == currentMode
                    val enabled = hasScreenshot || mode == PortalMode.BIG_BANG
                    val bgColor = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    val contentColor = when {
                        selected -> Color.White
                        enabled -> Color(0xFFDDE2EC)
                        else -> Color(0xFF6B7280)
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(bgColor)
                            .clickable(enabled = enabled) { onModeSelect(mode) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = mode.icon,
                            contentDescription = mode.label,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = mode.label,
                            color = contentColor,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isAnalyzing) {
                Surface(
                    color = Color(0xD91A1D24),
                    shape = CircleShape
                ) {
                    Box(
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else if (isDemo) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "体验模式",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Surface(
                color = Color(0xD91A1D24),
                shape = CircleShape,
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭星门",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
