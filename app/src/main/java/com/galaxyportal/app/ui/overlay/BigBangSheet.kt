package com.galaxyportal.app.ui.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.core.TextSegmenter
import com.galaxyportal.app.data.EntityType
import com.galaxyportal.app.data.SearchEngine
import com.galaxyportal.app.data.SegmentMode
import com.galaxyportal.app.data.SmartEntity
import com.galaxyportal.app.data.TextSource
import com.galaxyportal.app.data.TranslationResult
import com.galaxyportal.app.data.WordToken

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BigBangSheet(
    rawText: String,
    entities: List<SmartEntity>,
    isAnalyzing: Boolean,
    segmentMode: SegmentMode,
    textSource: TextSource,
    hasOcrBlocks: Boolean,
    hasAccessibilityBlocks: Boolean,
    scopedSourceLabel: String?,
    defaultSearchEngine: SearchEngine,
    hapticEnabled: Boolean,
    isTranslating: Boolean,
    translationResult: TranslationResult?,
    translationError: String?,
    onSegmentModeToggle: () -> Unit,
    onTextSourceChange: (TextSource) -> Unit,
    onClearScope: () -> Unit,
    onTranslate: (String, String?) -> Unit,
    onDismissTranslation: () -> Unit,
    onEntityClick: (SmartEntity) -> Unit,
    onCopyAndOptionallyClose: (String) -> Unit,
    onSearch: (String, SearchEngine) -> Unit,
    onShare: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val tokens = remember(rawText, segmentMode) {
        TextSegmenter.segment(rawText, mode = segmentMode, includePunctuation = false)
    }
    val selectableTokens = remember(tokens) { tokens.filter { !it.isLineBreak } }

    var selectedIds by remember(rawText, segmentMode) { mutableStateOf<Set<Int>>(emptySet()) }
    var isEditing by remember(rawText) { mutableStateOf(false) }
    var editBuffer by remember(rawText) { mutableStateOf(rawText) }
    var isExpanded by remember { mutableStateOf(false) }
    var showEngineBar by remember { mutableStateOf(false) }

    val selectedTokens = remember(selectableTokens, selectedIds) {
        selectableTokens.filter { it.id in selectedIds }
    }

    val activeText = remember(isEditing, editBuffer, selectedTokens, rawText) {
        when {
            isEditing -> editBuffer.trim()
            selectedTokens.isNotEmpty() -> TextSegmenter.joinTokens(selectedTokens)
            else -> rawText.trim()
        }
    }

    LaunchedEffect(isEditing) {
        if (isEditing) {
            editBuffer = if (selectedTokens.isNotEmpty()) {
                TextSegmenter.joinTokens(selectedTokens)
            } else {
                rawText
            }
        }
    }

    val chipBounds = remember(rawText, segmentMode) { mutableStateMapOf<Int, Rect>() }

    fun findTokenAt(pos: Offset): Int? {
        return chipBounds.entries.firstOrNull { (_, rect) -> rect.contains(pos) }?.key
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(if (isExpanded) 0.87f else 0.72f)
                // Consume touches so tapping sheet does not close overlay
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            shadowElevation = 20.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // One UI top drag handle + expand/collapse button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 4.dp, start = 18.dp, end = 14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outline)
                            .clickable { isExpanded = !isExpanded }
                    )

                    Row(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.UnfoldLess else Icons.Rounded.UnfoldMore,
                            contentDescription = "展开或收起",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { isExpanded = !isExpanded }
                                .padding(2.dp)
                        )
                    }
                }

                // 1. Smart Entity Portal Cards Rail ("智能直达卡片")
                AnimatedVisibility(
                    visible = entities.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(entities, key = { it.id }) { entity ->
                                EntityPortalCard(
                                    entity = entity,
                                    onClick = { onEntityClick(entity) }
                                )
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }

                // 2. Big Bang Toolbar (Select All / Clear / Split Mode / Edit / Source Switcher)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (scopedSourceLabel != null) {
                        ToolbarPill(
                            label = "$scopedSourceLabel ×",
                            selected = true,
                            onClick = onClearScope
                        )
                    }

                    ToolbarPill(
                        label = if (selectedIds.size == selectableTokens.size && selectableTokens.isNotEmpty()) "取消全选" else "全选",
                        icon = Icons.Rounded.SelectAll,
                        selected = false,
                        onClick = {
                            selectedIds = if (selectedIds.size == selectableTokens.size) {
                                emptySet()
                            } else {
                                selectableTokens.map { it.id }.toSet()
                            }
                        }
                    )

                    if (selectedIds.isNotEmpty()) {
                        ToolbarPill(
                            label = "清空(${selectedIds.size})",
                            selected = false,
                            onClick = { selectedIds = emptySet() }
                        )
                    }

                    ToolbarPill(
                        label = if (segmentMode == SegmentMode.SMART_WORD) "按字拆分" else "智能分词",
                        icon = Icons.Rounded.SwapHoriz,
                        selected = segmentMode == SegmentMode.SINGLE_CHAR,
                        onClick = onSegmentModeToggle
                    )

                    ToolbarPill(
                        label = if (isEditing) "返回炸词" else "编辑",
                        icon = Icons.Rounded.Edit,
                        selected = isEditing,
                        onClick = { isEditing = !isEditing }
                    )

                    // Source switcher when both OCR and Accessibility are present
                    if (hasOcrBlocks && hasAccessibilityBlocks && scopedSourceLabel == null) {
                        val nextSource = when (textSource) {
                            TextSource.MERGED -> TextSource.OCR
                            TextSource.OCR -> TextSource.ACCESSIBILITY
                            TextSource.ACCESSIBILITY -> TextSource.MERGED
                        }
                        val sourceLabel = when (textSource) {
                            TextSource.MERGED -> "来源:融合"
                            TextSource.OCR -> "来源:OCR"
                            TextSource.ACCESSIBILITY -> "来源:控件"
                        }
                        ToolbarPill(
                            label = sourceLabel,
                            selected = textSource != TextSource.MERGED,
                            onClick = { onTextSourceChange(nextSource) }
                        )
                    }
                }

                // 3. Word Explosion Chip Canvas OR Free Edit Box
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    when {
                        isEditing -> {
                            OutlinedTextField(
                                value = editBuffer,
                                onValueChange = { editBuffer = it },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(vertical = 4.dp),
                                shape = RoundedCornerShape(20.dp),
                                placeholder = { Text("编辑或修改识别出的文字…") }
                            )
                        }

                        selectableTokens.isEmpty() -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (isAnalyzing) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                    Text(
                                        text = "正在离线 OCR 识别画面文字…",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(34.dp)
                                    )
                                    Text(
                                        text = "未检测到文字，可切换顶部「提图识图」框选图片或扫码",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        else -> {
                            var sweepTargetState by remember { mutableStateOf(true) }
                            var lastHitId by remember { mutableStateOf<Int?>(null) }

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(bottom = 12.dp)
                            ) {
                                // Subtle usage hint
                                Text(
                                    text = if (selectedIds.isEmpty()) {
                                        "点击词块或横向/长按划选 · 未选词时操作默认作用于全文"
                                    } else {
                                        "已选：${activeText.take(48)}${if (activeText.length > 48) "…" else ""}"
                                    },
                                    color = if (selectedIds.isEmpty()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )

                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .pointerInput(rawText, segmentMode) {
                                            detectHorizontalDragGestures(
                                                onDragStart = { offset ->
                                                    val hit = findTokenAt(offset)
                                                    if (hit != null) {
                                                        sweepTargetState = hit !in selectedIds
                                                        selectedIds = if (sweepTargetState) {
                                                            selectedIds + hit
                                                        } else {
                                                            selectedIds - hit
                                                        }
                                                        lastHitId = hit
                                                        if (hapticEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                },
                                                onDragEnd = { lastHitId = null },
                                                onDragCancel = { lastHitId = null },
                                                onHorizontalDrag = { change, _ ->
                                                    val hit = findTokenAt(change.position)
                                                    if (hit != null && hit != lastHitId) {
                                                        selectedIds = if (sweepTargetState) {
                                                            selectedIds + hit
                                                        } else {
                                                            selectedIds - hit
                                                        }
                                                        lastHitId = hit
                                                        if (hapticEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                        .pointerInput(rawText, segmentMode, "long_drag") {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { offset ->
                                                    val hit = findTokenAt(offset)
                                                    if (hit != null) {
                                                        sweepTargetState = hit !in selectedIds
                                                        selectedIds = if (sweepTargetState) {
                                                            selectedIds + hit
                                                        } else {
                                                            selectedIds - hit
                                                        }
                                                        lastHitId = hit
                                                        if (hapticEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                    }
                                                },
                                                onDragEnd = { lastHitId = null },
                                                onDragCancel = { lastHitId = null },
                                                onDrag = { change, _ ->
                                                    change.consume()
                                                    val hit = findTokenAt(change.position)
                                                    if (hit != null && hit != lastHitId) {
                                                        selectedIds = if (sweepTargetState) {
                                                            selectedIds + hit
                                                        } else {
                                                            selectedIds - hit
                                                        }
                                                        lastHitId = hit
                                                        if (hapticEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            )
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    selectableTokens.forEach { token ->
                                        val isSelected = token.id in selectedIds
                                        WordChip(
                                            token = token,
                                            selected = isSelected,
                                            onPositioned = { rect -> chipBounds[token.id] = rect },
                                            onClick = {
                                                selectedIds = if (isSelected) {
                                                    selectedIds - token.id
                                                } else {
                                                    selectedIds + token.id
                                                }
                                                if (hapticEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Inline Keyless Translation Card
                AnimatedVisibility(
                    visible = isTranslating || translationResult != null || translationError != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    InlineTranslationCard(
                        isTranslating = isTranslating,
                        result = translationResult,
                        error = translationError,
                        onSwapLanguage = {
                            val currentTarget = translationResult?.targetLang
                            val nextTarget = if (currentTarget == "en") "zh-Hans" else "en"
                            val sourceText = translationResult?.originalText ?: activeText
                            onTranslate(sourceText, nextTarget)
                        },
                        onCopyTranslation = { translated ->
                            onCopyAndOptionallyClose(translated)
                        },
                        onDismiss = onDismissTranslation
                    )
                }

                // 5. Expandable Search Engine Quick Strip
                AnimatedVisibility(
                    visible = showEngineBar,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SearchEngine.entries, key = { it.id }) { engine ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (engine == defaultSearchEngine) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (activeText.isNotEmpty()) {
                                            onSearch(activeText, engine)
                                        }
                                    }
                            ) {
                                Text(
                                    text = engine.displayName,
                                    color = if (engine == defaultSearchEngine) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                // 6. One UI Bottom Action Dock
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockActionButton(
                        icon = Icons.Rounded.ContentCopy,
                        label = "复制",
                        accent = true,
                        enabled = activeText.isNotEmpty(),
                        onClick = { onCopyAndOptionallyClose(activeText) }
                    )
                    DockActionButton(
                        icon = Icons.Rounded.Translate,
                        label = "翻译",
                        enabled = activeText.isNotEmpty(),
                        onClick = { onTranslate(activeText, null) }
                    )
                    DockActionButton(
                        icon = Icons.Rounded.Search,
                        label = if (showEngineBar) "选引擎" else "搜索",
                        highlighted = showEngineBar,
                        enabled = activeText.isNotEmpty(),
                        onClick = { showEngineBar = !showEngineBar }
                    )
                    DockActionButton(
                        icon = Icons.Rounded.Share,
                        label = "分享",
                        enabled = activeText.isNotEmpty(),
                        onClick = { onShare(activeText) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WordChip(
    token: WordToken,
    selected: Boolean,
    onPositioned: (Rect) -> Unit,
    onClick: () -> Unit
) {
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = if (selected) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = Modifier
            .onGloballyPositioned { coords -> onPositioned(coords.boundsInParent()) }
            .clip(RoundedCornerShape(13.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text = token.text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EntityPortalCard(
    entity: SmartEntity,
    onClick: () -> Unit
) {
    val (icon, tint) = entityVisualStyle(entity.type)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f)),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            if (entity.type == EntityType.COLOR_HEX) {
                val parsed = runCatching { Color(android.graphics.Color.parseColor(entity.value)) }
                    .getOrDefault(tint)
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(parsed)
                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = entity.type.badge,
                        tint = tint,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            Column(modifier = Modifier.width(142.dp)) {
                Text(
                    text = entity.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entity.subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = tint.copy(alpha = 0.16f)
            ) {
                Text(
                    text = entity.actionLabel,
                    color = tint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun entityVisualStyle(type: EntityType): Pair<ImageVector, Color> = when (type) {
    EntityType.QR_CODE -> Icons.Rounded.QrCode2 to Color(0xFF0381FE)
    EntityType.URL -> Icons.Rounded.Language to Color(0xFF0381FE)
    EntityType.BILIBILI_VIDEO -> Icons.Rounded.PlayCircle to Color(0xFFFB7299)
    EntityType.EXPRESS_TRACKING -> Icons.Rounded.LocalShipping to Color(0xFFFF8A00)
    EntityType.PHONE -> Icons.Rounded.Call to Color(0xFF00A88F)
    EntityType.EMAIL -> Icons.Rounded.Email to Color(0xFF5C6BC0)
    EntityType.ADDRESS -> Icons.Rounded.LocationOn to Color(0xFF009688)
    EntityType.BOOK_OR_MOVIE -> Icons.AutoMirrored.Rounded.MenuBook to Color(0xFF2E9F58)
    EntityType.TAOBAO_CODE -> Icons.Rounded.ShoppingBag to Color(0xFFFF5000)
    EntityType.COLOR_HEX -> Icons.Rounded.Palette to Color(0xFF8E24AA)
    EntityType.ENGLISH_PHRASE -> Icons.Rounded.Translate to Color(0xFF0381FE)
}

@Composable
private fun InlineTranslationCard(
    isTranslating: Boolean,
    result: TranslationResult?,
    error: String?,
    onSwapLanguage: () -> Unit,
    onCopyTranslation: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = result?.engineName ?: "在线翻译",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (result != null) {
                        val langBadge = if (result.targetLang == "en") "译为英文" else "译为中文"
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onSwapLanguage)
                        ) {
                            Text(
                                text = "$langBadge ⇄",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (result != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onCopyTranslation(result.translatedText) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text("复制译文", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭翻译",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            when {
                isTranslating -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "正在翻译中…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }

                error != null -> {
                    Text(
                        text = error,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 13.sp
                    )
                }

                result != null -> {
                    Text(
                        text = result.translatedText,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!result.dictGloss.isNullOrBlank() && result.dictGloss != result.translatedText) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "词典释义：${result.dictGloss}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarPill(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DockActionButton(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        accent -> MaterialTheme.colorScheme.primary
        highlighted -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        accent -> Color.White
        highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
