package com.galaxyportal.app.ui

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.galaxyportal.app.data.PortalPrefs
import com.galaxyportal.app.data.PortalSessionStore
import com.galaxyportal.app.service.PortalAccessibilityService
import com.galaxyportal.app.ui.overlay.PortalOverlayScreen
import com.galaxyportal.app.ui.theme.GalaxyPortalTheme

class PortalOverlayActivity : ComponentActivity() {

    private var boundSnapshotId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        PortalPrefs.init(this)
        PortalSessionStore.isOverlayVisible = true

        val initialSnapshot = PortalSessionStore.activeSnapshot.value
        if (initialSnapshot == null) {
            finishQuietly()
            return
        }
        boundSnapshotId = initialSnapshot.id

        setContent {
            GalaxyPortalTheme {
                val snapshot by PortalSessionStore.activeSnapshot.collectAsState()
                val active = snapshot
                if (active != null) {
                    boundSnapshotId = active.id
                    PortalOverlayScreen(
                        snapshot = active,
                        onDismiss = { finishQuietly() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PortalSessionStore.isOverlayVisible = true
        PortalAccessibilityService.setHandleTemporarilyHidden(true)
    }

    override fun onPause() {
        super.onPause()
        PortalSessionStore.isOverlayVisible = false
    }

    override fun onDestroy() {
        PortalSessionStore.isOverlayVisible = false
        PortalAccessibilityService.setHandleTemporarilyHidden(false)
        if (boundSnapshotId != -1L) {
            PortalSessionStore.clearIfMatches(boundSnapshotId)
        }
        super.onDestroy()
    }

    private fun finishQuietly() {
        PortalSessionStore.isOverlayVisible = false
        PortalAccessibilityService.setHandleTemporarilyHidden(false)
        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }
}
