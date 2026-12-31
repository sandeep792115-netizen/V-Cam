package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.MediaRecorder
import android.os.Build
import android.util.Range
import android.util.Size

/**
 * Inspects real Camera2 hardware characteristics dynamically at runtime.
 * Never fabricates or hardcodes sensor specifications.
 */
object DeviceCapabilityDetector {

    fun detectAllCameras(context: Context): List<CameraCapabilities> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return emptyList()
        return runCatching {
            manager.cameraIdList.mapNotNull { id ->
                runCatching { buildCapabilities(manager, id) }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }

    private fun buildCapabilities(manager: CameraManager, cameraId: String): CameraCapabilities {
        val chars = manager.getCameraCharacteristics(cameraId)
        val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
        val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT
        val sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
        val hwLevel = chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            ?: CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY

        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = streamMap?.getOutputSizes(ImageFormat.JPEG)
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            ?: emptyList()
        val videoSizes = streamMap?.getOutputSizes(MediaRecorder::class.java)
            ?.filter { it.width >= 640 && it.height >= 480 }
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            ?: emptyList()
        val previewSizes = streamMap?.getOutputSizes(SurfaceTexture::class.java)
            ?.sortedByDescending { it.width.toLong() * it.height.toLong() }
            ?: emptyList()

        val fpsRanges = chars.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            ?.toList()
            ?.sortedWith(compareByDescending<Range<Int>> { it.upper }.thenByDescending { it.lower })
            ?: emptyList()

        val capabilitiesArray = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val hasRaw = capabilitiesArray.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
        val hasDepth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            capabilitiesArray.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT)
        } else false
        val hasManualSensor = capabilitiesArray.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        )
        val hasManualPost = capabilitiesArray.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING
        )
        val hasHighSpeed = capabilitiesArray.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_CONSTRAINED_HIGH_SPEED_VIDEO
        )

        val highSpeedConfigs = if (hasHighSpeed && streamMap != null) {
            buildList {
                streamMap.highSpeedVideoSizes.forEach { size ->
                    streamMap.getHighSpeedVideoFpsRangesFor(size).forEach { range ->
                        if (range.upper >= 60) {
                            add(HighSpeedConfig(size, range.upper))
                        }
                    }
                }
            }.distinctBy { "${it.size.width}x${it.size.height}@${it.fps}" }
                .sortedWith(compareByDescending<HighSpeedConfig> { it.fps }.thenByDescending { it.size.width * it.size.height })
        } else emptyList()

        val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val hasOis = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
        val dvsModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val hasDvs = dvsModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        val sceneModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES) ?: IntArray(0)
        val hasNight = sceneModes.contains(CameraMetadata.CONTROL_SCENE_MODE_NIGHT)
        val hasHdr = sceneModes.contains(CameraMetadata.CONTROL_SCENE_MODE_HDR)
        val hasPortrait = sceneModes.contains(CameraMetadata.CONTROL_SCENE_MODE_PORTRAIT)

        val maxZoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper
                ?: chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM)
                ?: 1f
        } else {
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
        }.coerceAtLeast(1f)

        val evRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: Range(0, 0)
        val evStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0f

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expTimeRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocusDistance = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)?.toList() ?: emptyList()
        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.toList() ?: emptyList()

        val physicalSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val physicalSizeMm = if (physicalSize != null) {
            String.format("%.2f × %.2f mm", physicalSize.width, physicalSize.height)
        } else "Unavailable"

        // Conservative check: LIMITED/FULL/LEVEL_3 can usually sustain preview + JPEG + MediaRecorder
        // LEGACY hardware (common on entry-level phones) falls back to sequential still + motion clip.
        val supportsConcurrentLive = hwLevel != CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY

        return CameraCapabilities(
            cameraId = cameraId,
            isFrontFacing = isFront,
            sensorOrientation = sensorOrientation,
            hardwareLevel = hwLevel,
            hardwareLevelLabel = hardwareLevelName(hwLevel),
            jpegSizes = jpegSizes,
            videoSizes = videoSizes,
            previewSizes = previewSizes,
            fpsRanges = fpsRanges,
            highSpeedConfigs = highSpeedConfigs,
            hasFlash = hasFlash,
            hasOpticalStabilization = hasOis,
            hasDigitalStabilization = hasDvs,
            hasRawSupport = hasRaw,
            hasDepthSupport = hasDepth,
            hasNightSceneMode = hasNight,
            hasHdrSceneMode = hasHdr,
            hasPortraitSceneMode = hasPortrait,
            hasManualSensor = hasManualSensor,
            hasManualPostProcessing = hasManualPost,
            maxDigitalZoom = maxZoom,
            exposureCompRange = evRange,
            exposureCompStep = evStep,
            isoRange = isoRange,
            exposureTimeRangeNs = expTimeRange,
            minFocusDistance = minFocusDistance,
            supportedAwbModes = awbModes,
            supportedAfModes = afModes,
            supportsLivePhotoConcurrent = supportsConcurrentLive,
            physicalSizeMm = physicalSizeMm
        )
    }

    private fun hardwareLevelName(level: Int): String = when (level) {
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
        CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
        else -> "LEGACY"
    }

    fun selectDefaultBackCamera(list: List<CameraCapabilities>): CameraCapabilities? =
        list.firstOrNull { !it.isFrontFacing } ?: list.firstOrNull()

    fun selectDefaultFrontCamera(list: List<CameraCapabilities>): CameraCapabilities? =
        list.firstOrNull { it.isFrontFacing }

    fun pickOptimalPreviewSize(
        previewSizes: List<Size>,
        targetRatio: Float,
        maxWidth: Int = 1280,
        maxHeight: Int = 960
    ): Size {
        if (previewSizes.isEmpty()) return Size(1280, 720)
        // Cap preview resolution modestly to stay ultra-responsive on 2 GB RAM devices
        // while keeping full sensor JPEG resolution untouched for capture!
        val bounded = previewSizes.filter { it.width <= maxWidth && it.height <= maxHeight }
            .ifEmpty { previewSizes }
        return bounded.minByOrNull { size ->
            val ratio = size.width.toFloat() / size.height.toFloat()
            val ratioDiff = kotlin.math.abs(ratio - targetRatio)
            val areaPenalty = if (size.width * size.height < 640 * 480) 1.0f else 0f
            ratioDiff + areaPenalty
        } ?: bounded.first()
    }

    fun pickSizesForAspectRatio(sizes: List<Size>, aspectRatio: AspectRatioOption): List<Size> {
        if (sizes.isEmpty()) return emptyList()
        if (aspectRatio == AspectRatioOption.FULL) return sizes
        val target = aspectRatio.ratioValue
        val matching = sizes.filter {
            val r = it.width.toFloat() / it.height.toFloat()
            val norm = if (r < 1f) 1f / r else r
            val targetNorm = if (target < 1f) 1f / target else target
            kotlin.math.abs(norm - targetNorm) < 0.08f
        }
        return matching.ifEmpty { sizes }
    }

    fun formatShutterSpeed(ns: Long): String {
        if (ns <= 0L) return "AUTO"
        val seconds = ns / 1_000_000_000.0
        return if (seconds >= 0.5) {
            String.format("%.1fs", seconds)
        } else {
            val denom = (1.0 / seconds).toInt().coerceAtLeast(1)
            "1/${denom}s"
        }
    }

    fun formatResolutionLabel(size: Size?): String {
        if (size == null) return "—"
        val mp = (size.width.toLong() * size.height.toLong()) / 1_000_000f
        return if (mp >= 1f) String.format("%.1fMP (%d×%d)", mp, size.width, size.height)
        else "${size.width}×${size.height}"
    }
}
