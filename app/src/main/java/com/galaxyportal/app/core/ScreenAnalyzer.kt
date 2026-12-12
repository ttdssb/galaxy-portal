package com.galaxyportal.app.core

import android.graphics.Bitmap
import android.graphics.Rect
import com.galaxyportal.app.data.ImageRegion
import com.galaxyportal.app.data.QrCodeResult
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.TextSource
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class ScreenAnalysisResult(
    val ocrBlocks: List<ScreenTextBlock>,
    val mergedBlocks: List<ScreenTextBlock>,
    val qrCodes: List<QrCodeResult>,
    val imageRegions: List<ImageRegion>
)

object ScreenAnalyzer {

    private const val OCR_MAX_WIDTH_PX = 1080

    private val chineseRecognizer by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    suspend fun analyzeScreen(
        screenshot: Bitmap?,
        accessibilityBlocks: List<ScreenTextBlock>,
        existingImageRegions: List<ImageRegion> = emptyList(),
        scanQr: Boolean = true
    ): ScreenAnalysisResult = withContext(Dispatchers.Default) {
        if (screenshot == null || screenshot.isRecycled) {
            return@withContext ScreenAnalysisResult(
                ocrBlocks = emptyList(),
                mergedBlocks = accessibilityBlocks,
                qrCodes = emptyList(),
                imageRegions = existingImageRegions
            )
        }

        // Downscale 2K+ Samsung screenshots to 1080px wide for ~40% faster OCR & lower peak RAM;
        // full-res screenshot remains untouched for lossless cropping & saving.
        val scale = if (screenshot.width > OCR_MAX_WIDTH_PX) {
            OCR_MAX_WIDTH_PX.toFloat() / screenshot.width.toFloat()
        } else {
            1f
        }
        val workingBitmap = if (scale < 0.99f) {
            val targetW = OCR_MAX_WIDTH_PX
            val targetH = (screenshot.height * scale).roundToInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(screenshot, targetW, targetH, true) }
                .getOrDefault(screenshot)
        } else {
            screenshot
        }
        val invScale = if (workingBitmap !== screenshot) {
            screenshot.width.toFloat() / workingBitmap.width.toFloat()
        } else {
            1f
        }

        try {
            coroutineScope {
                val ocrDeferred = async {
                    recognizeTextBlocksScaled(workingBitmap, invScale, screenshot.width, screenshot.height)
                }
                val qrDeferred = async {
                    if (scanQr) scanBarcodesScaled(workingBitmap, invScale, screenshot.width, screenshot.height)
                    else emptyList()
                }
                val visualRegionsDeferred = async {
                    VisualRegionDetector.detectPhotoRegions(screenshot, existingImageRegions)
                }

                val rawOcrBlocks = ocrDeferred.await()
                val qrCodes = qrDeferred.await()
                val allImages = visualRegionsDeferred.await()

                val cleanOcr = filterSystemBarNoise(rawOcrBlocks, screenshot.height)
                val merged = mergeTextBlocks(accessibilityBlocks, cleanOcr)

                ScreenAnalysisResult(
                    ocrBlocks = cleanOcr,
                    mergedBlocks = merged,
                    qrCodes = qrCodes,
                    imageRegions = allImages
                )
            }
        } finally {
            if (workingBitmap !== screenshot && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    suspend fun recognizeTextBlocks(bitmap: Bitmap): List<ScreenTextBlock> = withContext(Dispatchers.Default) {
        recognizeTextBlocksScaled(bitmap, 1f, bitmap.width, bitmap.height)
    }

    private suspend fun recognizeTextBlocksScaled(
        bitmap: Bitmap,
        invScale: Float,
        fullW: Int,
        fullH: Int
    ): List<ScreenTextBlock> = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = chineseRecognizer.process(image).awaitResult()
        val out = mutableListOf<ScreenTextBlock>()
        result.textBlocks.forEachIndexed { idx, block ->
            val text = block.text.trim()
            val rect = block.boundingBox
            if (text.isNotEmpty() && rect != null) {
                val mapped = Rect(
                    (rect.left * invScale).roundToInt().coerceIn(0, fullW),
                    (rect.top * invScale).roundToInt().coerceIn(0, fullH),
                    (rect.right * invScale).roundToInt().coerceIn(0, fullW),
                    (rect.bottom * invScale).roundToInt().coerceIn(0, fullH)
                )
                out += ScreenTextBlock(
                    id = "ocr_$idx",
                    text = text,
                    bounds = mapped,
                    source = TextSource.OCR
                )
            }
        }
        out.sortedWith(compareBy<ScreenTextBlock> { it.bounds.top / 36 }.thenBy { it.bounds.left })
    }.getOrElse { emptyList() }

    suspend fun recognizePlainText(bitmap: Bitmap): String {
        val blocks = recognizeTextBlocks(bitmap)
        return blocks.joinToString("\n") { it.text }.trim()
    }

    suspend fun scanBarcodes(bitmap: Bitmap): List<QrCodeResult> = withContext(Dispatchers.Default) {
        scanBarcodesScaled(bitmap, 1f, bitmap.width, bitmap.height)
    }

    private suspend fun scanBarcodesScaled(
        bitmap: Bitmap,
        invScale: Float,
        fullW: Int,
        fullH: Int
    ): List<QrCodeResult> = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        val barcodes = barcodeScanner.process(image).awaitResult()
        barcodes.mapNotNull { barcode ->
            val raw = barcode.rawValue?.trim().orEmpty()
            if (raw.isEmpty()) null
            else {
                val mappedRect = barcode.boundingBox?.let { r ->
                    Rect(
                        (r.left * invScale).roundToInt().coerceIn(0, fullW),
                        (r.top * invScale).roundToInt().coerceIn(0, fullH),
                        (r.right * invScale).roundToInt().coerceIn(0, fullW),
                        (r.bottom * invScale).roundToInt().coerceIn(0, fullH)
                    )
                }
                QrCodeResult(
                    rawValue = raw,
                    displayValue = barcode.displayValue?.trim().orEmpty().ifEmpty { raw },
                    formatLabel = formatBarcodeType(barcode.format),
                    bounds = mappedRect
                )
            }
        }
    }.getOrElse { emptyList() }

    /**
     * Filters out system status bar clutter (clock, battery, carrier icons) & bottom nav bar.
     */
    private fun filterSystemBarNoise(blocks: List<ScreenTextBlock>, screenH: Int): List<ScreenTextBlock> {
        if (screenH <= 0) return blocks
        val topCutoff = (screenH * 0.040f).roundToInt()
        val bottomCutoff = (screenH * 0.962f).roundToInt()
        return blocks.filter { b ->
            !(b.bounds.bottom < topCutoff || b.bounds.top > bottomCutoff)
        }
    }

    /**
     * Intelligently merges Accessibility UI text blocks and OCR blocks:
     * - Keeps high-accuracy Accessibility blocks as base (zero OCR typos on native UI text).
     * - Appends OCR blocks that capture image text, posters, memes, WebView canvases, or subtitles
     *   not already covered by Accessibility nodes.
     */
    fun mergeTextBlocks(
        accessibilityBlocks: List<ScreenTextBlock>,
        ocrBlocks: List<ScreenTextBlock>
    ): List<ScreenTextBlock> {
        if (accessibilityBlocks.isEmpty()) return ocrBlocks
        if (ocrBlocks.isEmpty()) return accessibilityBlocks

        val merged = mutableListOf<ScreenTextBlock>()
        val normalizedExisting = mutableListOf<String>()

        accessibilityBlocks.forEach { block ->
            val norm = normalizeForDedup(block.text)
            if (norm.isNotEmpty()) {
                merged += block
                normalizedExisting += norm
            }
        }

        val allAccessibilityNormalized = normalizedExisting.joinToString("")

        ocrBlocks.forEach { ocr ->
            val normOcr = normalizeForDedup(ocr.text)
            if (normOcr.isEmpty()) return@forEach

            val textCovered = normOcr.length >= 2 && (
                normalizedExisting.any {
                    it.contains(normOcr) || (normOcr.contains(it) && overlapRatio(it, normOcr) > 0.72f)
                } || allAccessibilityNormalized.contains(normOcr)
                )

            val spatiallyCovered = accessibilityBlocks.any { acc ->
                val iou = intersectionOverSmaller(acc.bounds, ocr.bounds)
                iou > 0.58f && overlapRatio(normalizeForDedup(acc.text), normOcr) > 0.35f
            }

            if (!textCovered && !spatiallyCovered) {
                merged += ocr
                normalizedExisting += normOcr
            }
        }

        return merged.sortedWith(compareBy<ScreenTextBlock> { it.bounds.top / 48 }.thenBy { it.bounds.left })
    }

    private fun normalizeForDedup(text: String): String =
        text.lowercase().filter { it.isLetterOrDigit() || TextSegmenter.isCjk(it) }

    private fun overlapRatio(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        val setA = a.toSet()
        val setB = b.toSet()
        val common = setA.intersect(setB).size
        return common.toFloat() / minOf(setA.size, setB.size).coerceAtLeast(1)
    }

    private fun intersectionOverSmaller(a: Rect, b: Rect): Float {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        if (right <= left || bottom <= top) return 0f
        val interArea = (right - left).toLong() * (bottom - top).toLong()
        val areaA = a.width().coerceAtLeast(1).toLong() * a.height().coerceAtLeast(1).toLong()
        val areaB = b.width().coerceAtLeast(1).toLong() * b.height().coerceAtLeast(1).toLong()
        val minArea = minOf(areaA, areaB).coerceAtLeast(1L)
        return interArea.toFloat() / minArea.toFloat()
    }

    private fun formatBarcodeType(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "二维码"
        Barcode.FORMAT_DATA_MATRIX -> "DataMatrix码"
        Barcode.FORMAT_AZTEC -> "Aztec码"
        Barcode.FORMAT_PDF417 -> "PDF417码"
        else -> "条形码"
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { ex ->
            if (cont.isActive) cont.resumeWithException(ex)
        }
        addOnCanceledListener {
            if (cont.isActive) cont.cancel()
        }
    }
}
