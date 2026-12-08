package com.ios27.island.pixel

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pixelPreferences by preferencesDataStore(name = "pixel_matrix_settings")

enum class PixelDisplayMode(val label: String) {
    GLASS("Liquid Glass"), HYBRID("Glass + Pixel"), FULL_PIXEL("Dot Matrix")
}

enum class PixelAnimationKind(val label: String) {
    EQUALIZER("Pixel equalizer"),
    CHARGE_FILL("Charge fill"),
    MATRIX_RAIN("Matrix rain"),
    WAVEFORM("Voice waveform"),
    FIREWORKS("Pixel burst"),
    DITHER("Dither dissolve"),
    SCANLINE("CRT scanline"),
    RIPPLE("Dot-matrix ripple"),
    WEATHER("Pixel weather"),
    DNA_HELIX("DNA helix"),
    SONAR("Sonar radar"),
    ECG("Pixel heartbeat / ECG"),
    SKYLINE("City skyline equalizer"),
    STARFIELD("Warp-speed starfield"),
    OCEAN_TIDE("Pixel ocean tide"),
    SPECTROGRAM("Frequency spectrogram"),
    HEARTBEAT("Pulsing pixel heart"),
    TESLA_ARC("Tesla coil arc"),
    SOLAR_GRID("Solar charging grid"),
    VOLUME_STEPS("Volume staircase"),
    MORSE("Morse code ticker"),
    THOUGHT_BUBBLE("Thought bubble"),
    NAVIGATION("8-bit navigation arrow"),
    WI_FI_PULSE("Wi-Fi signal pulse"),
    BATTERY_SHIELD("Energy shield"),
    PIXEL_SNAKE("Pixel snake"),
    CHECKERBOARD("Checkerboard transition")
}

data class PixelThemeConfig(
    val displayMode: PixelDisplayMode = PixelDisplayMode.HYBRID,
    val cellSizeDp: Int = 3,
    val cellGapDp: Int = 1,
    val autoAdaptive: Boolean = true,
    val animation: PixelAnimationKind = PixelAnimationKind.EQUALIZER
)

class PixelThemeRepository(private val context: Context) {
    val config: Flow<PixelThemeConfig> = context.pixelPreferences.data.map { prefs ->
        PixelThemeConfig(
            displayMode = prefs[stringPreferencesKey("display_mode")]
                ?.let { value -> runCatching { PixelDisplayMode.valueOf(value) }.getOrNull() }
                ?: PixelDisplayMode.HYBRID,
            cellSizeDp = (prefs[intPreferencesKey("cell_size_dp")] ?: 3).coerceIn(2, 4),
            cellGapDp = (prefs[intPreferencesKey("cell_gap_dp")] ?: 1).coerceIn(0, 2),
            autoAdaptive = prefs[booleanPreferencesKey("auto_adaptive")] ?: true,
            animation = prefs[stringPreferencesKey("animation")]
                ?.let { value -> runCatching { PixelAnimationKind.valueOf(value) }.getOrNull() }
                ?: PixelAnimationKind.EQUALIZER
        )
    }

    suspend fun setDisplayMode(value: PixelDisplayMode) = context.pixelPreferences.edit {
        it[stringPreferencesKey("display_mode")] = value.name
    }

    suspend fun setCellSize(value: Int) = context.pixelPreferences.edit {
        it[intPreferencesKey("cell_size_dp")] = value.coerceIn(2, 4)
    }

    suspend fun setAutoAdaptive(value: Boolean) = context.pixelPreferences.edit {
        it[booleanPreferencesKey("auto_adaptive")] = value
    }

    suspend fun setAnimation(value: PixelAnimationKind) = context.pixelPreferences.edit {
        it[stringPreferencesKey("animation")] = value.name
    }
}
