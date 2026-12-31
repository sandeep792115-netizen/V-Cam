package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.camera.AspectRatioOption
import com.example.camera.FlashMode
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.LivePhotoMode
import com.example.camera.QualityPreset
import com.example.camera.TimerOption
import com.example.camera.VolumeKeyBehavior
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VCamSettings(
    val onboardingComplete: Boolean = false,
    val qualityPreset: QualityPreset = QualityPreset.MAXIMUM,
    val preferredPhotoWidth: Int = 0, // 0 = highest hardware supported
    val preferredPhotoHeight: Int = 0,
    val preferredVideoWidth: Int = 0, // 0 = highest hardware supported
    val preferredVideoHeight: Int = 0,
    val preferredVideoFps: Int = 30,
    val defaultAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val defaultFlashMode: FlashMode = FlashMode.OFF,
    val defaultHdrMode: HdrMode = HdrMode.AUTO,
    val livePhotoMode: LivePhotoMode = LivePhotoMode.OFF,
    val livePhotoDurationMs: Int = 2000,
    val livePhotoAudio: Boolean = false,
    val recordVideoAudio: Boolean = true,
    val videoStabilization: Boolean = true,
    val enableRawCapture: Boolean = false,
    val defaultFrontCamera: Boolean = false,
    val mirrorSelfie: Boolean = true,
    val screenFlashSelfie: Boolean = true,
    val watermarkEnabled: Boolean = false,
    val dateWatermark: Boolean = true,
    val geotagEnabled: Boolean = false,
    val gridMode: GridMode = GridMode.RULE_OF_THIRDS,
    val timerOption: TimerOption = TimerOption.OFF,
    val showHorizonLevel: Boolean = true,
    val showHistogram: Boolean = false,
    val showCameraInfoOverlay: Boolean = true,
    val minimalInterface: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val shutterSoundEnabled: Boolean = true,
    val volumeKeyBehavior: VolumeKeyBehavior = VolumeKeyBehavior.SHUTTER,
    val reducedAnimations: Boolean = false,
    val saveAlbumName: String = "V-CAM",
    val portraitBlurStrength: Float = 0.45f,
    val timeLapseIntervalSeconds: Int = 2,
    val accentGoldHex: Long = 0xFFC7A66A
)

class SettingsManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("vcam_settings_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<VCamSettings> = _settings.asStateFlow()

    private fun load(): VCamSettings = VCamSettings(
        onboardingComplete = prefs.getBoolean("onboarding_complete", false),
        qualityPreset = enumValueOrDefault(prefs.getString("quality_preset", null), QualityPreset.MAXIMUM),
        preferredPhotoWidth = prefs.getInt("photo_w", 0),
        preferredPhotoHeight = prefs.getInt("photo_h", 0),
        preferredVideoWidth = prefs.getInt("video_w", 0),
        preferredVideoHeight = prefs.getInt("video_h", 0),
        preferredVideoFps = prefs.getInt("video_fps", 30),
        defaultAspectRatio = enumValueOrDefault(prefs.getString("aspect_ratio", null), AspectRatioOption.RATIO_4_3),
        defaultFlashMode = enumValueOrDefault(prefs.getString("flash_mode", null), FlashMode.OFF),
        defaultHdrMode = enumValueOrDefault(prefs.getString("hdr_mode", null), HdrMode.AUTO),
        livePhotoMode = enumValueOrDefault(prefs.getString("live_photo_mode", null), LivePhotoMode.OFF),
        livePhotoDurationMs = prefs.getInt("live_duration_ms", 2000).coerceIn(1500, 3000),
        livePhotoAudio = prefs.getBoolean("live_audio", false),
        recordVideoAudio = prefs.getBoolean("video_audio", true),
        videoStabilization = prefs.getBoolean("video_stab", true),
        enableRawCapture = prefs.getBoolean("enable_raw", false),
        defaultFrontCamera = prefs.getBoolean("default_front", false),
        mirrorSelfie = prefs.getBoolean("mirror_selfie", true),
        screenFlashSelfie = prefs.getBoolean("screen_flash", true),
        watermarkEnabled = prefs.getBoolean("watermark", false),
        dateWatermark = prefs.getBoolean("date_watermark", true),
        geotagEnabled = prefs.getBoolean("geotag", false),
        gridMode = enumValueOrDefault(prefs.getString("grid_mode", null), GridMode.RULE_OF_THIRDS),
        timerOption = enumValueOrDefault(prefs.getString("timer_opt", null), TimerOption.OFF),
        showHorizonLevel = prefs.getBoolean("show_level", true),
        showHistogram = prefs.getBoolean("show_hist", false),
        showCameraInfoOverlay = prefs.getBoolean("show_info", true),
        minimalInterface = prefs.getBoolean("minimal_ui", false),
        hapticsEnabled = prefs.getBoolean("haptics", true),
        shutterSoundEnabled = prefs.getBoolean("shutter_sound", true),
        volumeKeyBehavior = enumValueOrDefault(prefs.getString("vol_key", null), VolumeKeyBehavior.SHUTTER),
        reducedAnimations = prefs.getBoolean("reduced_anim", false),
        saveAlbumName = prefs.getString("album_name", "V-CAM")?.takeIf { it.isNotBlank() } ?: "V-CAM",
        portraitBlurStrength = prefs.getFloat("portrait_blur", 0.45f).coerceIn(0f, 1f),
        timeLapseIntervalSeconds = prefs.getInt("tl_interval", 2).coerceIn(1, 30),
        accentGoldHex = prefs.getLong("accent_hex", 0xFFC7A66A)
    )

    fun update(transform: (VCamSettings) -> VCamSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        persist(next)
    }

    private fun persist(s: VCamSettings) {
        prefs.edit()
            .putBoolean("onboarding_complete", s.onboardingComplete)
            .putString("quality_preset", s.qualityPreset.name)
            .putInt("photo_w", s.preferredPhotoWidth)
            .putInt("photo_h", s.preferredPhotoHeight)
            .putInt("video_w", s.preferredVideoWidth)
            .putInt("video_h", s.preferredVideoHeight)
            .putInt("video_fps", s.preferredVideoFps)
            .putString("aspect_ratio", s.defaultAspectRatio.name)
            .putString("flash_mode", s.defaultFlashMode.name)
            .putString("hdr_mode", s.defaultHdrMode.name)
            .putString("live_photo_mode", s.livePhotoMode.name)
            .putInt("live_duration_ms", s.livePhotoDurationMs)
            .putBoolean("live_audio", s.livePhotoAudio)
            .putBoolean("video_audio", s.recordVideoAudio)
            .putBoolean("video_stab", s.videoStabilization)
            .putBoolean("enable_raw", s.enableRawCapture)
            .putBoolean("default_front", s.defaultFrontCamera)
            .putBoolean("mirror_selfie", s.mirrorSelfie)
            .putBoolean("screen_flash", s.screenFlashSelfie)
            .putBoolean("watermark", s.watermarkEnabled)
            .putBoolean("date_watermark", s.dateWatermark)
            .putBoolean("geotag", s.geotagEnabled)
            .putString("grid_mode", s.gridMode.name)
            .putString("timer_opt", s.timerOption.name)
            .putBoolean("show_level", s.showHorizonLevel)
            .putBoolean("show_hist", s.showHistogram)
            .putBoolean("show_info", s.showCameraInfoOverlay)
            .putBoolean("minimal_ui", s.minimalInterface)
            .putBoolean("haptics", s.hapticsEnabled)
            .putBoolean("shutter_sound", s.shutterSoundEnabled)
            .putString("vol_key", s.volumeKeyBehavior.name)
            .putBoolean("reduced_anim", s.reducedAnimations)
            .putString("album_name", s.saveAlbumName)
            .putFloat("portrait_blur", s.portraitBlurStrength)
            .putInt("tl_interval", s.timeLapseIntervalSeconds)
            .putLong("accent_hex", s.accentGoldHex)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, default: T): T {
        if (value == null) return default
        return runCatching { enumValueOf<T>(value) }.getOrDefault(default)
    }
}
