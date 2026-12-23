package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.thumbPadDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "thumbpad_preferences"
)

enum class ControlMode {
    TRACKPAD,
    JOYSTICK,
}

enum class TouchpadSize(val diameterDp: Int) {
    SMALL(116),
    MEDIUM(140),
    LARGE(168),
}

enum class Handedness(val defaultNormalizedX: Float, val defaultNormalizedY: Float) {
    LEFT(0.18f, 0.77f),
    RIGHT(0.82f, 0.77f),
}

enum class CursorStyle {
    ARROW,
    PRECISION_RING,
}

data class TouchpadPreferences(
    val isEnabled: Boolean = true,
    val sensitivity: Float = 1.6f,
    val touchpadSize: TouchpadSize = TouchpadSize.MEDIUM,
    val idleOpacity: Float = 0.34f,
    val controlMode: ControlMode = ControlMode.TRACKPAD,
    val handedness: Handedness = Handedness.RIGHT,
    val cursorStyle: CursorStyle = CursorStyle.ARROW,
    val hapticEnabled: Boolean = true,
    val normalizedX: Float = Handedness.RIGHT.defaultNormalizedX,
    val normalizedY: Float = Handedness.RIGHT.defaultNormalizedY,
)

class PreferencesManager private constructor(context: Context) {

    private val dataStore = context.applicationContext.thumbPadDataStore

    private object Keys {
        val IS_ENABLED = booleanPreferencesKey("is_enabled")
        val SENSITIVITY = floatPreferencesKey("sensitivity")
        val TOUCHPAD_SIZE = stringPreferencesKey("touchpad_size")
        val IDLE_OPACITY = floatPreferencesKey("idle_opacity")
        val CONTROL_MODE = stringPreferencesKey("control_mode")
        val HANDEDNESS = stringPreferencesKey("handedness")
        val CURSOR_STYLE = stringPreferencesKey("cursor_style")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val NORMALIZED_X = floatPreferencesKey("normalized_x")
        val NORMALIZED_Y = floatPreferencesKey("normalized_y")
    }

    val preferencesFlow: Flow<TouchpadPreferences> = dataStore.data.map { prefs ->
        val handedness = prefs[Keys.HANDEDNESS]
            ?.let { runCatching { Handedness.valueOf(it) }.getOrNull() }
            ?: Handedness.RIGHT

        TouchpadPreferences(
            isEnabled = prefs[Keys.IS_ENABLED] ?: true,
            sensitivity = (prefs[Keys.SENSITIVITY] ?: 1.6f).coerceIn(0.5f, 3.0f),
            touchpadSize = prefs[Keys.TOUCHPAD_SIZE]
                ?.let { runCatching { TouchpadSize.valueOf(it) }.getOrNull() }
                ?: TouchpadSize.MEDIUM,
            idleOpacity = (prefs[Keys.IDLE_OPACITY] ?: 0.34f).coerceIn(0.15f, 0.85f),
            controlMode = prefs[Keys.CONTROL_MODE]
                ?.let { runCatching { ControlMode.valueOf(it) }.getOrNull() }
                ?: ControlMode.TRACKPAD,
            handedness = handedness,
            cursorStyle = prefs[Keys.CURSOR_STYLE]
                ?.let { runCatching { CursorStyle.valueOf(it) }.getOrNull() }
                ?: CursorStyle.ARROW,
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            normalizedX = (prefs[Keys.NORMALIZED_X] ?: handedness.defaultNormalizedX).coerceIn(0.08f, 0.92f),
            normalizedY = (prefs[Keys.NORMALIZED_Y] ?: handedness.defaultNormalizedY).coerceIn(0.14f, 0.90f),
        )
    }

    suspend fun currentPreferences(): TouchpadPreferences = preferencesFlow.first()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.IS_ENABLED] = enabled }
    }

    suspend fun setSensitivity(value: Float) {
        dataStore.edit { it[Keys.SENSITIVITY] = value.coerceIn(0.5f, 3.0f) }
    }

    suspend fun setTouchpadSize(size: TouchpadSize) {
        dataStore.edit { it[Keys.TOUCHPAD_SIZE] = size.name }
    }

    suspend fun setIdleOpacity(opacity: Float) {
        dataStore.edit { it[Keys.IDLE_OPACITY] = opacity.coerceIn(0.15f, 0.85f) }
    }

    suspend fun setControlMode(mode: ControlMode) {
        dataStore.edit { it[Keys.CONTROL_MODE] = mode.name }
    }

    suspend fun setHandedness(handedness: Handedness) {
        dataStore.edit {
            it[Keys.HANDEDNESS] = handedness.name
            it[Keys.NORMALIZED_X] = handedness.defaultNormalizedX
            it[Keys.NORMALIZED_Y] = handedness.defaultNormalizedY
        }
    }

    suspend fun setCursorStyle(style: CursorStyle) {
        dataStore.edit { it[Keys.CURSOR_STYLE] = style.name }
    }

    suspend fun setHapticEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTIC_ENABLED] = enabled }
    }

    suspend fun setNormalizedPosition(nx: Float, ny: Float) {
        dataStore.edit {
            it[Keys.NORMALIZED_X] = nx.coerceIn(0.08f, 0.92f)
            it[Keys.NORMALIZED_Y] = ny.coerceIn(0.14f, 0.90f)
        }
    }

    companion object {
        @Volatile
        private var instance: PreferencesManager? = null

        fun getInstance(context: Context): PreferencesManager {
            return instance ?: synchronized(this) {
                instance ?: PreferencesManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
