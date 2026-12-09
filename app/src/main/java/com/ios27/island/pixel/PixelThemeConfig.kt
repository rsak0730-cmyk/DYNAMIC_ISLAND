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
    CHECKERBOARD("Checkerboard transition"),
    TETRIS_FILL("Tetris voxel fill"),
    HOURGLASS("Pixel hourglass"),
    SOUNDWAVE_BRIDGE("Soundwave bridge"),
    PIXEL_FLAME("Pixel flame"),
    LAVA_LAMP("Voxel lava lamp"),
    LASER_BEAMS("Pixel laser beams"),
    METRONOME("Pixel metronome"),
    MUSICAL_NOTES("Floating music notes"),
    STADIUM_WAVE("Stadium crowd wave"),
    CAMPFIRE("Pixel campfire"),
    PIANO_ROLL("Piano roll cascade"),
    WIND_TURBINE("Pixel wind turbine"),
    WARP_CORE("Warp core rings"),
    WELDING_SPARKS("Welding sparks"),
    NEON_TUBE("Neon tube fill"),
    CRYSTAL_FREEZE("Ice crystal freeze"),
    QR_ASSEMBLY("QR pixel assembly"),
    SHUTTER("Pixel shutter"),
    DOMINO("Domino chain"),
    ORIGAMI("Pixel origami fold"),
    BLINDS("Pixel blinds reveal"),
    RGB_GLITCH("Chromatic RGB glitch"),
    SMOKE_PUFF("Pixel smoke vanish"),
    PIXEL_HEART("Pixel heart pulse"),
    PACMAN("Pixel chomper"),
    ENVELOPE("Pixel envelope unfold"),
    BAT_SWING("Pixel bat swing"),
    RAINBOW_ECG("Scrolling ECG blip"),
    SUBWOOFER("Pixel subwoofer thump"),
    GUITAR_PLUCK("Pixel guitar string"),
    CITY_RAIN("Pixel rain city"),
    NEON_SIGN("Neon sign flicker"),
    SOLAR_WAVE("Solar shimmer wave"),
    FUEL_RODS("Nuclear fuel rods"),
    POWER_GEMS("Arcade power gems"),
    VOLTMETER("Retro voltmeter"),
    HYDRO_OVERFLOW("Hydroelectric overflow"),
    EMBER_WINGS("Phoenix ember wings"),
    SHIELD_HEX("Pixel hex shield"),
    TYPEWRITER("Pixel typewriter"),
    PAPER_PLANE("Pixel paper plane"),
    NEURAL_SYNAPSE("Neural firing synapses"),
    SONIC_BOOM("Pixel sonic boom"),
    SPEECH_BRICKS("Speech-to-text bricks"),
    ENCRYPTION_LOCK("Encryption tumbler"),
    TRAIN_MILESTONE("Pixel train milestone"),
    FLASHLIGHT_BEAM("Flashlight beam"),
    CASSETTE_EJECT("Cassette eject"),
    GRAVITY_SAND("Gravity sand timer"),
    POWER_DIMMING("Power-down dimming grid"),
    HOTSPOT_BEACON("Hotspot beacon rings"),
    CLIPBOARD_MAGNET("Clipboard magnet snap"),
    DND_MOON("DND moon and stars"),
    AIRPLANE_TAKEOFF("Pixel airplane takeoff"),
    USB_TEETH("USB interlocking teeth"),
    CPU_HEATMAP("CPU core heatmap"),
    RAM_DEFRAG("RAM defrag blocks"),
    BUBBLE_LEVEL("Pixel bubble level"),
    ROTATE_CUBE("Auto-rotate pixel cube"),
    NFC_RIPPLE("NFC tap ripple"),
    BIOMETRIC_SCAN("Biometric ridge scan"),
    ZIPPER("Pixel zipper unfold"),
    BARN_DOOR("Sliding barn-door reveal"),
    MITOSIS("Pixel mitosis split"),
    SPRING_COIL("Pixel spring coil"),
    MAGNET_FUSION("Magnet snap-together"),
    MOSAIC_AMBIENT("Mosaic ambient shuffle"),
    DUAL_PORTAL("Dual-portal warp"),
    PAC_MAZE("Pac-maze pathfinder"),
    SATELLITE_ORBIT("Satellite orbit relay"),
    LIGHTHOUSE("Pixel lighthouse sweep"),
    TRAFFIC_LIGHT("Pixel traffic light"),
    PIXEL_TAFFY("Pixel taffy stretch"),
    HEART_SHIELD_BAR("Heart and shield bar"),
    ENVELOPE_TICKER("LED envelope ticker"),
    BATTERY_WINGS("Battery phoenix wings"),
    WIND_TURBINE_BLADES("Wind turbine blades"),
    WATERFALL_SPECTRUM("Frequency waterfall"),
    KALEIDOSCOPE("Pixel kaleidoscope"),
    VU_METER("Boombox VU meter"),
    FIREWORKS_CONFETTI("Fireworks confetti pop"),
    CHARGING_ARC("Charging Tesla arc"),
    MAGMA_COOL("Magma crust cooling"),
    DIGITAL_PUDDLE("Digital puddle fill"),
    SOLAR_PANEL("Solar panel grid"),
    PARACHUTE_DROP("Parachute parcel drop"),
    FOOTSTEPS("Pixel footsteps trail"),
    ODOMETER("Pixel odometer digits"),
    CHECKERED_FLAG("Checkered finish flag"),
    PORTAL_GATE("Warp portal gate"),
    WIFI_TOWER("Wi-Fi tower pulse"),
    CELLULAR_BARS("5G cellular bars"),
    FIREWALL_WALL("Firewall brick wall"),
    SCREENSHOT_SHUTTER("Screenshot shutter blades"),
    SUN_DIAL("Pixel sun dial"),
    VOLUME_STAIRCASE("Volume staircase"),
    PROXIMITY_CURTAIN("Proximity pixel curtain"),
    CURTAIN_PART("Pixel theater curtains"),
    IRIS_APERTURE("Radial iris aperture"),
    TETRIS_LINE_CLEAR("Tetris line-clear flash"),
    ACCORDION("Pixel accordion pleats"),
    VERTICAL_SLATS("Venetian blinds slats")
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
