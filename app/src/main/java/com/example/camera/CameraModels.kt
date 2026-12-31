package com.example.camera

import android.util.Range
import android.util.Size

enum class CameraMode(val label: String, val shortLabel: String) {
    NIGHT("Night", "NIGHT"),
    PORTRAIT("Portrait", "PORTRAIT"),
    PHOTO("Photo", "PHOTO"),
    VIDEO("Video", "VIDEO"),
    PRO("Pro", "PRO"),
    PANORAMA("Panorama", "PANO"),
    TIMELAPSE("Time-Lapse", "T-LAPSE"),
    SLOW_MOTION("Slow Motion", "SLO-MO")
}

enum class FlashMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On"),
    TORCH("Torch")
}

enum class HdrMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On")
}

enum class LivePhotoMode(val label: String) {
    OFF("Off"),
    AUTO("Auto"),
    ON("On")
}

enum class AspectRatioOption(val label: String, val ratioWidth: Int, val ratioHeight: Int) {
    RATIO_4_3("4:3", 4, 3),
    RATIO_16_9("16:9", 16, 9),
    RATIO_1_1("1:1", 1, 1),
    FULL("FULL", 9, 20);

    val ratioValue: Float get() = ratioWidth.toFloat() / ratioHeight.toFloat()
}

enum class GridMode(val label: String) {
    OFF("Off"),
    RULE_OF_THIRDS("3×3"),
    GRID_4X4("4×4"),
    GOLDEN_RATIO("Golden"),
    GOLDEN_SPIRAL("Spiral"),
    CROSSHAIR("Center"),
    SAFE_FRAME("Safe")
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Off"),
    SEC_3(3, "3s"),
    SEC_5(5, "5s"),
    SEC_10(10, "10s")
}

enum class QualityPreset(val label: String, val jpegQuality: Int, val bitrateMultiplier: Float) {
    MAXIMUM("Maximum", 98, 1.0f),
    HIGH("High", 92, 0.78f),
    STANDARD("Standard", 85, 0.55f),
    CUSTOM("Custom", 95, 0.85f)
}

enum class WhiteBalanceOption(val label: String, val awbMode: Int) {
    AUTO("AWB", 1),
    DAYLIGHT("Day", 5),
    CLOUDY("Cloud", 6),
    SHADE("Shade", 8),
    INCANDESCENT("Tung", 2),
    FLUORESCENT("Fluor", 3)
}

enum class VolumeKeyBehavior(val label: String) {
    SHUTTER("Shutter"),
    ZOOM("Zoom"),
    SYSTEM("Volume")
}

data class HighSpeedConfig(
    val size: Size,
    val fps: Int
) {
    val label: String get() = "${size.width}×${size.height} @ ${fps}fps"
}

data class CameraCapabilities(
    val cameraId: String,
    val isFrontFacing: Boolean,
    val sensorOrientation: Int,
    val hardwareLevel: Int,
    val hardwareLevelLabel: String,
    val jpegSizes: List<Size>,
    val videoSizes: List<Size>,
    val previewSizes: List<Size>,
    val fpsRanges: List<Range<Int>>,
    val highSpeedConfigs: List<HighSpeedConfig>,
    val hasFlash: Boolean,
    val hasOpticalStabilization: Boolean,
    val hasDigitalStabilization: Boolean,
    val hasRawSupport: Boolean,
    val hasDepthSupport: Boolean,
    val hasNightSceneMode: Boolean,
    val hasHdrSceneMode: Boolean,
    val hasPortraitSceneMode: Boolean,
    val hasManualSensor: Boolean,
    val hasManualPostProcessing: Boolean,
    val maxDigitalZoom: Float,
    val exposureCompRange: Range<Int>,
    val exposureCompStep: Float,
    val isoRange: Range<Int>?,
    val exposureTimeRangeNs: Range<Long>?,
    val minFocusDistance: Float,
    val supportedAwbModes: List<Int>,
    val supportedAfModes: List<Int>,
    val supportsLivePhotoConcurrent: Boolean,
    val physicalSizeMm: String
) {
    val maxJpegSize: Size? get() = jpegSizes.firstOrNull()
    val maxVideoSize: Size? get() = videoSizes.firstOrNull()
    val maxMegapixels: Float
        get() {
            val s = maxJpegSize ?: return 0f
            return (s.width.toLong() * s.height.toLong()) / 1_000_000f
        }
}

data class FocusIndicatorState(
    val xFraction: Float,
    val yFraction: Float,
    val isLocked: Boolean = false,
    val isFocused: Boolean = false,
    val visible: Boolean = false,
    val timestampMs: Long = 0L
)

data class CameraTelemetry(
    val iso: Int = 0,
    val shutterSpeedNs: Long = 0L,
    val exposureEv: Float = 0f,
    val zoomRatio: Float = 1.0f,
    val whiteBalanceLabel: String = "AWB",
    val focusDistanceDiopters: Float = 0f,
    val afLocked: Boolean = false,
    val aeLocked: Boolean = false,
    val fps: Int = 30,
    val activeResolutionLabel: String = "",
    val histogramBins: FloatArray = FloatArray(32)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CameraTelemetry) return false
        return iso == other.iso &&
            shutterSpeedNs == other.shutterSpeedNs &&
            exposureEv == other.exposureEv &&
            zoomRatio == other.zoomRatio &&
            whiteBalanceLabel == other.whiteBalanceLabel &&
            focusDistanceDiopters == other.focusDistanceDiopters &&
            afLocked == other.afLocked &&
            aeLocked == other.aeLocked &&
            fps == other.fps &&
            activeResolutionLabel == other.activeResolutionLabel &&
            histogramBins.contentEquals(other.histogramBins)
    }

    override fun hashCode(): Int {
        var result = iso
        result = 31 * result + shutterSpeedNs.hashCode()
        result = 31 * result + exposureEv.hashCode()
        result = 31 * result + zoomRatio.hashCode()
        result = 31 * result + whiteBalanceLabel.hashCode()
        result = 31 * result + focusDistanceDiopters.hashCode()
        result = 31 * result + afLocked.hashCode()
        result = 31 * result + aeLocked.hashCode()
        result = 31 * result + fps
        result = 31 * result + activeResolutionLabel.hashCode()
        result = 31 * result + histogramBins.contentHashCode()
        return result
    }
}

data class ProManualState(
    val iso: Int? = null,
    val shutterSpeedNs: Long? = null,
    val focusDistance: Float? = null,
    val whiteBalance: WhiteBalanceOption = WhiteBalanceOption.AUTO,
    val evIndex: Int = 0
)

data class VideoRecordingState(
    val isRecording: Boolean = false,
    val isPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val isMuted: Boolean = false
)

data class NightCaptureState(
    val isCapturing: Boolean = false,
    val progress: Float = 0f,
    val framesCaptured: Int = 0,
    val totalFrames: Int = 3,
    val guidanceText: String = "Hold steady for sharper low-light capture"
)

data class PanoramaState(
    val isCapturing: Boolean = false,
    val framesCaptured: Int = 0,
    val maxFrames: Int = 6,
    val progress: Float = 0f,
    val guidanceText: String = "Pan slowly to the right",
    val alignmentOffsetDeg: Float = 0f,
    val isStitching: Boolean = false
)

data class TimeLapseState(
    val isRecording: Boolean = false,
    val intervalSeconds: Int = 2,
    val outputFps: Int = 30,
    val framesCaptured: Int = 0,
    val elapsedMs: Long = 0L
)
