package com.galaxyportal.app.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.galaxyportal.app.data.ImageRegion
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure on-device lightweight visual photo/card region detector.
 * Supplements Accessibility ImageView bounds for WebViews, Xiaohongshu, WeChat articles,
 * Flutter/RN canvases, and browsers where Accessibility does not expose ImageView nodes.
 */
object VisualRegionDetector {

    fun detectPhotoRegions(
        screenshot: Bitmap,
        existingRegions: List<ImageRegion>,
        maxTotalRegions: Int = 12
    ): List<ImageRegion> {
        if (screenshot.isRecycled || screenshot.width < 200 || screenshot.height < 200) {
            return existingRegions
        }

        val thumbW = 160
        val scale = thumbW.toFloat() / screenshot.width.toFloat()
        val thumbH = (screenshot.height * scale).roundToInt().coerceIn(160, 420)
        val thumb = runCatching {
            Bitmap.createScaledBitmap(screenshot, thumbW, thumbH, true)
        }.getOrNull() ?: return existingRegions

        val pixels = IntArray(thumbW * thumbH)
        thumb.getPixels(pixels, 0, thumbW, 0, 0, thumbW, thumbH)
        if (thumb !== screenshot) {
            thumb.recycle()
        }

        // Skip top status bar & bottom navigation bar
        val yStart = (thumbH * 0.06f).roundToInt()
        val yEnd = (thumbH * 0.93f).roundToInt()

        // Estimate dominant page background from left/right 3-pixel vertical margins
        val marginColors = mutableListOf<Int>()
        for (y in yStart until yEnd step 2) {
            marginColors += pixels[y * thumbW + 2]
            marginColors += pixels[y * thumbW + (thumbW - 3)]
        }
        val bgRgb = estimateMedianRgb(marginColors)

        // Score every row for visual "photo richness":
        // photos have dense non-background coverage + rich color/gradient diversity across pixels,
        // whereas plain text rows have low coverage & mostly monochrome ink on flat bg.
        val isPhotoRow = BooleanArray(thumbH)
        for (y in yStart until yEnd) {
            var nonBgCount = 0
            var colorRichCount = 0
            var edgeTransitions = 0
            var prevLuma = -1

            val rowOffset = y * thumbW
            for (x in 4 until thumbW - 4) {
                val c = pixels[rowOffset + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                val distBg = abs(r - bgRgb[0]) + abs(g - bgRgb[1]) + abs(b - bgRgb[2])
                if (distBg > 42) {
                    nonBgCount++
                    val maxCh = maxOf(r, g, b)
                    val minCh = minOf(r, g, b)
                    if (maxCh - minCh > 24 || distBg > 95) {
                        colorRichCount++
                    }
                }
                val luma = (r * 3 + g * 6 + b) / 10
                if (prevLuma >= 0 && abs(luma - prevLuma) in 8..75) {
                    edgeTransitions++
                }
                prevLuma = luma
            }

            val usableW = (thumbW - 8).coerceAtLeast(1)
            val coverage = nonBgCount.toFloat() / usableW
            val richRatio = colorRichCount.toFloat() / usableW
            val smoothGradRatio = edgeTransitions.toFloat() / usableW
            isPhotoRow[y] = (coverage > 0.34f && richRatio > 0.24f) ||
                (coverage > 0.45f && smoothGradRatio > 0.14f)
        }

        // Merge contiguous photo row bands (allowing tiny 3px gaps inside a photo)
        val bands = mutableListOf<IntRange>()
        var bandStart = -1
        var gapCount = 0
        for (y in yStart until yEnd) {
            if (isPhotoRow[y]) {
                if (bandStart == -1) bandStart = y
                gapCount = 0
            } else if (bandStart != -1) {
                gapCount++
                if (gapCount > 3) {
                    val endY = y - gapCount
                    if (endY - bandStart >= (thumbH * 0.085f).roundToInt()) {
                        bands += bandStart..endY
                    }
                    bandStart = -1
                    gapCount = 0
                }
            }
        }
        if (bandStart != -1 && (yEnd - 1 - bandStart) >= (thumbH * 0.085f).roundToInt()) {
            bands += bandStart..(yEnd - 1)
        }

        val results = existingRegions.toMutableList()
        val invX = screenshot.width.toFloat() / thumbW.toFloat()
        val invY = screenshot.height.toFloat() / thumbH.toFloat()
        var visualIdx = 1

        for (band in bands) {
            if (results.size >= maxTotalRegions) break
            // Trim left and right margins inside this band (also handles 2-column Xiaohongshu masonry!)
            val colScores = FloatArray(thumbW)
            val bandH = (band.last - band.first + 1).coerceAtLeast(1)
            for (x in 2 until thumbW - 2) {
                var hits = 0
                for (y in band.first..band.last) {
                    val c = pixels[y * thumbW + x]
                    val distBg = abs(Color.red(c) - bgRgb[0]) +
                        abs(Color.green(c) - bgRgb[1]) +
                        abs(Color.blue(c) - bgRgb[2])
                    if (distBg > 42) hits++
                }
                colScores[x] = hits.toFloat() / bandH
            }

            // Extract 1 or 2 horizontal photo segments inside the band
            val xSegments = extractSegments(colScores, threshold = 0.42f, minLen = (thumbW * 0.28f).roundToInt())
            for (seg in xSegments) {
                if (results.size >= maxTotalRegions) break
                val rect = Rect(
                    (seg.first * invX).roundToInt().coerceIn(0, screenshot.width - 1),
                    (band.first * invY).roundToInt().coerceIn(0, screenshot.height - 1),
                    ((seg.last + 1) * invX).roundToInt().coerceIn(1, screenshot.width),
                    ((band.last + 1) * invY).roundToInt().coerceIn(1, screenshot.height)
                )
                val areaRatio = (rect.width().toLong() * rect.height().toLong()).toFloat() /
                    (screenshot.width.toLong() * screenshot.height.toLong()).coerceAtLeast(1L).toFloat()

                if (rect.width() >= 140 && rect.height() >= 140 && areaRatio in 0.03f..0.88f) {
                    val overlaps = results.any { existing -> iou(existing.bounds, rect) > 0.48f }
                    if (!overlaps) {
                        results += ImageRegion(
                            id = "vis_img_${visualIdx++}",
                            bounds = rect,
                            label = "画面图片 ${visualIdx - 1}"
                        )
                    }
                }
            }
        }

        return results.sortedWith(compareBy<ImageRegion> { it.bounds.top / 120 }.thenBy { it.bounds.left })
    }

    private fun extractSegments(scores: FloatArray, threshold: Float, minLen: Int): List<IntRange> {
        val segments = mutableListOf<IntRange>()
        var start = -1
        var gap = 0
        for (i in scores.indices) {
            if (scores[i] >= threshold) {
                if (start == -1) start = i
                gap = 0
            } else if (start != -1) {
                gap++
                if (gap > 3) {
                    val end = i - gap
                    if (end - start + 1 >= minLen) {
                        segments += start..end
                    }
                    start = -1
                    gap = 0
                }
            }
        }
        if (start != -1 && (scores.lastIndex - start + 1) >= minLen) {
            segments += start..scores.lastIndex
        }
        return segments
    }

    private fun estimateMedianRgb(colors: List<Int>): IntArray {
        if (colors.isEmpty()) return intArrayOf(255, 255, 255)
        val rs = colors.map { Color.red(it) }.sorted()
        val gs = colors.map { Color.green(it) }.sorted()
        val bs = colors.map { Color.blue(it) }.sorted()
        val mid = colors.size / 2
        return intArrayOf(rs[mid], gs[mid], bs[mid])
    }

    private fun iou(a: Rect, b: Rect): Float {
        val left = maxOf(a.left, b.left)
        val top = maxOf(a.top, b.top)
        val right = minOf(a.right, b.right)
        val bottom = minOf(a.bottom, b.bottom)
        if (right <= left || bottom <= top) return 0f
        val inter = (right - left).toLong() * (bottom - top).toLong()
        val areaA = a.width().coerceAtLeast(1).toLong() * a.height().coerceAtLeast(1).toLong()
        val areaB = b.width().coerceAtLeast(1).toLong() * b.height().coerceAtLeast(1).toLong()
        val union = (areaA + areaB - inter).coerceAtLeast(1L)
        return inter.toFloat() / union.toFloat()
    }
}
