package com.designviewer.app.android

import android.content.Context
import com.designviewer.app.model.AiAssistantProvider
import com.designviewer.app.model.AppLanguage
import com.designviewer.app.model.AppSettings
import com.designviewer.app.model.AppThemeMode
import com.designviewer.app.model.CanvasBackdrop
import com.designviewer.app.model.CustomProfileSnapshot
import com.designviewer.app.model.ScaleCalibration
import com.designviewer.app.model.WorkspaceProfile
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class RecentFileEntry(
    val uriString: String,
    val fileName: String,
    val formatName: String,
    val lastOpenedMs: Long,
    val isPinned: Boolean = false,
    val fileSizeBytes: Long = 0L
)

data class LayerPreset(
    val id: String,
    val name: String,
    val visibleLayerIds: Set<Int>
)

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("designviewer_prefs", Context.MODE_PRIVATE)
    private val secretStore = SecureSecretStore(context)

    private fun migrateLegacySecret(key: String): String {
        if (prefs.contains(key)) {
            val legacy = prefs.getString(key, "").orEmpty()
            if (legacy.isNotBlank()) {
                secretStore.putSecret(key, legacy)
            }
            prefs.edit().remove(key).apply()
            return legacy
        }
        return secretStore.getSecret(key)
    }

    // ---- Settings ----

    fun loadSettings(): AppSettings {
        val theme = AppThemeMode.fromCode(prefs.getString(KEY_THEME, AppThemeMode.DARK.code))
        val followsTheme = prefs.getBoolean(KEY_BACKDROP_FOLLOWS_THEME, true)
        val storedBackdrop = CanvasBackdrop.fromCode(prefs.getString(KEY_BACKDROP, CanvasBackdrop.DARK.code))
        val effectiveBackdrop = if (followsTheme) {
            if (theme == AppThemeMode.DARK) CanvasBackdrop.DARK else CanvasBackdrop.LIGHT
        } else {
            storedBackdrop
        }
        return AppSettings(
            language = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.NL.code)),
            themeMode = theme,
            backdrop = effectiveBackdrop,
            backdropFollowsTheme = followsTheme,
            showGrid = prefs.getBoolean(KEY_SHOW_GRID, false),
            showRulers = prefs.getBoolean(KEY_SHOW_RULERS, false),
            palmRejection = prefs.getBoolean(KEY_PALM_REJECTION, true),
            autoCollapsePanelOnTool = prefs.getBoolean(KEY_AUTO_COLLAPSE_PANEL, true),
            hasSeenQuickGuide = prefs.getBoolean(KEY_HAS_SEEN_GUIDE, false),
            toolRailOnRight = prefs.getBoolean(KEY_TOOL_RAIL_RIGHT, false),
            enableDesktopBridge = prefs.getBoolean(KEY_ENABLE_BRIDGE, false),
            bridgeHostUrl = prefs.getString(KEY_BRIDGE_URL, "").orEmpty(),
            bridgePin = migrateLegacySecret(KEY_BRIDGE_PIN),
            activeProfile = WorkspaceProfile.fromCode(prefs.getString(KEY_ACTIVE_PROFILE, null)),
            autoBackupEnabled = prefs.getBoolean(KEY_AUTO_BACKUP, true),
            lastBackupMs = prefs.getLong(KEY_LAST_BACKUP_MS, 0L),
            aiProvider = AiAssistantProvider.fromCode(prefs.getString(KEY_AI_PROVIDER, null)),
            aiApiKey = migrateLegacySecret(KEY_AI_API_KEY),
            aiModelName = prefs.getString(KEY_AI_MODEL_NAME, "gemini-4-hydrogen").orEmpty().ifBlank { "gemini-4-hydrogen" },
            aiCustomEndpoint = prefs.getString(KEY_AI_CUSTOM_ENDPOINT, "").orEmpty()
        )
    }

    fun saveSettings(settings: AppSettings) {
        secretStore.putSecret(KEY_BRIDGE_PIN, settings.bridgePin)
        secretStore.putSecret(KEY_AI_API_KEY, settings.aiApiKey)
        prefs.edit()
            .putString(KEY_LANGUAGE, settings.language.code)
            .putString(KEY_THEME, settings.themeMode.code)
            .putString(KEY_BACKDROP, settings.backdrop.code)
            .putBoolean(KEY_BACKDROP_FOLLOWS_THEME, settings.backdropFollowsTheme)
            .putBoolean(KEY_SHOW_GRID, settings.showGrid)
            .putBoolean(KEY_SHOW_RULERS, settings.showRulers)
            .putBoolean(KEY_PALM_REJECTION, settings.palmRejection)
            .putBoolean(KEY_AUTO_COLLAPSE_PANEL, settings.autoCollapsePanelOnTool)
            .putBoolean(KEY_HAS_SEEN_GUIDE, settings.hasSeenQuickGuide)
            .putBoolean(KEY_TOOL_RAIL_RIGHT, settings.toolRailOnRight)
            .putBoolean(KEY_ENABLE_BRIDGE, settings.enableDesktopBridge)
            .putString(KEY_BRIDGE_URL, settings.bridgeHostUrl)
            .remove(KEY_BRIDGE_PIN)
            .putString(KEY_ACTIVE_PROFILE, settings.activeProfile.code)
            .putBoolean(KEY_AUTO_BACKUP, settings.autoBackupEnabled)
            .putLong(KEY_LAST_BACKUP_MS, settings.lastBackupMs)
            .putString(KEY_AI_PROVIDER, settings.aiProvider.code)
            .remove(KEY_AI_API_KEY)
            .putString(KEY_AI_MODEL_NAME, settings.aiModelName)
            .putString(KEY_AI_CUSTOM_ENDPOINT, settings.aiCustomEndpoint)
            .apply()
    }

    fun saveCustomProfile(settings: AppSettings) {
        val obj = JSONObject().apply {
            put("theme", settings.themeMode.code)
            put("backdrop", settings.backdrop.code)
            put("follow", settings.backdropFollowsTheme)
            put("grid", settings.showGrid)
            put("rulers", settings.showRulers)
            put("palm", settings.palmRejection)
            put("railRight", settings.toolRailOnRight)
        }
        prefs.edit().putString(KEY_CUSTOM_PROFILE_JSON, obj.toString()).apply()
    }

    fun loadCustomProfile(): CustomProfileSnapshot? {
        val raw = prefs.getString(KEY_CUSTOM_PROFILE_JSON, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            CustomProfileSnapshot(
                themeMode = AppThemeMode.fromCode(obj.optString("theme")),
                backdrop = CanvasBackdrop.fromCode(obj.optString("backdrop")),
                backdropFollowsTheme = obj.optBoolean("follow", true),
                showGrid = obj.optBoolean("grid", false),
                showRulers = obj.optBoolean("rulers", false),
                palmRejection = obj.optBoolean("palm", true),
                toolRailOnRight = obj.optBoolean("railRight", false)
            )
        }.getOrNull()
    }

    // ---- Recent & Pinned Files ----

    fun getRecentFiles(): List<RecentFileEntry> {
        val raw = prefs.getString(KEY_RECENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<RecentFileEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    RecentFileEntry(
                        uriString = obj.getString("uri"),
                        fileName = obj.getString("name"),
                        formatName = obj.optString("format", "FILE"),
                        lastOpenedMs = obj.optLong("ts", 0L),
                        isPinned = obj.optBoolean("pinned", false),
                        fileSizeBytes = obj.optLong("size", 0L)
                    )
                )
            }
            list.sortedWith(compareByDescending<RecentFileEntry> { it.isPinned }.thenByDescending { it.lastOpenedMs })
        }.getOrDefault(emptyList())
    }

    fun recordRecentFile(
        uriString: String,
        fileName: String,
        formatName: String,
        fileSizeBytes: Long = 0L
    ): List<RecentFileEntry> {
        val current = getRecentFiles().toMutableList()
        val existing = current.firstOrNull { it.uriString == uriString }
        current.removeAll { it.uriString == uriString }
        current.add(
            0,
            RecentFileEntry(
                uriString = uriString,
                fileName = fileName,
                formatName = formatName,
                lastOpenedMs = System.currentTimeMillis(),
                isPinned = existing?.isPinned ?: false,
                fileSizeBytes = if (fileSizeBytes > 0L) fileSizeBytes else (existing?.fileSizeBytes ?: 0L)
            )
        )
        val trimmed = current
            .sortedWith(compareByDescending<RecentFileEntry> { it.isPinned }.thenByDescending { it.lastOpenedMs })
            .take(24)
        persistRecents(trimmed)
        return trimmed
    }

    fun togglePinRecent(uriString: String): List<RecentFileEntry> {
        val updated = getRecentFiles().map { entry ->
            if (entry.uriString == uriString) entry.copy(isPinned = !entry.isPinned) else entry
        }.sortedWith(compareByDescending<RecentFileEntry> { it.isPinned }.thenByDescending { it.lastOpenedMs })
        persistRecents(updated)
        return updated
    }

    fun removeRecent(uriString: String): List<RecentFileEntry> {
        val updated = getRecentFiles().filterNot { it.uriString == uriString }
        persistRecents(updated)
        return updated
    }

    fun clearUnpinnedRecentFiles(): List<RecentFileEntry> {
        val current = getRecentFiles()
        val pinnedOnly = current.filter { it.isPinned }
        val updated = if (pinnedOnly.size == current.size) emptyList() else pinnedOnly
        persistRecents(updated)
        return updated
    }

    private fun persistRecents(entries: List<RecentFileEntry>) {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("uri", e.uriString)
                    put("name", e.fileName)
                    put("format", e.formatName)
                    put("ts", e.lastOpenedMs)
                    put("pinned", e.isPinned)
                    put("size", e.fileSizeBytes)
                }
            )
        }
        prefs.edit().putString(KEY_RECENTS, arr.toString()).apply()
    }

    // ---- Per-Document Layer Presets ----

    fun getPresetsForFile(fileName: String): List<LayerPreset> {
        val raw = prefs.getString(KEY_PRESETS_PREFIX + fileName, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<LayerPreset>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val idsArr = obj.getJSONArray("ids")
                val ids = HashSet<Int>(idsArr.length())
                for (j in 0 until idsArr.length()) {
                    ids.add(idsArr.getInt(j))
                }
                list.add(
                    LayerPreset(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        visibleLayerIds = ids
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    fun savePreset(fileName: String, presetName: String, visibleLayerIds: Set<Int>): List<LayerPreset> {
        val current = getPresetsForFile(fileName).toMutableList()
        current.add(
            LayerPreset(
                id = UUID.randomUUID().toString(),
                name = presetName.trim(),
                visibleLayerIds = visibleLayerIds
            )
        )
        persistPresets(fileName, current)
        return current
    }

    fun deletePreset(fileName: String, presetId: String): List<LayerPreset> {
        val updated = getPresetsForFile(fileName).filterNot { it.id == presetId }
        persistPresets(fileName, updated)
        return updated
    }

    private fun persistPresets(fileName: String, presets: List<LayerPreset>) {
        val arr = JSONArray()
        for (p in presets) {
            val idsArr = JSONArray()
            p.visibleLayerIds.sorted().forEach { idsArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("ids", idsArr)
                }
            )
        }
        prefs.edit().putString(KEY_PRESETS_PREFIX + fileName, arr.toString()).apply()
    }

    // ---- Per-Document Scale Calibration (docId-based) ----

    fun getCalibrationForDocId(docId: String): ScaleCalibration? {
        val raw = prefs.getString(KEY_CALIBRATION_PREFIX + docId, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val normPerUnit = obj.getDouble("normPerUnit").toFloat()
            if (normPerUnit <= 0f) return null
            ScaleCalibration(
                normDistancePerUnit = normPerUnit,
                unitLabel = obj.optString("unit", "m"),
                scaleRatio = if (obj.has("ratio") && !obj.isNull("ratio")) obj.getInt("ratio") else null,
                sourceLabel = if (obj.has("source") && !obj.isNull("source")) obj.optString("source") else null
            )
        }.getOrNull()
    }

    fun saveCalibrationForDocId(docId: String, calibration: ScaleCalibration?) {
        val key = KEY_CALIBRATION_PREFIX + docId
        if (calibration == null) {
            prefs.edit().remove(key).apply()
            return
        }
        val obj = JSONObject().apply {
            put("normPerUnit", calibration.normDistancePerUnit.toDouble())
            put("unit", calibration.unitLabel)
            calibration.scaleRatio?.let { put("ratio", it) }
            calibration.sourceLabel?.let { put("source", it) }
        }
        prefs.edit().putString(key, obj.toString()).apply()
    }

    // Legacy: Keep for backward compatibility during migration
    fun getCalibrationForFile(fileName: String): ScaleCalibration? {
        return getCalibrationForDocId(fileName)
    }

    fun saveCalibrationForFile(fileName: String, calibration: ScaleCalibration?) {
        saveCalibrationForDocId(fileName, calibration)
    }

    companion object {
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_THEME = "app_theme"
        private const val KEY_BACKDROP = "canvas_backdrop"
        private const val KEY_BACKDROP_FOLLOWS_THEME = "backdrop_follows_theme"
        private const val KEY_SHOW_GRID = "show_grid"
        private const val KEY_SHOW_RULERS = "show_rulers"
        private const val KEY_PALM_REJECTION = "palm_rejection"
        private const val KEY_AUTO_COLLAPSE_PANEL = "auto_collapse_panel_on_tool"
        private const val KEY_HAS_SEEN_GUIDE = "has_seen_quick_guide"
        private const val KEY_TOOL_RAIL_RIGHT = "tool_rail_on_right"
        private const val KEY_ENABLE_BRIDGE = "enable_desktop_bridge"
        private const val KEY_BRIDGE_URL = "bridge_host_url"
        private const val KEY_BRIDGE_PIN = "bridge_pin"
        private const val KEY_ACTIVE_PROFILE = "active_workspace_profile"
        private const val KEY_AUTO_BACKUP = "auto_backup_enabled"
        private const val KEY_LAST_BACKUP_MS = "last_backup_ms"
        private const val KEY_AI_PROVIDER = "ai_assistant_provider"
        private const val KEY_AI_API_KEY = "ai_assistant_api_key"
        private const val KEY_AI_MODEL_NAME = "ai_assistant_model_name"
        private const val KEY_AI_CUSTOM_ENDPOINT = "ai_assistant_custom_endpoint"
        private const val KEY_CUSTOM_PROFILE_JSON = "custom_workspace_profile_json"
        private const val KEY_RECENTS = "recent_files_json"
        private const val KEY_PRESETS_PREFIX = "layer_presets_"
        private const val KEY_CALIBRATION_PREFIX = "scale_calibration_"
    }
}
