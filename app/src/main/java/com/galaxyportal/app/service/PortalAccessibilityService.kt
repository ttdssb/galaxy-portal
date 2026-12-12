package com.galaxyportal.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.PortalPrefs
import com.galaxyportal.app.data.PortalSessionStore
import com.galaxyportal.app.data.PortalSnapshot
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.TextSource
import com.galaxyportal.app.ui.PortalOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class PortalAccessibilityService : AccessibilityService() {

    companion object {
        private const val SAMSUNG_EDGE_PANEL_PKG = "com.samsung.android.app.cocktailbarservice"
        private const val SYSTEM_UI_PKG = "com.android.systemui"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        @Volatile
        private var instance: PortalAccessibilityService? = null

        fun isServiceActive(): Boolean = instance != null

        fun requestCapture(delayMs: Long = 240L, waitForSystemPanels: Boolean = true): Boolean {
            val service = instance ?: return false
            service.triggerPortalCapture(delayMs, waitForSystemPanels)
            return true
        }

        fun setHandleTemporarilyHidden(hidden: Boolean) {
            instance?.mainHandler?.post {
                instance?.edgeOverlay?.setTemporarilyHidden(hidden)
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val isCapturing = AtomicBoolean(false)
    private var lastCaptureTimestampMs: Long = 0L

    private var edgeOverlay: EdgeHandleOverlay? = null
    private var volumeUpPressedAtMs: Long = 0L
    private var volumeDownPressedAtMs: Long = 0L
    private var volumeComboConsumed: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isRunning.value = true
        PortalPrefs.init(this)

        edgeOverlay = EdgeHandleOverlay(
            context = this,
            onTrigger = { triggerPortalCapture(delayMs = 55L, waitForSystemPanels = false) },
            onPositionDragged = { newPercent ->
                PortalPrefs.update(this) { it.copy(handlePositionPercent = newPercent) }
            }
        )

        serviceScope.launch {
            PortalPrefs.config.collect { cfg ->
                edgeOverlay?.applyConfig(cfg)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Passive by design: we inspect the window tree strictly on user trigger for zero battery drain.
    }

    override fun onInterrupt() {
        // Required override
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return false
        val cfg = PortalPrefs.config.value
        if (!cfg.volumeComboTrigger) return false

        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }

        val now = System.currentTimeMillis()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (code == KeyEvent.KEYCODE_VOLUME_UP) volumeUpPressedAtMs = now
                if (code == KeyEvent.KEYCODE_VOLUME_DOWN) volumeDownPressedAtMs = now

                val bothRecent = volumeUpPressedAtMs > 0L &&
                    volumeDownPressedAtMs > 0L &&
                    kotlin.math.abs(volumeUpPressedAtMs - volumeDownPressedAtMs) <= 240L

                if (bothRecent && !volumeComboConsumed) {
                    volumeComboConsumed = true
                    performQuickHaptic(cfg.hapticFeedback)
                    triggerPortalCapture(delayMs = 45L, waitForSystemPanels = false)
                    return true
                }
            }

            KeyEvent.ACTION_UP -> {
                if (code == KeyEvent.KEYCODE_VOLUME_UP) volumeUpPressedAtMs = 0L
                if (code == KeyEvent.KEYCODE_VOLUME_DOWN) volumeDownPressedAtMs = 0L
                if (volumeUpPressedAtMs == 0L && volumeDownPressedAtMs == 0L) {
                    val wasConsumed = volumeComboConsumed
                    volumeComboConsumed = false
                    if (wasConsumed) return true
                }
            }
        }
        return false
    }

    private fun performQuickHaptic(enabled: Boolean) {
        if (!enabled) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(VIBRATOR_SERVICE) as Vibrator
            }
            vibrator.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        edgeOverlay?.onConfigurationChanged()
    }

    override fun onDestroy() {
        edgeOverlay?.destroy()
        edgeOverlay = null
        serviceScope.cancel()
        if (instance === this) {
            instance = null
        }
        _isRunning.value = false
        super.onDestroy()
    }

    fun triggerPortalCapture(delayMs: Long, waitForSystemPanels: Boolean = true) {
        if (PortalSessionStore.isOverlayVisible) return
        val now = System.currentTimeMillis()
        if (now - lastCaptureTimestampMs < 1050L) return
        if (!isCapturing.compareAndSet(false, true)) return

        lastCaptureTimestampMs = now
        edgeOverlay?.setTemporarilyHidden(true)

        mainHandler.postDelayed({
            if (waitForSystemPanels) {
                waitUntilEdgePanelAndShadeDismissed(remainingChecks = 14)
            } else {
                performCaptureNow()
            }
        }, delayMs.coerceAtLeast(35L))
    }

    /**
     * When launched from Samsung's built-in Edge Panel (侧屏面板) or Quick Settings shade,
     * waits until the Edge Panel / shade animation finishes sliding away before snapping
     * the screenshot so the underlying app is captured cleanly with zero blur or overlap.
     */
    private fun waitUntilEdgePanelAndShadeDismissed(remainingChecks: Int) {
        if (remainingChecks <= 0 || !isSystemPanelOrTriggerObstructing()) {
            // Crisp settle delay so One UI's background dim/blur fade-out clears cleanly
            mainHandler.postDelayed({ performCaptureNow() }, 55L)
            return
        }
        mainHandler.postDelayed({
            waitUntilEdgePanelAndShadeDismissed(remainingChecks - 1)
        }, 38L)
    }

    private fun isSystemPanelOrTriggerObstructing(): Boolean {
        val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        val rect = Rect()

        for (w in allWindows) {
            val pkg = w.root?.packageName?.toString().orEmpty()
            w.getBoundsInScreen(rect)

            // Samsung Edge Panel open drawer (tiny collapsed edge tab is narrow, open drawer is wide)
            if (pkg == SAMSUNG_EDGE_PANEL_PKG && rect.width() > screenW * 0.16f) {
                return true
            }
            // Our own transparent TriggerActivity while finishing
            if (pkg == packageName && w.isActive) {
                return true
            }
            // Expanded notification shade / Quick Settings panel
            if (pkg == SYSTEM_UI_PKG && rect.height() > screenH * 0.28f && rect.width() > screenW * 0.5f) {
                return true
            }
        }
        return false
    }

    private fun performCaptureNow() {
        val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(1)
        val screenH = resources.displayMetrics.heightPixels.coerceAtLeast(1)
        val (sourcePkg, textBlocks, imageRegions) = collectWindowContent(screenW, screenH)

        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        var bitmap: Bitmap? = null
                        val hb = screenshot.hardwareBuffer
                        try {
                            val wrapped = Bitmap.wrapHardwareBuffer(hb, screenshot.colorSpace)
                            bitmap = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                            wrapped?.recycle()
                        } catch (_: Throwable) {
                            bitmap = null
                        } finally {
                            runCatching { hb.close() }
                        }

                        launchOverlayWithSnapshot(
                            PortalSnapshot(
                                id = PortalSessionStore.nextId(),
                                capturedAtMs = System.currentTimeMillis(),
                                sourcePackage = sourcePkg,
                                screenWidth = bitmap?.width ?: screenW,
                                screenHeight = bitmap?.height ?: screenH,
                                screenshot = bitmap,
                                accessibilityBlocks = textBlocks,
                                imageRegions = imageRegions,
                                secureBlocked = false
                            )
                        )
                    }

                    override fun onFailure(errorCode: Int) {
                        val isSecure = errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW
                        if (isSecure && textBlocks.isEmpty()) {
                            Toast.makeText(
                                this@PortalAccessibilityService,
                                "当前页面为隐私受保护画面，禁止截屏与取字",
                                Toast.LENGTH_SHORT
                            ).show()
                            edgeOverlay?.setTemporarilyHidden(false)
                            isCapturing.set(false)
                            return
                        }

                        if (isSecure) {
                            Toast.makeText(
                                this@PortalAccessibilityService,
                                "当前页面禁止截屏，仅展示界面可读文本",
                                Toast.LENGTH_SHORT
                            ).show()
                        }

                        launchOverlayWithSnapshot(
                            PortalSnapshot(
                                id = PortalSessionStore.nextId(),
                                capturedAtMs = System.currentTimeMillis(),
                                sourcePackage = sourcePkg,
                                screenWidth = screenW,
                                screenHeight = screenH,
                                screenshot = null,
                                accessibilityBlocks = textBlocks,
                                imageRegions = emptyList(),
                                secureBlocked = isSecure
                            )
                        )
                    }
                }
            )
        } catch (_: Throwable) {
            edgeOverlay?.setTemporarilyHidden(false)
            isCapturing.set(false)
            Toast.makeText(this, "截屏调用失败，请重新开启星门无障碍服务", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launchOverlayWithSnapshot(snapshot: PortalSnapshot) {
        PortalSessionStore.setSnapshot(snapshot)
        isCapturing.set(false)

        val intent = Intent(this, PortalOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        runCatching {
            startActivity(intent)
        }.onFailure {
            edgeOverlay?.setTemporarilyHidden(false)
        }
    }

    private data class CollectedWindowData(
        val packageName: String,
        val textBlocks: List<ScreenTextBlock>,
        val imageRegions: List<ImageRegion>
    )

    private fun collectWindowContent(screenW: Int, screenH: Int): CollectedWindowData {
        val textBlocks = mutableListOf<ScreenTextBlock>()
        val imageRegions = mutableListOf<ImageRegion>()
        val seenTexts = hashSetOf<String>()
        var detectedPackage = ""

        val rootCandidates = mutableListOf<AccessibilityNodeInfo>()

        // Prefer active application window(s) and ignore system bars, Samsung Edge Panel & our own overlay
        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        allWindows
            .filter { w ->
                val pkg = w.root?.packageName?.toString().orEmpty()
                w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    pkg != packageName &&
                    pkg != SAMSUNG_EDGE_PANEL_PKG &&
                    pkg != SYSTEM_UI_PKG
            }
            .sortedByDescending { if (it.isActive) 1 else 0 }
            .forEach { w ->
                w.root?.let { rootCandidates += it }
            }

        if (rootCandidates.isEmpty()) {
            rootInActiveWindow?.let { root ->
                val pkg = root.packageName?.toString().orEmpty()
                if (pkg != packageName && pkg != SAMSUNG_EDGE_PANEL_PKG) {
                    rootCandidates += root
                }
            }
        }

        val screenArea = screenW.toLong() * screenH.toLong()
        var textCounter = 0
        var imgCounter = 0

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 28) return
            if (!node.isVisibleToUser) return

            if (detectedPackage.isEmpty()) {
                detectedPackage = node.packageName?.toString().orEmpty()
            }

            val rect = Rect()
            node.getBoundsInScreen(rect)
            val validBounds = rect.width() > 4 && rect.height() > 4 &&
                rect.right > 0 && rect.bottom > 0 && rect.left < screenW && rect.top < screenH

            if (validBounds) {
                val clamped = Rect(
                    rect.left.coerceIn(0, screenW),
                    rect.top.coerceIn(0, screenH),
                    rect.right.coerceIn(0, screenW),
                    rect.bottom.coerceIn(0, screenH)
                )

                val nodeText = node.text?.toString()?.trim().orEmpty()
                val contentDesc = node.contentDescription?.toString()?.trim().orEmpty()
                val rawText = when {
                    nodeText.isNotEmpty() -> nodeText
                    contentDesc.length >= 2 && node.childCount == 0 -> contentDesc
                    else -> ""
                }

                val inSystemChrome = clamped.bottom < (screenH * 0.042f) ||
                    clamped.top > (screenH * 0.955f)

                if (rawText.isNotEmpty() && !inSystemChrome && !isNoiseUiLabel(rawText)) {
                    val key = "${clamped.top / 24}:${rawText}"
                    if (seenTexts.add(key)) {
                        textBlocks += ScreenTextBlock(
                            id = "acc_${textCounter++}",
                            text = rawText,
                            bounds = clamped,
                            source = TextSource.ACCESSIBILITY
                        )
                    }
                }

                val className = node.className?.toString().orEmpty()
                val isImageClass = className.contains("Image", ignoreCase = true) ||
                    className.contains("Drawee", ignoreCase = true) ||
                    className.contains("Photo", ignoreCase = true) ||
                    className.contains("Picture", ignoreCase = true) ||
                    className.contains("SurfaceView", ignoreCase = true)

                val area = clamped.width().toLong() * clamped.height().toLong()
                val areaRatio = area.toFloat() / screenArea.coerceAtLeast(1L).toFloat()
                val minSide = minOf(clamped.width(), clamped.height())

                if (isImageClass && minSide >= 120 && areaRatio in 0.015f..0.94f) {
                    val alreadyCovered = imageRegions.any { existing ->
                        isNearDuplicateRect(existing.bounds, clamped)
                    }
                    if (!alreadyCovered && imageRegions.size < 16) {
                        val label = contentDesc.take(12).ifBlank { "图片 ${imgCounter + 1}" }
                        imageRegions += ImageRegion(
                            id = "img_${imgCounter++}",
                            bounds = clamped,
                            label = label
                        )
                    }
                }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    traverse(child, depth + 1)
                }
            }
        }

        rootCandidates.forEach { root ->
            traverse(root, 0)
        }

        val sortedTexts = textBlocks.sortedWith(
            compareBy<ScreenTextBlock> { it.bounds.top / 48 }.thenBy { it.bounds.left }
        )
        val sortedImages = imageRegions.sortedWith(
            compareByDescending<ImageRegion> { it.bounds.width().toLong() * it.bounds.height().toLong() }
        )

        return CollectedWindowData(
            packageName = detectedPackage,
            textBlocks = sortedTexts,
            imageRegions = sortedImages
        )
    }

    private fun isNoiseUiLabel(text: String): Boolean {
        if (text.length == 1 && !TextSegmenterLike.isMeaningfulSingleChar(text[0])) return true
        return text == "返回" || text == "更多选项" || text == "导航栏" || text == "状态栏"
    }

    private fun isNearDuplicateRect(a: Rect, b: Rect): Boolean {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        if (right <= left || bottom <= top) return false
        val inter = (right - left).toLong() * (bottom - top).toLong()
        val areaA = a.width().toLong() * a.height().toLong()
        val areaB = b.width().toLong() * b.height().toLong()
        val union = (areaA + areaB - inter).coerceAtLeast(1L)
        return inter.toFloat() / union.toFloat() > 0.78f
    }

    private object TextSegmenterLike {
        fun isMeaningfulSingleChar(ch: Char): Boolean {
            return ch.isLetterOrDigit() || ch.code in 0x4E00..0x9FFF
        }
    }
}
