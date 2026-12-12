package com.galaxyportal.app.ui

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.galaxyportal.app.service.PortalAccessibilityService

/**
 * Transparent zero-UI entry Activity designed for:
 * - Samsung One Hand Operation+ gestures ("启动应用程序 -> 星门触发" or Shortcut)
 * - Samsung Edge Panel (侧屏面板)
 * - Samsung Modes & Routines (模式与日常程序)
 * - Quick Settings Tile & App Shortcuts
 */
class TriggerActivity : Activity() {

    companion object {
        const val ACTION_TRIGGER_PORTAL = "com.galaxyportal.app.ACTION_TRIGGER_PORTAL"
        const val EXTRA_DELAY_MS = "extra_delay_ms"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val configuredDelay = com.galaxyportal.app.data.PortalPrefs.get(this).edgePanelDelayMs.toLong()
        val delayMs = intent?.getLongExtra(EXTRA_DELAY_MS, configuredDelay) ?: configuredDelay
        if (PortalAccessibilityService.isServiceActive()) {
            PortalAccessibilityService.requestCapture(
                delayMs = delayMs,
                waitForSystemPanels = true
            )
        } else {
            Toast.makeText(this, "请先在「星门」中开启无障碍服务", Toast.LENGTH_LONG).show()
            val setupIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            startActivity(setupIntent)
        }

        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
