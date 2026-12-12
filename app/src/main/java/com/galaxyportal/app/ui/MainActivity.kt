package com.galaxyportal.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyportal.app.data.EdgeSide
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.PortalPrefs
import com.galaxyportal.app.data.PortalSessionStore
import com.galaxyportal.app.data.PortalSnapshot
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.SearchEngine
import com.galaxyportal.app.data.SegmentMode
import com.galaxyportal.app.data.TextSource
import com.galaxyportal.app.service.PortalAccessibilityService
import com.galaxyportal.app.ui.theme.GalaxyPortalTheme
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        PortalPrefs.init(this)

        setContent {
            GalaxyPortalTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OneUiHomeScreen(
                        onLaunchDemo = { launchSandboxDemo(this) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OneUiHomeScreen(
    onLaunchDemo: () -> Unit
) {
    val context = LocalContext.current
    val serviceRunning by PortalAccessibilityService.isRunning.collectAsState()
    val config by PortalPrefs.config.collectAsState()
    var guideExpanded by remember { mutableStateOf(!serviceRunning) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // One UI Large Title Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp, start = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "星门",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Galaxy Portal · 三星全屏取字炸词、离线 OCR、提图扫码与智能直达",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Service Status & Quick Actions Hero Card
        item {
            OneUiCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (serviceRunning) Color(0xFF00A88F).copy(alpha = 0.16f)
                                else Color(0xFFFF8A00).copy(alpha = 0.16f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (serviceRunning) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (serviceRunning) Color(0xFF00A88F) else Color(0xFFFF8A00),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (serviceRunning) "星门无障碍服务运行中" else "尚未开启无障碍服务",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (serviceRunning) {
                                "零悬浮窗后台就绪 · 从三星侧屏面板点「星门触发」即刻识屏"
                            } else {
                                "开启后仅为纯后台识屏服务，不会强制弹出无障碍悬浮球"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (serviceRunning) {
                                PortalAccessibilityService.requestCapture(delayMs = 140L)
                            } else {
                                openAccessibilitySettings(context)
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (serviceRunning) Icons.Rounded.AutoAwesome else Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (serviceRunning) "立即识屏测试" else "去开启无障碍",
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onLaunchDemo,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("沙盒体验")
                    }
                }
            }
        }

        // Section 1: Native Samsung Edge Panel Integration (Zero Floating Window!)
        item {
            SectionTitle("推荐：直接整合进三星自带侧屏面板（零悬浮窗）")
            Spacer(modifier = Modifier.height(8.dp))
            OneUiCard {
                Text(
                    text = "无需任何额外悬浮球或悬浮窗",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. 拉出三星自带侧边栏 → 点左下角设置齿轮 → 确保勾选「应用程序」面板 → 点下方「编辑」→ 将「星门触发」拖入侧边栏。\n" +
                        "2. 以后在任意界面拉出三星自带侧边栏点一下「星门触发」，系统会自动等侧边栏完全收起后静默抓屏并打开传送门。\n" +
                        "3. 同样支持绑定三星 One Hand Operation+ 侧滑手势，或添加到下拉控制中心磁贴。",
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { openSamsungEdgePanelSettings(context) },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("前往系统「显示 → 侧屏面板」设置")
                }

                CardDivider()
                SwitchRow(
                    title = "音量上 + 音量下同时按极速触发（零延迟）",
                    subtitle = "零悬浮窗、无需拉侧边栏，任意界面同时轻按音量上下键即可 50ms 原地秒出（最接近小米手感）",
                    checked = config.volumeComboTrigger,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(volumeComboTrigger = checked) }
                    }
                )

                CardDivider()
                SliderRow(
                    label = "侧屏面板退场等待时间（动画 0.5x 可调低）",
                    valueText = "${config.edgePanelDelayMs} ms",
                    value = config.edgePanelDelayMs.toFloat(),
                    valueRange = 60f..400f,
                    onValueChange = { v ->
                        PortalPrefs.update(context) { it.copy(edgePanelDelayMs = v.roundToInt()) }
                    }
                )

                CardDivider()
                SwitchRow(
                    title = "启用「星门触发」快捷应用入口（推荐开启）",
                    subtitle = "用于添加到三星自带侧屏面板、One Hand Operation+ 或日常程序；不需要时也可关闭隐藏",
                    checked = config.showTriggerLauncherIcon,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(showTriggerLauncherIcon = checked) }
                        Toast.makeText(
                            context,
                            if (checked) "已启用「星门触发」，现在可直接拖入三星自带侧屏面板" else "已隐藏「星门触发」图标",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )

                CardDivider()
                SwitchRow(
                    title = "备用：独立侧边悬浮把手（默认关闭）",
                    subtitle = "若已整合到三星自带侧屏面板，保持关闭即可，屏幕零额外悬浮窗",
                    checked = config.edgeHandleEnabled,
                    onCheckedChange = { enabled ->
                        PortalPrefs.update(context) { it.copy(edgeHandleEnabled = enabled) }
                    }
                )

                AnimatedVisibility(visible = config.edgeHandleEnabled) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CardDivider()

                        // Edge side selector
                        Text(
                            text = "把手贴边位置",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                EdgeSide.RIGHT to "右侧边缘",
                                EdgeSide.LEFT to "左侧边缘",
                                EdgeSide.BOTH to "左右双侧"
                            ).forEach { (side, label) ->
                                SelectablePill(
                                    label = label,
                                    selected = config.edgeSide == side,
                                    modifier = Modifier.weight(1f),
                                    onClick = { PortalPrefs.update(context) { it.copy(edgeSide = side) } }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        SliderRow(
                            label = "纵向高度位置",
                            valueText = "${(config.handlePositionPercent * 100).roundToInt()}%",
                            value = config.handlePositionPercent,
                            valueRange = 0.14f..0.86f,
                            onValueChange = { v ->
                                PortalPrefs.update(context) { it.copy(handlePositionPercent = v) }
                            }
                        )

                        SliderRow(
                            label = "把手触发长度",
                            valueText = "${config.handleHeightDp} dp",
                            value = config.handleHeightDp.toFloat(),
                            valueRange = 64f..192f,
                            onValueChange = { v ->
                                PortalPrefs.update(context) { it.copy(handleHeightDp = v.roundToInt()) }
                            }
                        )

                        SliderRow(
                            label = "把手透明度（越低越隐形）",
                            valueText = "${(config.handleOpacity * 100).roundToInt()}%",
                            value = config.handleOpacity,
                            valueRange = 0.06f..0.85f,
                            onValueChange = { v ->
                                PortalPrefs.update(context) { it.copy(handleOpacity = v) }
                            }
                        )

                        CardDivider()
                        SwitchRow(
                            title = "横屏全屏自动隐藏把手",
                            subtitle = "看视频、打游戏横屏时自动收起，避免误触",
                            checked = config.hideHandleInLandscape,
                            onCheckedChange = { checked ->
                                PortalPrefs.update(context) { it.copy(hideHandleInLandscape = checked) }
                            }
                        )
                    }
                }

                CardDivider()
                SwitchRow(
                    title = "震动触感反馈",
                    subtitle = "滑动炸词选词时提供细腻触感",
                    checked = config.hapticFeedback,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(hapticFeedback = checked) }
                    }
                )
            }
        }

        // Section 2: Recognition & Portal Behavior
        item {
            SectionTitle("识别与传送门偏好")
            Spacer(modifier = Modifier.height(8.dp))
            OneUiCard {
                Text(
                    text = "默认炸词拆分方式",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectablePill(
                        label = "智能中文分词（推荐）",
                        selected = config.defaultSegmentMode == SegmentMode.SMART_WORD,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            PortalPrefs.update(context) { it.copy(defaultSegmentMode = SegmentMode.SMART_WORD) }
                        }
                    )
                    SelectablePill(
                        label = "逐字拆分",
                        selected = config.defaultSegmentMode == SegmentMode.SINGLE_CHAR,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            PortalPrefs.update(context) { it.copy(defaultSegmentMode = SegmentMode.SINGLE_CHAR) }
                        }
                    )
                }

                CardDivider()
                Text(
                    text = "默认快捷搜索引擎",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SearchEngine.entries.forEach { engine ->
                        SelectablePill(
                            label = engine.displayName,
                            selected = config.defaultSearchEngine == engine,
                            onClick = {
                                PortalPrefs.update(context) { it.copy(defaultSearchEngine = engine) }
                            }
                        )
                    }
                }

                CardDivider()
                SwitchRow(
                    title = "识屏时自动扫描二维码",
                    subtitle = "画面含二维码或条码时，自动在画面上与顶部生成直达按钮",
                    checked = config.autoScanQrCode,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(autoScanQrCode = checked) }
                    }
                )

                CardDivider()
                SwitchRow(
                    title = "炸词默认保留标点符号",
                    subtitle = "关闭时词块更清爽；在炸词气泡内也可随时点「标点」临时切换",
                    checked = config.showPunctuationInBigBang,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(showPunctuationInBigBang = checked) }
                    }
                )

                CardDivider()
                SwitchRow(
                    title = "复制文字后自动关闭传送门",
                    subtitle = "点「复制」或「复制译文」后立即返回原应用，一步到位",
                    checked = config.autoCloseAfterCopy,
                    onCheckedChange = { checked ->
                        PortalPrefs.update(context) { it.copy(autoCloseAfterCopy = checked) }
                    }
                )
            }
        }

        // Section 3: Samsung One UI Setup & Optimization Guide
        item {
            SectionTitle("三星 One UI 专属配置指南")
            Spacer(modifier = Modifier.height(8.dp))
            OneUiCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { guideExpanded = !guideExpanded },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "受限设置解除、防杀后台与手势绑定教程",
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 15.sp
                        )
                    }
                    Icon(
                        imageVector = if (guideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = guideExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GuideStepItem(
                            step = "1",
                            title = "只开主开关，无需打开「无障碍快捷方式」",
                            desc = "手动安装的 APK 若提示受限：先点下方「打开应用信息」→ 右上角 ⋮ →「允许受限设置」。随后进入辅助功能 → 已安装的应用程序 → 星门 → 只开启顶部主开关即可（下方的「星门快捷方式」保持关闭，不会出现悬浮球）。"
                        )
                        GuideStepItem(
                            step = "2",
                            title = "保活设置（避免后台服务被杀）",
                            desc = "在「应用信息」→「电池」中选择「不受限制」，即可防止三星 One UI 深度休眠关闭无障碍服务。"
                        )
                        GuideStepItem(
                            step = "3",
                            title = "直接加入三星自带侧屏面板（零悬浮窗）",
                            desc = "拉出三星自带侧边栏 → 点设置齿轮 →「应用程序」→「编辑」→ 把「星门触发」拖进侧边栏即可，全程无需任何额外悬浮球。"
                        )
                        GuideStepItem(
                            step = "4",
                            title = "也可绑定 One Hand Operation+ 或下拉磁贴",
                            desc = "在 One Hand Operation+ 中将侧滑手势设为「启动应用程序 → 星门触发」，或在下拉控制中心拖入「星门传送门」磁贴。"
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { openAppDetailsSettings(context) },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("打开应用信息")
                            }
                            OutlinedButton(
                                onClick = { openAccessibilitySettings(context) },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("无障碍设置")
                            }
                        }
                    }
                }
            }
        }

        // Footer version note
        item {
            Text(
                text = "星门 v2.0.0 · 亦支持在相册/微信/浏览器中「分享图片或文字 → 星门传送门」及系统划词直达",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 10.dp)
    )
}

@Composable
private fun OneUiCard(
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}

@Composable
private fun SelectablePill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun GuideStepItem(
    step: String,
    title: String,
    desc: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openSamsungEdgePanelSettings(context: Context) {
    val edgeIntent = Intent().apply {
        setClassName(
            "com.samsung.android.app.cocktailbarservice",
            "com.samsung.android.app.cocktailbarservice.settings.EdgePanelsActivity"
        )
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val openedEdge = runCatching {
        context.startActivity(edgeIntent)
        true
    }.getOrDefault(false)

    if (!openedEdge) {
        val displayIntent = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(displayIntent) }
    }
}

/**
 * Generates a realistic rich synthetic demo screen so users can immediately test Big Bang,
 * Smart Entity Cards, Inline Translation, Screen Tap Picker, and Image Cropping right away!
 */
private fun launchSandboxDemo(context: Context) {
    val width = 1080
    val height = 2200
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // Soft dark One UI backdrop
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(0xFF0E1628.toInt(), 0xFF151A26.toInt(), 0xFF0A0D14.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    // Demo card 1: Poster image card for testing Image Extract ("提图")
    val posterRect = RectF(72f, 220f, 1008f, 820f)
    val posterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            posterRect.left, posterRect.top, posterRect.right, posterRect.bottom,
            intArrayOf(0xFF0381FE.toInt(), 0xFF5438DC.toInt(), 0xFF00B4D8.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRoundRect(posterRect, 48f, 48f, posterPaint)

    val whiteTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 58f
        isFakeBoldText = true
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xE6EAF3FF.toInt()
        textSize = 36f
    }
    canvas.drawText("星门 Galaxy Portal 体验海报", 128f, 360f, whiteTitlePaint)
    canvas.drawText("Samsung One UI meets MIUI Portal", 128f, 440f, subPaint)
    canvas.drawText("支持离线 OCR 识字、炸词分词、框选提图与扫码", 128f, 520f, subPaint)
    canvas.drawText("主题色值：#0381FE", 128f, 610f, subPaint)

    // Demo card 2: Rich entity card for testing Smart Entities
    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E2433.toInt() }
    canvas.drawRoundRect(RectF(72f, 880f, 1008f, 1620f), 44f, 44f, cardPaint)

    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF2F5FA.toInt()
        textSize = 38f
    }
    val lines = listOf(
        "周末推荐重温诺兰经典科幻《星际穿越》，B站解析 BV1xx411c7mD",
        "约饭地点：上海市浦东新区陆家嘴环路1000号国金中心",
        "顺丰快递单号：SF1428579988123（预计明天送达）",
        "联系手机：13800138000 · 官网 https://www.samsung.com.cn",
        "Galaxy AI makes everyday mobile workflows effortless."
    )
    val blocks = mutableListOf<ScreenTextBlock>()
    lines.forEachIndexed { idx, line ->
        val y = 980f + idx * 124f
        canvas.drawText(line.take(28), 116f, y, bodyPaint)
        if (line.length > 28) {
            canvas.drawText(line.substring(28), 116f, y + 48f, bodyPaint)
        }
        blocks += ScreenTextBlock(
            id = "demo_block_$idx",
            text = line,
            bounds = Rect(100, (y - 46).toInt(), 980, (y + 62).toInt()),
            source = TextSource.ACCESSIBILITY
        )
    }
    blocks += ScreenTextBlock(
        id = "demo_poster_text",
        text = "星门 Galaxy Portal 体验海报 主题色值 #0381FE",
        bounds = Rect(110, 300, 960, 640),
        source = TextSource.ACCESSIBILITY
    )

    val snapshot = PortalSnapshot(
        id = PortalSessionStore.nextId(),
        capturedAtMs = System.currentTimeMillis(),
        sourcePackage = context.packageName,
        screenWidth = width,
        screenHeight = height,
        screenshot = bitmap,
        accessibilityBlocks = blocks,
        imageRegions = listOf(
            ImageRegion(
                id = "demo_poster_img",
                bounds = Rect(72, 220, 1008, 820),
                label = "体验海报图"
            )
        ),
        secureBlocked = false,
        isDemo = true
    )

    PortalSessionStore.setSnapshot(snapshot)
    val intent = Intent(context, PortalOverlayActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
    context.startActivity(intent)
}
