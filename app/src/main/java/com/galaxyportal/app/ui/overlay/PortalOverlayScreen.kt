package com.galaxyportal.app.ui.overlay

import android.graphics.Rect
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.EntityExtractor
import com.galaxyportal.app.core.ImageRepository
import com.galaxyportal.app.core.PortalActions
import com.galaxyportal.app.core.ScreenAnalyzer
import com.galaxyportal.app.core.TranslationClient
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.PortalPrefs
import com.galaxyportal.app.data.PortalSnapshot
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.SegmentMode
import com.galaxyportal.app.data.TextSource
import com.galaxyportal.app.data.TranslatedBlockOverlay
import com.galaxyportal.app.data.TranslationResult
import kotlinx.coroutines.launch

private enum class PortalStage {
    DIRECT_CANVAS,   // Default Xiaomi Portal style: live unobstructed screen with direct tap/lasso!
    BIG_BANG_SHEET,  // Focused paragraph bubble OR full-screen Big Bang sheet
    IMAGE_CROP_FULL  // Full-screen adjustable cropper + auto-detected thumbnail strip
}

@Composable
fun PortalOverlayScreen(
    snapshot: PortalSnapshot,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by PortalPrefs.config.collectAsState()

    val hasScreenshot = snapshot.screenshot != null && !snapshot.screenshot.isRecycled

    var stage by remember(snapshot.id) {
        mutableStateOf(if (hasScreenshot) PortalStage.DIRECT_CANVAS else PortalStage.BIG_BANG_SHEET)
    }

    var isAnalyzing by remember(snapshot.id) { mutableStateOf(hasScreenshot) }
    var ocrBlocks by remember(snapshot.id) { mutableStateOf<List<ScreenTextBlock>>(emptyList()) }
    var mergedBlocks by remember(snapshot.id) { mutableStateOf(snapshot.accessibilityBlocks) }
    var detectedImages by remember(snapshot.id) { mutableStateOf(snapshot.imageRegions) }
    var qrCodes by remember(snapshot.id) { mutableStateOf<List<QrCodeResult>>(emptyList()) }

    var textSource by remember(snapshot.id) { mutableStateOf(TextSource.MERGED) }
    var segmentMode by remember(snapshot.id) { mutableStateOf(config.defaultSegmentMode) }
    var showPunctuation by remember(snapshot.id) { mutableStateOf(config.showPunctuationInBigBang) }

    // Focused single-paragraph / lasso / crop text scope (makes Big Bang crisp & clean!)
    var scopedTextOverride by remember(snapshot.id) { mutableStateOf<String?>(null) }
    var scopedSourceLabel by remember(snapshot.id) { mutableStateOf<String?>(null) }

    // Direct tapped image popup on DIRECT_CANVAS
    var previewImageRegion by remember(snapshot.id) { mutableStateOf<ImageRegion?>(null) }
    var preselectedCropRegion by remember(snapshot.id) { mutableStateOf<ImageRegion?>(null) }

    // Big Bang inline translation state
    var isTranslating by remember(snapshot.id) { mutableStateOf(false) }
    var translationResult by remember(snapshot.id) { mutableStateOf<TranslationResult?>(null) }
    var translationError by remember(snapshot.id) { mutableStateOf<String?>(null) }

    // Full-screen in-place overlay translation state
    var isOverlayTranslating by remember(snapshot.id) { mutableStateOf(false) }
    var overlayTranslations by remember(snapshot.id) { mutableStateOf<List<TranslatedBlockOverlay>?>(null) }
    var overlayTranslateTargetLang by remember(snapshot.id) { mutableStateOf<String?>(null) }
    var showOriginalInTranslateMode by remember(snapshot.id) { mutableStateOf(false) }

    BackHandler {
        when {
            previewImageRegion != null -> previewImageRegion = null
            stage != PortalStage.DIRECT_CANVAS && hasScreenshot -> {
                stage = PortalStage.DIRECT_CANVAS
                translationResult = null
                translationError = null
            }
            overlayTranslations != null -> overlayTranslations = null
            else -> onDismiss()
        }
    }

    LaunchedEffect(snapshot.id) {
        val shot = snapshot.screenshot
        if (shot != null && !shot.isRecycled) {
            isAnalyzing = true
            val result = ScreenAnalyzer.analyzeScreen(
                screenshot = shot,
                accessibilityBlocks = snapshot.accessibilityBlocks,
                existingImageRegions = snapshot.imageRegions,
                scanQr = config.autoScanQrCode
            )
            ocrBlocks = result.ocrBlocks
            mergedBlocks = result.mergedBlocks
            qrCodes = result.qrCodes
            detectedImages = result.imageRegions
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

    val fullScreenText = remember(activeSourceBlocks) {
        activeSourceBlocks.joinToString("\n") { it.text }.trim()
    }

    val effectiveBigBangText = remember(scopedTextOverride, fullScreenText) {
        scopedTextOverride ?: fullScreenText
    }

    val screenEntities = remember(fullScreenText, qrCodes) {
        EntityExtractor.extract(text = fullScreenText, qrCodes = qrCodes)
    }

    val bigBangEntities = remember(effectiveBigBangText, qrCodes) {
        EntityExtractor.extract(text = effectiveBigBangText, qrCodes = qrCodes)
    }

    fun requestInlineTranslation(text: String, targetLang: String? = null) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            Toast.makeText(context, "没有可翻译的内容", Toast.LENGTH_SHORT).show()
            return
        }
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

    fun startFullScreenOverlayTranslate(targetLangOverride: String? = null) {
        if (activeSourceBlocks.isEmpty()) {
            Toast.makeText(context, "画面中暂未识别到可翻译文字", Toast.LENGTH_SHORT).show()
            return
        }
        isOverlayTranslating = true
        showOriginalInTranslateMode = false
        scope.launch {
            val res = TranslationClient.translateBlocksForOverlay(
                blocks = activeSourceBlocks,
                screenshot = snapshot.screenshot,
                targetLangOverride = targetLangOverride
            )
            isOverlayTranslating = false
            res.onSuccess { list ->
                overlayTranslations = list
                val sample = activeSourceBlocks.joinToString(" ") { it.text }
                overlayTranslateTargetLang = targetLangOverride
                    ?: if (com.galaxyportal.app.core.TextSegmenter.isPrimarilyChinese(sample)) "en" else "zh-Hans"
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "全屏翻译失败，请检查网络", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openFocusedBigBang(text: String, label: String, autoTranslate: Boolean = false) {
        scopedTextOverride = text.trim()
        scopedSourceLabel = label
        translationResult = null
        translationError = null
        stage = PortalStage.BIG_BANG_SHEET
        if (autoTranslate) {
            requestInlineTranslation(text.trim())
        }
    }

    fun handleLassoRegion(rect: Rect, action: String) {
        val src = snapshot.screenshot ?: return
        val cropped = ImageRepository.cropBitmap(src, rect) ?: return
        when (action) {
            "save" -> scope.launch {
                ImageRepository.saveToGallery(context, cropped)
                    .onSuccess { Toast.makeText(context, "已保存到相册 Pictures/GalaxyPortal", Toast.LENGTH_SHORT).show() }
                    .onFailure { Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show() }
            }

            "visual" -> scope.launch {
                ImageRepository.createShareUri(context, cropped)
                    .onSuccess { PortalActions.openVisualSearchChooser(context, it) }
            }

            "ocr", "translate" -> scope.launch {
                val recognized = ScreenAnalyzer.recognizePlainText(cropped)
                if (recognized.isBlank()) {
                    Toast.makeText(context, "框选区域未识别到文字", Toast.LENGTH_SHORT).show()
                } else {
                    openFocusedBigBang(
                        text = recognized,
                        label = "框选区域文字",
                        autoTranslate = (action == "translate")
                    )
                }
            }

            "qr" -> scope.launch {
                val found = ScreenAnalyzer.scanBarcodes(cropped)
                if (found.isEmpty()) {
                    Toast.makeText(context, "框选区域未发现二维码", Toast.LENGTH_SHORT).show()
                } else {
                    qrCodes = (found + qrCodes).distinctBy { it.rawValue }
                    val raw = found.first().rawValue
                    if (raw.startsWith("http", ignoreCase = true)) {
                        PortalActions.openUrl(context, raw)
                    } else {
                        PortalActions.copyText(context, raw, "已复制二维码：$raw")
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Base Layer: Xiaomi-style unobstructed direct canvas (when screenshot exists)
        if (hasScreenshot) {
            DirectPortalCanvas(
                screenshot = snapshot.screenshot,
                textBlocks = activeSourceBlocks,
                imageRegions = detectedImages,
                qrCodes = qrCodes,
                entities = screenEntities,
                isAnalyzing = isAnalyzing,
                isOverlayTranslating = isOverlayTranslating,
                overlayTranslations = overlayTranslations,
                showOriginalInTranslateMode = showOriginalInTranslateMode,
                onTapTextBlock = { block ->
                    openFocusedBigBang(block.text, "点选段落")
                },
                onTapImageRegion = { region ->
                    previewImageRegion = region
                },
                onLassoActionOcr = { rect -> handleLassoRegion(rect, "ocr") },
                onLassoActionTranslate = { rect -> handleLassoRegion(rect, "translate") },
                onLassoActionSave = { rect -> handleLassoRegion(rect, "save") },
                onLassoActionVisualSearch = { rect -> handleLassoRegion(rect, "visual") },
                onLassoActionQr = { rect -> handleLassoRegion(rect, "qr") },
                onEntityClick = { entity ->
                    PortalActions.executeEntity(
                        context = context,
                        entity = entity,
                        onTranslateRequest = { phrase ->
                            openFocusedBigBang(phrase, "英文快译", autoTranslate = true)
                        }
                    )
                },
                onOpenFullBigBang = {
                    scopedTextOverride = null
                    scopedSourceLabel = null
                    translationResult = null
                    translationError = null
                    stage = PortalStage.BIG_BANG_SHEET
                },
                onToggleOverlayTranslate = {
                    if (overlayTranslations != null) {
                        overlayTranslations = null
                    } else {
                        startFullScreenOverlayTranslate(null)
                    }
                },
                onToggleShowOriginalInTranslate = {
                    showOriginalInTranslateMode = !showOriginalInTranslateMode
                },
                onSwapOverlayTranslateLang = {
                    val nextTarget = if (overlayTranslateTargetLang == "en") "zh-Hans" else "en"
                    startFullScreenOverlayTranslate(nextTarget)
                },
                onOpenImageExtractMode = {
                    preselectedCropRegion = null
                    stage = PortalStage.IMAGE_CROP_FULL
                },
                onDismiss = onDismiss
            )
        } else {
            // Text-only backdrop (shared text or secure screen)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Layer 2: Instant Xiaomi-style Image Preview Popup (when user taps a picture on screen)
        val activeImgPreview = previewImageRegion
        if (activeImgPreview != null && snapshot.screenshot != null) {
            ImagePreviewPopup(
                screenshot = snapshot.screenshot,
                region = activeImgPreview,
                onExtractedOcrText = { text ->
                    previewImageRegion = null
                    openFocusedBigBang(text, "图内文字 OCR")
                },
                onQrCodesFound = { found ->
                    qrCodes = (found + qrCodes).distinctBy { it.rawValue }
                },
                onRefineCrop = { region ->
                    previewImageRegion = null
                    preselectedCropRegion = region
                    stage = PortalStage.IMAGE_CROP_FULL
                },
                onDismiss = { previewImageRegion = null }
            )
        }

        // Layer 3: Focused Paragraph Bubble OR Full-Screen Big Bang Sheet
        AnimatedVisibility(
            visible = stage == PortalStage.BIG_BANG_SHEET,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 3 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 3 })
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Tap dimmed background above sheet to return to screen canvas (or close if text-only)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.44f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (hasScreenshot) stage = PortalStage.DIRECT_CANVAS
                                else onDismiss()
                            }
                        )
                )

                BigBangSheet(
                    rawText = effectiveBigBangText,
                    entities = bigBangEntities,
                    isAnalyzing = isAnalyzing,
                    segmentMode = segmentMode,
                    showPunctuation = showPunctuation,
                    textSource = textSource,
                    hasOcrBlocks = ocrBlocks.isNotEmpty(),
                    hasAccessibilityBlocks = snapshot.accessibilityBlocks.isNotEmpty(),
                    scopedSourceLabel = scopedSourceLabel,
                    isFocusedBubble = scopedTextOverride != null,
                    hasScreenshotBackdrop = hasScreenshot,
                    defaultSearchEngine = config.defaultSearchEngine,
                    hapticEnabled = config.hapticFeedback,
                    isTranslating = isTranslating,
                    translationResult = translationResult,
                    translationError = translationError,
                    onBackToCanvas = {
                        if (hasScreenshot) stage = PortalStage.DIRECT_CANVAS
                        else onDismiss()
                    },
                    onSegmentModeToggle = {
                        segmentMode = if (segmentMode == SegmentMode.SMART_WORD) {
                            SegmentMode.SINGLE_CHAR
                        } else {
                            SegmentMode.SMART_WORD
                        }
                    },
                    onTogglePunctuation = {
                        showPunctuation = !showPunctuation
                        PortalPrefs.update(context) { it.copy(showPunctuationInBigBang = showPunctuation) }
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
                        requestInlineTranslation(text, targetOverride)
                    },
                    onDismissTranslation = {
                        translationResult = null
                        translationError = null
                    },
                    onEntityClick = { entity ->
                        PortalActions.executeEntity(
                            context = context,
                            entity = entity,
                            onTranslateRequest = { phrase -> requestInlineTranslation(phrase) }
                        )
                    },
                    onCopyAndOptionallyClose = { text ->
                        PortalActions.copyText(context, text)
                        if (config.autoCloseAfterCopy) {
                            onDismiss()
                        }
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
        }

        // Layer 4: Full-Screen Freeform Image Cropper & Detected Image Strip
        AnimatedVisibility(
            visible = stage == PortalStage.IMAGE_CROP_FULL,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ImageExtractView(
                    screenshot = snapshot.screenshot,
                    detectedRegions = detectedImages,
                    initialSelectedRegion = preselectedCropRegion,
                    onExtractedOcrText = { croppedText ->
                        openFocusedBigBang(croppedText, "裁剪图 OCR")
                    },
                    onQrCodesFound = { foundQrs ->
                        qrCodes = (foundQrs + qrCodes).distinctBy { it.rawValue }
                    }
                )

                // Crisp top back & close pill bar for Image Cropper
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xD91A1D24),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { stage = PortalStage.DIRECT_CANVAS }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回画面",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "返回原画面",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xD91A1D24),
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
