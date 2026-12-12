package com.galaxyportal.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.galaxyportal.app.data.PortalSessionStore
import com.galaxyportal.app.data.PortalSnapshot
import com.galaxyportal.app.data.ScreenTextBlock
import com.galaxyportal.app.data.TextSource

/**
 * Allows sharing any photo or text from WeChat / Gallery / Xiaohongshu / Browser directly
 * into Galaxy Portal without taking a screenshot, plus Android's system text selection menu
 * ("星门传送门" via ACTION_PROCESS_TEXT).
 */
class ShareIntakeActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val incoming = intent
        when (incoming?.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = incoming.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
                if (selected.isNotEmpty()) {
                    launchWithText(selected)
                } else {
                    finishQuietly()
                }
            }

            Intent.ACTION_SEND -> {
                val type = incoming.type.orEmpty()
                when {
                    type.startsWith("image/") -> {
                        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            incoming.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            incoming.getParcelableExtra(Intent.EXTRA_STREAM)
                        }
                        if (uri != null) {
                            launchWithSharedImage(uri)
                        } else {
                            Toast.makeText(this, "无法读取分享的图片", Toast.LENGTH_SHORT).show()
                            finishQuietly()
                        }
                    }

                    type.startsWith("text/") -> {
                        val sharedText = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                        if (sharedText.isNotEmpty()) {
                            launchWithText(sharedText)
                        } else {
                            finishQuietly()
                        }
                    }

                    else -> finishQuietly()
                }
            }

            else -> finishQuietly()
        }
    }

    private fun launchWithText(text: String) {
        val snapshot = PortalSnapshot(
            id = PortalSessionStore.nextId(),
            capturedAtMs = System.currentTimeMillis(),
            sourcePackage = "shared.text",
            screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(1),
            screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(1),
            screenshot = null,
            accessibilityBlocks = listOf(
                ScreenTextBlock(
                    id = "shared_text_0",
                    text = text,
                    bounds = Rect(0, 0, 100, 100),
                    source = TextSource.ACCESSIBILITY
                )
            ),
            imageRegions = emptyList(),
            secureBlocked = false
        )
        openOverlay(snapshot)
    }

    private fun launchWithSharedImage(uri: Uri) {
        val bitmap = decodeSafeBitmap(uri)
        if (bitmap == null) {
            Toast.makeText(this, "图片解码失败", Toast.LENGTH_SHORT).show()
            finishQuietly()
            return
        }

        val snapshot = PortalSnapshot(
            id = PortalSessionStore.nextId(),
            capturedAtMs = System.currentTimeMillis(),
            sourcePackage = "shared.image",
            screenWidth = bitmap.width,
            screenHeight = bitmap.height,
            screenshot = bitmap,
            accessibilityBlocks = emptyList(),
            imageRegions = emptyList(),
            secureBlocked = false
        )
        openOverlay(snapshot)
    }

    private fun decodeSafeBitmap(uri: Uri): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxDim = 2400
                val w = info.size.width
                val h = info.size.height
                if (w > maxDim || h > maxDim) {
                    val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
                    decoder.setTargetSize(
                        (w * ratio).toInt().coerceAtLeast(1),
                        (h * ratio).toInt().coerceAtLeast(1)
                    )
                }
            }
        }.getOrElse {
            runCatching {
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
        }
    }

    private fun openOverlay(snapshot: PortalSnapshot) {
        PortalSessionStore.setSnapshot(snapshot)
        val overlayIntent = Intent(this, PortalOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        }
        startActivity(overlayIntent)
        finishQuietly()
    }

    private fun finishQuietly() {
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
