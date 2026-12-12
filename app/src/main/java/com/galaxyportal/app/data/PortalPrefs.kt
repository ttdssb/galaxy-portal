package com.galaxyportal.app.data

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PortalPrefs {
    private const val PREF_NAME = "galaxy_portal_prefs"

    private const val KEY_EDGE_ENABLED = "edge_enabled"
    private const val KEY_EDGE_SIDE = "edge_side"
    private const val KEY_HANDLE_POS = "handle_pos"
    private const val KEY_HANDLE_HEIGHT = "handle_height"
    private const val KEY_HANDLE_WIDTH = "handle_width"
    private const val KEY_HANDLE_OPACITY = "handle_opacity"
    private const val KEY_HAPTIC = "haptic"
    private const val KEY_HIDE_LANDSCAPE = "hide_landscape"
    private const val KEY_TRIGGER_ALIAS = "trigger_alias"
    private const val KEY_SEGMENT_MODE = "segment_mode"
    private const val KEY_SEARCH_ENGINE = "search_engine"
    private const val KEY_AUTO_QR = "auto_qr"
    private const val KEY_VOLUME_COMBO = "volume_combo"
    private const val KEY_EDGE_PANEL_DELAY = "edge_panel_delay_ms"
    private const val KEY_SHOW_PUNCTUATION = "show_punctuation"
    private const val KEY_AUTO_CLOSE_COPY = "auto_close_copy"
    private const val KEY_MIGRATED_NO_FLOAT_V110 = "migrated_no_float_v110"

    private val _config = MutableStateFlow(PortalConfig())
    val config: StateFlow<PortalConfig> = _config.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = prefs(context)
            _config.value = readConfig(context, prefs)
            initialized = true
        }
    }

    fun get(context: Context): PortalConfig {
        init(context)
        return _config.value
    }

    fun update(context: Context, transform: (PortalConfig) -> PortalConfig) {
        init(context)
        val updated = transform(_config.value)
        _config.value = updated
        saveConfig(prefs(context), updated)
        syncTriggerLauncherAlias(context, updated.showTriggerLauncherIcon)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun readConfig(context: Context, sp: SharedPreferences): PortalConfig {
        val side = runCatching {
            EdgeSide.valueOf(sp.getString(KEY_EDGE_SIDE, EdgeSide.RIGHT.name) ?: EdgeSide.RIGHT.name)
        }.getOrDefault(EdgeSide.RIGHT)

        val segMode = runCatching {
            SegmentMode.valueOf(
                sp.getString(KEY_SEGMENT_MODE, SegmentMode.SMART_WORD.name) ?: SegmentMode.SMART_WORD.name
            )
        }.getOrDefault(SegmentMode.SMART_WORD)

        val aliasActualState = isTriggerAliasEnabled(context)
        val needsV110Migration = !sp.getBoolean(KEY_MIGRATED_NO_FLOAT_V110, false)

        val edgeEnabled = if (needsV110Migration) {
            false
        } else {
            sp.getBoolean(KEY_EDGE_ENABLED, false)
        }
        val showTriggerAlias = if (needsV110Migration) {
            true
        } else {
            sp.getBoolean(KEY_TRIGGER_ALIAS, aliasActualState)
        }

        if (needsV110Migration) {
            sp.edit()
                .putBoolean(KEY_EDGE_ENABLED, edgeEnabled)
                .putBoolean(KEY_TRIGGER_ALIAS, showTriggerAlias)
                .putBoolean(KEY_MIGRATED_NO_FLOAT_V110, true)
                .apply()
            syncTriggerLauncherAlias(context, showTriggerAlias)
        }

        return PortalConfig(
            edgeHandleEnabled = edgeEnabled,
            edgeSide = side,
            handlePositionPercent = sp.getFloat(KEY_HANDLE_POS, 0.52f).coerceIn(0.12f, 0.88f),
            handleHeightDp = sp.getInt(KEY_HANDLE_HEIGHT, 112).coerceIn(64, 200),
            handleWidthDp = sp.getInt(KEY_HANDLE_WIDTH, 18).coerceIn(10, 32),
            handleOpacity = sp.getFloat(KEY_HANDLE_OPACITY, 0.34f).coerceIn(0.05f, 0.90f),
            hapticFeedback = sp.getBoolean(KEY_HAPTIC, true),
            hideHandleInLandscape = sp.getBoolean(KEY_HIDE_LANDSCAPE, true),
            showTriggerLauncherIcon = showTriggerAlias,
            volumeComboTrigger = sp.getBoolean(KEY_VOLUME_COMBO, false),
            edgePanelDelayMs = sp.getInt(KEY_EDGE_PANEL_DELAY, 150).coerceIn(60, 480),
            showPunctuationInBigBang = sp.getBoolean(KEY_SHOW_PUNCTUATION, false),
            autoCloseAfterCopy = sp.getBoolean(KEY_AUTO_CLOSE_COPY, false),
            defaultSegmentMode = segMode,
            defaultSearchEngine = SearchEngine.fromId(sp.getString(KEY_SEARCH_ENGINE, SearchEngine.BAIDU.id)),
            autoScanQrCode = sp.getBoolean(KEY_AUTO_QR, true)
        )
    }

    private fun saveConfig(sp: SharedPreferences, c: PortalConfig) {
        sp.edit()
            .putBoolean(KEY_EDGE_ENABLED, c.edgeHandleEnabled)
            .putString(KEY_EDGE_SIDE, c.edgeSide.name)
            .putFloat(KEY_HANDLE_POS, c.handlePositionPercent)
            .putInt(KEY_HANDLE_HEIGHT, c.handleHeightDp)
            .putInt(KEY_HANDLE_WIDTH, c.handleWidthDp)
            .putFloat(KEY_HANDLE_OPACITY, c.handleOpacity)
            .putBoolean(KEY_HAPTIC, c.hapticFeedback)
            .putBoolean(KEY_HIDE_LANDSCAPE, c.hideHandleInLandscape)
            .putBoolean(KEY_TRIGGER_ALIAS, c.showTriggerLauncherIcon)
            .putBoolean(KEY_VOLUME_COMBO, c.volumeComboTrigger)
            .putInt(KEY_EDGE_PANEL_DELAY, c.edgePanelDelayMs)
            .putBoolean(KEY_SHOW_PUNCTUATION, c.showPunctuationInBigBang)
            .putBoolean(KEY_AUTO_CLOSE_COPY, c.autoCloseAfterCopy)
            .putString(KEY_SEGMENT_MODE, c.defaultSegmentMode.name)
            .putString(KEY_SEARCH_ENGINE, c.defaultSearchEngine.id)
            .putBoolean(KEY_AUTO_QR, c.autoScanQrCode)
            .apply()
    }

    fun isTriggerAliasEnabled(context: Context): Boolean {
        val pm = context.applicationContext.packageManager
        val component = ComponentName(context.applicationContext, "com.galaxyportal.app.TriggerLauncherAlias")
        val state = pm.getComponentEnabledSetting(component)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
    }

    fun syncTriggerLauncherAlias(context: Context, enabled: Boolean) {
        runCatching {
            val pm = context.applicationContext.packageManager
            val component = ComponentName(context.applicationContext, "com.galaxyportal.app.TriggerLauncherAlias")
            val targetState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            if (pm.getComponentEnabledSetting(component) != targetState) {
                pm.setComponentEnabledSetting(
                    component,
                    targetState,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
