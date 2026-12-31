package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.util.Size
import android.view.Surface
import android.view.TextureView
import com.example.data.MediaStorageManager
import com.example.data.VideoDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

data class CapturedPhotoPayload(
    val jpegBytes: ByteArray,
    val width: Int,
    val height: Int,
    val iso: Int,
    val shutterSpeedNs: Long,
    val exposureEv: Float,
    val orientationDegrees: Int,
    val motionClipFile: File? = null,
    val motionDurationMs: Long = 0L
)

/**
 * Core native Android Camera2 engine running on a dedicated HandlerThread.
 * Zero WebView/JavaScript hardware logic — 100% direct Camera2 control.
 */
class CameraController(
    private val context: Context,
    private val storageManager: MediaStorageManager,
    private val livePhotoEngine: LivePhotoEngine
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val openCloseLock = Semaphore(1)

    private var backgroundThread: HandlerThread? = null
    private var backgroundHandler: Handler? = null

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var imageReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var activeVideoDestination: VideoDestination? = null
    private var textureView: TextureView? = null
    private var previewSize: Size = Size(1280, 720)
    private var sensorArraySize: Rect? = null

    private var currentMode: CameraMode = CameraMode.PHOTO
    private var currentAspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3
    private var currentFlash: FlashMode = FlashMode.OFF
    private var currentHdr: HdrMode = HdrMode.AUTO
    private var currentZoom: Float = 1.0f
    private var currentProState: ProManualState = ProManualState()
    private var currentJpegQuality: Int = 98
    private var activePhotoSize: Size? = null
    private var activeVideoSize: Size? = null
    private var activeVideoFps: Int = 30
    private var stabilizationEnabled: Boolean = true
    private var lastDeviceRotationDeg: Int = 0
    private var pendingCaptureCallback: ((Result<CapturedPhotoPayload>) -> Unit)? = null
    private var lastTelemetryUpdateMs: Long = 0L

    private val _capabilities = MutableStateFlow<List<CameraCapabilities>>(emptyList())
    val capabilities: StateFlow<List<CameraCapabilities>> = _capabilities.asStateFlow()

    private val _activeCapabilities = MutableStateFlow<CameraCapabilities?>(null)
    val activeCapabilities: StateFlow<CameraCapabilities?> = _activeCapabilities.asStateFlow()

    private val _isCameraOpen = MutableStateFlow(false)
    val isCameraOpen: StateFlow<Boolean> = _isCameraOpen.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _telemetry = MutableStateFlow(CameraTelemetry())
    val telemetry: StateFlow<CameraTelemetry> = _telemetry.asStateFlow()

    private val _focusIndicator = MutableStateFlow(FocusIndicatorState(0.5f, 0.5f))
    val focusIndicator: StateFlow<FocusIndicatorState> = _focusIndicator.asStateFlow()

    init {
        val detected = DeviceCapabilityDetector.detectAllCameras(context)
        _capabilities.value = detected
        _activeCapabilities.value = DeviceCapabilityDetector.selectDefaultBackCamera(detected)
    }

    fun startBackgroundThread() {
        if (backgroundThread != null) return
        val thread = HandlerThread("VCamCamera2").apply { start() }
        backgroundThread = thread
        backgroundHandler = Handler(thread.looper)
    }

    fun stopBackgroundThread() {
        backgroundThread?.quitSafely()
        runCatching { backgroundThread?.join(1500) }
        backgroundThread = null
        backgroundHandler = null
    }

    fun attachTextureView(tv: TextureView) {
        textureView = tv
        if (tv.isAvailable) {
            configureTransform(tv.width, tv.height)
            openCameraIfReady()
        } else {
            tv.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                    configureTransform(width, height)
                    openCameraIfReady()
                }
                override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                    configureTransform(width, height)
                }
                override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
            }
        }
    }

    fun clearError() {
        _error.value = null
    }

    fun selectCamera(cameraId: String) {
        val target = _capabilities.value.firstOrNull { it.cameraId == cameraId } ?: return
        if (_activeCapabilities.value?.cameraId == target.cameraId && cameraDevice != null) return
        closeCamera()
        _activeCapabilities.value = target
        currentZoom = 1.0f
        currentProState = ProManualState()
        openCameraIfReady()
    }

    fun switchCameraFacing() {
        val current = _activeCapabilities.value ?: return
        val next = _capabilities.value.firstOrNull { it.isFrontFacing != current.isFrontFacing } ?: return
        selectCamera(next.cameraId)
    }

    fun applyConfig(
        mode: CameraMode,
        aspectRatio: AspectRatioOption,
        flashMode: FlashMode,
        hdrMode: HdrMode,
        jpegQuality: Int,
        preferredPhotoSize: Size?,
        preferredVideoSize: Size?,
        preferredVideoFps: Int,
        stabilization: Boolean
    ) {
        val modeChanged = currentMode != mode
        val ratioChanged = currentAspectRatio != aspectRatio
        val photoSizeChanged = activePhotoSize != preferredPhotoSize
        currentMode = mode
        currentAspectRatio = aspectRatio
        currentFlash = flashMode
        currentHdr = hdrMode
        currentJpegQuality = jpegQuality
        activePhotoSize = preferredPhotoSize
        activeVideoSize = preferredVideoSize
        activeVideoFps = preferredVideoFps
        stabilizationEnabled = stabilization

        if (cameraDevice != null) {
            if (modeChanged || ratioChanged || photoSizeChanged) {
                createPreviewSession()
            } else {
                updateRepeatingRequest()
            }
        }
    }

    fun setZoom(zoom: Float) {
        val max = _activeCapabilities.value?.maxDigitalZoom ?: 1f
        currentZoom = zoom.coerceIn(1.0f, max)
        _telemetry.value = _telemetry.value.copy(zoomRatio = currentZoom)
        updateRepeatingRequest()
    }

    fun setFlashMode(mode: FlashMode) {
        currentFlash = mode
        updateRepeatingRequest()
    }

    fun setHdrMode(mode: HdrMode) {
        currentHdr = mode
        updateRepeatingRequest()
    }

    fun updateProState(state: ProManualState) {
        currentProState = state
        updateRepeatingRequest()
    }

    fun setDeviceRotation(degrees: Int) {
        lastDeviceRotationDeg = degrees
    }

    @SuppressLint("MissingPermission")
    fun openCameraIfReady() {
        val tv = textureView ?: return
        if (!tv.isAvailable) return
        val caps = _activeCapabilities.value ?: run {
            _error.value = "No compatible camera detected on this device."
            return
        }
        startBackgroundThread()
        val handler = backgroundHandler ?: return

        try {
            if (!openCloseLock.tryAcquire(2500, TimeUnit.MILLISECONDS)) {
                _error.value = "Camera busy. Retrying shortly."
                return
            }
            if (cameraDevice != null) {
                openCloseLock.release()
                createPreviewSession()
                return
            }
            val chars = cameraManager.getCameraCharacteristics(caps.cameraId)
            sensorArraySize = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            previewSize = DeviceCapabilityDetector.pickOptimalPreviewSize(
                caps.previewSizes,
                currentAspectRatio.ratioValue
            )
            cameraManager.openCamera(caps.cameraId, stateCallback, handler)
        } catch (e: SecurityException) {
            openCloseLock.release()
            _error.value = "Camera permission is required."
        } catch (e: CameraAccessException) {
            openCloseLock.release()
            _error.value = "Camera unavailable: ${e.reason}"
        } catch (e: Exception) {
            openCloseLock.release()
            _error.value = "Could not open camera: ${e.localizedMessage}"
        }
    }

    fun closeCamera() {
        try {
            openCloseLock.acquire()
            captureSession?.close()
            captureSession = null
            cameraDevice?.close()
            cameraDevice = null
            imageReader?.close()
            imageReader = null
            releaseMediaRecorder()
            livePhotoEngine.releaseRecorder()
            _isCameraOpen.value = false
        } catch (_: InterruptedException) {
            // Ignored
        } finally {
            openCloseLock.release()
        }
    }

    private val stateCallback = object : CameraDevice.StateCallback() {
        override fun onOpened(camera: CameraDevice) {
            openCloseLock.release()
            cameraDevice = camera
            _isCameraOpen.value = true
            _error.value = null
            createPreviewSession()
        }

        override fun onDisconnected(camera: CameraDevice) {
            openCloseLock.release()
            camera.close()
            cameraDevice = null
            _isCameraOpen.value = false
        }

        override fun onError(camera: CameraDevice, error: Int) {
            openCloseLock.release()
            camera.close()
            cameraDevice = null
            _isCameraOpen.value = false
            _error.value = "Camera hardware error ($error). Please try reopening."
        }
    }

    private fun resolveBestJpegSize(caps: CameraCapabilities): Size {
        val ratioCandidates = DeviceCapabilityDetector.pickSizesForAspectRatio(caps.jpegSizes, currentAspectRatio)
        val preferred = activePhotoSize
        return when {
            preferred != null && caps.jpegSizes.contains(preferred) -> preferred
            ratioCandidates.isNotEmpty() -> ratioCandidates.first() // Highest resolution by default!
            caps.maxJpegSize != null -> caps.maxJpegSize!!
            else -> Size(1920, 1080)
        }
    }

    private fun resolveBestVideoSize(caps: CameraCapabilities): Size {
        val preferred = activeVideoSize
        return when {
            preferred != null && caps.videoSizes.contains(preferred) -> preferred
            else -> caps.videoSizes.firstOrNull { it.width <= 1920 && it.height <= 1080 }
                ?: caps.maxVideoSize
                ?: Size(1280, 720)
        }
    }

    private fun createPreviewSession() {
        val device = cameraDevice ?: return
        val tv = textureView ?: return
        val texture = tv.surfaceTexture ?: return
        val caps = _activeCapabilities.value ?: return
        val handler = backgroundHandler ?: return

        runCatching {
            captureSession?.close()
            captureSession = null
            imageReader?.close()

            previewSize = DeviceCapabilityDetector.pickOptimalPreviewSize(
                caps.previewSizes,
                currentAspectRatio.ratioValue
            )
            texture.setDefaultBufferSize(previewSize.width, previewSize.height)
            tv.post { configureTransform(tv.width, tv.height) }

            val previewSurface = Surface(texture)
            val jpegSize = resolveBestJpegSize(caps)
            val reader = ImageReader.newInstance(jpegSize.width, jpegSize.height, ImageFormat.JPEG, 2)
            reader.setOnImageAvailableListener(onImageAvailableListener, handler)
            imageReader = reader

            _telemetry.value = _telemetry.value.copy(
                activeResolutionLabel = "${jpegSize.width}×${jpegSize.height}",
                fps = activeVideoFps
            )

            val template = when (currentMode) {
                CameraMode.VIDEO, CameraMode.TIMELAPSE, CameraMode.SLOW_MOTION -> CameraDevice.TEMPLATE_RECORD
                else -> CameraDevice.TEMPLATE_PREVIEW
            }
            previewRequestBuilder = device.createCaptureRequest(template).apply {
                addTarget(previewSurface)
                applyRequestSettings(this, caps, forStillCapture = false)
            }

            val targets = listOf(previewSurface, reader.surface)
            @Suppress("DEPRECATION")
            device.createCaptureSession(targets, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice == null) return
                    captureSession = session
                    updateRepeatingRequest()
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    _error.value = "Failed to configure camera preview session."
                }
            }, handler)
        }.onFailure {
            _error.value = "Preview setup failed: ${it.localizedMessage}"
        }
    }

    private fun updateRepeatingRequest() {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        val caps = _activeCapabilities.value ?: return
        val handler = backgroundHandler ?: return
        applyRequestSettings(builder, caps, forStillCapture = false)
        runCatching {
            session.setRepeatingRequest(builder.build(), previewCaptureCallback, handler)
        }
    }

    private fun applyRequestSettings(
        builder: CaptureRequest.Builder,
        caps: CameraCapabilities,
        forStillCapture: Boolean
    ) {
        builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

        // Flash / Torch
        if (caps.hasFlash && !caps.isFrontFacing) {
            when (currentFlash) {
                FlashMode.OFF -> {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.AUTO -> {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON_AUTO_FLASH)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
                FlashMode.ON -> {
                    if (forStillCapture) {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                        builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_SINGLE)
                    } else {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON_ALWAYS_FLASH)
                        builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    }
                }
                FlashMode.TORCH -> {
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH)
                }
            }
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
        }

        // Scene mode (HDR / Night / Portrait when genuinely supported)
        when {
            currentMode == CameraMode.NIGHT && caps.hasNightSceneMode -> {
                builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
                builder.set(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_NIGHT)
            }
            currentMode == CameraMode.PORTRAIT && caps.hasPortraitSceneMode -> {
                builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
                builder.set(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_PORTRAIT)
            }
            currentHdr != HdrMode.OFF && caps.hasHdrSceneMode && currentMode == CameraMode.PHOTO -> {
                builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_USE_SCENE_MODE)
                builder.set(CaptureRequest.CONTROL_SCENE_MODE, CameraMetadata.CONTROL_SCENE_MODE_HDR)
            }
        }

        // Pro manual controls (strictly guarded by sensor support!)
        if (currentMode == CameraMode.PRO && caps.hasManualSensor) {
            val iso = currentProState.iso
            val shutter = currentProState.shutterSpeedNs
            if (iso != null || shutter != null) {
                builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                iso?.let {
                    caps.isoRange?.let { range ->
                        builder.set(CaptureRequest.SENSOR_SENSITIVITY, it.coerceIn(range.lower, range.upper))
                    }
                }
                shutter?.let {
                    caps.exposureTimeRangeNs?.let { range ->
                        builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, it.coerceIn(range.lower, range.upper))
                    }
                }
            }
            currentProState.focusDistance?.let { dist ->
                if (caps.minFocusDistance > 0f) {
                    builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                    builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, dist.coerceIn(0f, caps.minFocusDistance))
                }
            }
            val wbMode = currentProState.whiteBalance.awbMode
            if (caps.supportedAwbModes.contains(wbMode)) {
                builder.set(CaptureRequest.CONTROL_AWB_MODE, wbMode)
            }
        } else {
            val afTarget = if (currentMode == CameraMode.VIDEO) {
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            } else {
                CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            }
            if (caps.supportedAfModes.contains(afTarget)) {
                builder.set(CaptureRequest.CONTROL_AF_MODE, afTarget)
            }
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
        }

        // Exposure compensation
        val evRange = caps.exposureCompRange
        val evTarget = currentProState.evIndex.coerceIn(evRange.lower, evRange.upper)
        if (evRange.lower != evRange.upper) {
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evTarget)
        }

        // Stabilization
        if (stabilizationEnabled) {
            if (caps.hasOpticalStabilization) {
                builder.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE, CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)
            } else if (caps.hasDigitalStabilization && currentMode == CameraMode.VIDEO) {
                builder.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE, CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)
            }
        }

        // Zoom (API 30+ CONTROL_ZOOM_RATIO vs legacy SCALER_CROP_REGION for Oreo / Vivo 1807)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoom.coerceIn(1f, caps.maxDigitalZoom))
        } else {
            sensorArraySize?.let { activeRect ->
                val zoom = currentZoom.coerceIn(1f, caps.maxDigitalZoom)
                val cropW = (activeRect.width() / zoom).toInt().coerceAtLeast(1)
                val cropH = (activeRect.height() / zoom).toInt().coerceAtLeast(1)
                val left = (activeRect.width() - cropW) / 2
                val top = (activeRect.height() - cropH) / 2
                builder.set(CaptureRequest.SCALER_CROP_REGION, Rect(left, top, left + cropW, top + cropH))
            }
        }

        if (forStillCapture) {
            builder.set(CaptureRequest.JPEG_QUALITY, currentJpegQuality.coerceIn(75, 100).toByte())
            val orientation = getJpegOrientation(caps, lastDeviceRotationDeg)
            builder.set(CaptureRequest.JPEG_ORIENTATION, orientation)
        }
    }

    private val previewCaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = System.currentTimeMillis()
            if (now - lastTelemetryUpdateMs < 220L) return
            lastTelemetryUpdateMs = now

            val caps = _activeCapabilities.value
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
            val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
            val afState = result.get(CaptureResult.CONTROL_AF_STATE)
            val aeState = result.get(CaptureResult.CONTROL_AE_STATE)
            val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f
            val ev = (currentProState.evIndex * (caps?.exposureCompStep ?: 0f))

            _telemetry.value = _telemetry.value.copy(
                iso = iso,
                shutterSpeedNs = expNs,
                exposureEv = ev,
                zoomRatio = currentZoom,
                focusDistanceDiopters = focusDist,
                whiteBalanceLabel = currentProState.whiteBalance.label,
                afLocked = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED,
                aeLocked = aeState == CaptureResult.CONTROL_AE_STATE_LOCKED
            )
        }
    }

    fun sampleHistogramFromPreview() {
        val tv = textureView ?: return
        if (!tv.isAvailable) return
        val small = runCatching { tv.getBitmap(64, 48) }.getOrNull() ?: return
        val bins = FloatArray(32)
        val pixels = IntArray(small.width * small.height)
        small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
        small.recycle()
        for (px in pixels) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val lum = (0.299f * r + 0.587f * g + 0.114f * b).toInt().coerceIn(0, 255)
            bins[(lum / 8).coerceIn(0, 31)] += 1f
        }
        val maxBin = bins.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        for (i in bins.indices) bins[i] /= maxBin
        _telemetry.value = _telemetry.value.copy(histogramBins = bins)
    }

    fun triggerTapToFocus(normX: Float, normY: Float, lockAfAe: Boolean = false) {
        val session = captureSession ?: return
        val builder = previewRequestBuilder ?: return
        val activeRect = sensorArraySize ?: return
        val handler = backgroundHandler ?: return

        val x = normX.coerceIn(0f, 1f)
        val y = normY.coerceIn(0f, 1f)
        _focusIndicator.value = FocusIndicatorState(
            xFraction = x,
            yFraction = y,
            isLocked = lockAfAe,
            isFocused = false,
            visible = true,
            timestampMs = System.currentTimeMillis()
        )

        val halfSize = (kotlin.math.min(activeRect.width(), activeRect.height()) * 0.08f).toInt().coerceAtLeast(24)
        val cx = (x * activeRect.width()).toInt().coerceIn(halfSize, activeRect.width() - halfSize)
        val cy = (y * activeRect.height()).toInt().coerceIn(halfSize, activeRect.height() - halfSize)
        val meteringRect = MeteringRectangle(
            cx - halfSize, cy - halfSize,
            halfSize * 2, halfSize * 2,
            MeteringRectangle.METERING_WEIGHT_MAX - 1
        )
        builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(meteringRect))
        builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(meteringRect))
        builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
        builder.set(CaptureRequest.CONTROL_AE_LOCK, lockAfAe)

        runCatching {
            session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    _focusIndicator.value = _focusIndicator.value.copy(isFocused = true)
                    builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
                    updateRepeatingRequest()
                }
            }, handler)
        }
    }

    fun captureStillPhoto(
        evOverrideIndex: Int? = null,
        onResult: (Result<CapturedPhotoPayload>) -> Unit
    ) {
        val device = cameraDevice ?: return onResult(Result.failure(IllegalStateException("Camera not open")))
        val session = captureSession ?: return onResult(Result.failure(IllegalStateException("Session not ready")))
        val reader = imageReader ?: return onResult(Result.failure(IllegalStateException("ImageReader not ready")))
        val caps = _activeCapabilities.value ?: return onResult(Result.failure(IllegalStateException("No camera specs")))
        val handler = backgroundHandler ?: return onResult(Result.failure(IllegalStateException("Camera thread stopped")))

        pendingCaptureCallback = onResult

        runCatching {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                applyRequestSettings(this, caps, forStillCapture = true)
                evOverrideIndex?.let {
                    val range = caps.exposureCompRange
                    if (range.lower != range.upper) {
                        set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, it.coerceIn(range.lower, range.upper))
                    }
                }
            }
            session.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: android.hardware.camera2.CaptureFailure
                ) {
                    val cb = pendingCaptureCallback
                    pendingCaptureCallback = null
                    cb?.invoke(Result.failure(RuntimeException("Capture failed (reason ${failure.reason})")))
                }
            }, handler)
        }.onFailure {
            pendingCaptureCallback = null
            onResult(Result.failure(it))
        }
    }

    private val onImageAvailableListener = ImageReader.OnImageAvailableListener { reader ->
        val image = reader.acquireLatestImage() ?: return@OnImageAvailableListener
        val cb = pendingCaptureCallback
        pendingCaptureCallback = null
        try {
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            val snap = _telemetry.value
            val caps = _activeCapabilities.value
            val payload = CapturedPhotoPayload(
                jpegBytes = bytes,
                width = image.width,
                height = image.height,
                iso = snap.iso,
                shutterSpeedNs = snap.shutterSpeedNs,
                exposureEv = snap.exposureEv,
                orientationDegrees = caps?.let { getJpegOrientation(it, lastDeviceRotationDeg) } ?: 0
            )
            cb?.invoke(Result.success(payload))
        } catch (e: Exception) {
            cb?.invoke(Result.failure(e))
        } finally {
            image.close()
        }
    }

    /**
     * Captures a genuine short motion clip (~1.5s–3.0s) paired with the full-res still photo
     * using bounded memory. Runs sequentially on LEGACY devices if concurrent streams fail.
     */
    @Suppress("DEPRECATION")
    fun captureLivePhoto(
        durationMs: Int,
        includeAudio: Boolean,
        onResult: (Result<CapturedPhotoPayload>) -> Unit
    ) {
        val caps = _activeCapabilities.value ?: return onResult(Result.failure(IllegalStateException("No camera")))
        val baseName = LivePhotoEngine.generateBaseFileName()
        val clipFile = livePhotoEngine.createClipFile(baseName)
        val motionSize = caps.videoSizes.firstOrNull { it.width <= 1280 && it.height <= 720 }
            ?: Size(640, 480)
        val orient = getJpegOrientation(caps, lastDeviceRotationDeg)

        // Capture full-resolution still JPEG first, then capture the synchronized short motion clip
        // without lowering still image resolution or overwhelming 2 GB RAM devices.
        captureStillPhoto { stillResult ->
            stillResult.onFailure {
                onResult(Result.failure(it))
            }.onSuccess { payload ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || cameraDevice == null) {
                    onResult(Result.success(payload))
                    return@onSuccess
                }
                val recorder = livePhotoEngine.prepareMotionRecorder(clipFile, motionSize, orient, includeAudio)
                val tv = textureView
                val device = cameraDevice
                val handler = backgroundHandler
                if (recorder == null || tv == null || device == null || handler == null) {
                    onResult(Result.success(payload))
                    return@onSuccess
                }
                runCatching {
                    captureSession?.close()
                    val previewSurface = Surface(tv.surfaceTexture)
                    val recordSurface = recorder.surface
                    val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                        addTarget(previewSurface)
                        addTarget(recordSurface)
                        applyRequestSettings(this, caps, forStillCapture = false)
                    }
                    device.createCaptureSession(
                        listOf(previewSurface, recordSurface),
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(session: CameraCaptureSession) {
                                captureSession = session
                                runCatching { session.setRepeatingRequest(builder.build(), null, handler) }
                                if (livePhotoEngine.startRecording()) {
                                    handler.postDelayed({
                                        val clipResult = livePhotoEngine.stopRecordingAndGetFile()
                                        createPreviewSession()
                                        onResult(
                                            Result.success(
                                                payload.copy(
                                                    motionClipFile = clipResult?.first,
                                                    motionDurationMs = clipResult?.second ?: 0L
                                                )
                                            )
                                        )
                                    }, durationMs.coerceIn(1500, 3000).toLong())
                                } else {
                                    livePhotoEngine.releaseRecorder()
                                    createPreviewSession()
                                    onResult(Result.success(payload))
                                }
                            }

                            override fun onConfigureFailed(session: CameraCaptureSession) {
                                livePhotoEngine.releaseRecorder()
                                createPreviewSession()
                                onResult(Result.success(payload))
                            }
                        },
                        handler
                    )
                }.onFailure {
                    livePhotoEngine.releaseRecorder()
                    createPreviewSession()
                    onResult(Result.success(payload))
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    fun startVideoRecording(
        includeAudio: Boolean,
        isTimeLapse: Boolean = false,
        timeLapseIntervalSec: Int = 2,
        isSlowMotion: Boolean = false,
        highSpeedConfig: HighSpeedConfig? = null,
        bitrateMultiplier: Float = 1.0f,
        onStarted: (VideoDestination) -> Unit,
        onError: (String) -> Unit
    ) {
        val device = cameraDevice ?: return onError("Camera not ready")
        val tv = textureView ?: return onError("Preview not ready")
        val caps = _activeCapabilities.value ?: return onError("Camera specs unavailable")
        val handler = backgroundHandler ?: return onError("Camera thread unavailable")
        val texture = tv.surfaceTexture ?: return onError("Surface unavailable")

        val dest = storageManager.createPendingVideoDestination("V-CAM")
            ?: return onError("Unable to create video file in gallery.")
        activeVideoDestination = dest

        runCatching {
            captureSession?.close()
            captureSession = null

            val targetSize = if (isSlowMotion && highSpeedConfig != null) {
                highSpeedConfig.size
            } else {
                resolveBestVideoSize(caps)
            }
            val fps = if (isSlowMotion && highSpeedConfig != null) highSpeedConfig.fps else activeVideoFps
            val orient = getJpegOrientation(caps, lastDeviceRotationDeg)

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            val recordAudioNow = includeAudio && !isTimeLapse && !isSlowMotion
            if (recordAudioNow) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val pfd = context.contentResolver.openFileDescriptor(dest.uri, "rw")
                    ?: throw IllegalStateException("Cannot open MediaStore descriptor")
                recorder.setOutputFile(pfd.fileDescriptor)
            } else {
                recorder.setOutputFile(dest.file?.absolutePath ?: throw IllegalStateException("Missing file"))
            }

            val baseBitrate = when {
                targetSize.width >= 3840 -> 45_000_000
                targetSize.width >= 1920 -> 18_000_000
                else -> 10_000_000
            }
            recorder.setVideoEncodingBitRate((baseBitrate * bitrateMultiplier).toInt())
            recorder.setVideoFrameRate(fps.coerceAtLeast(24))
            recorder.setVideoSize(targetSize.width, targetSize.height)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (isTimeLapse) {
                recorder.setCaptureRate(1.0 / timeLapseIntervalSec.coerceAtLeast(1))
            }
            if (recordAudioNow) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }
            recorder.setOrientationHint(orient)
            recorder.prepare()
            mediaRecorder = recorder

            texture.setDefaultBufferSize(previewSize.width, previewSize.height)
            val previewSurface = Surface(texture)
            val recorderSurface = recorder.surface

            if (isSlowMotion && highSpeedConfig != null) {
                device.createConstrainedHighSpeedCaptureSession(
                    listOf(previewSurface, recorderSurface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            captureSession = session
                            val hs = session as? CameraConstrainedHighSpeedCaptureSession
                            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                                addTarget(previewSurface)
                                addTarget(recorderSurface)
                                set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
                            }
                            runCatching {
                                val list = hs?.createHighSpeedRequestList(builder.build()) ?: listOf(builder.build())
                                session.setRepeatingBurst(list, null, handler)
                                recorder.start()
                                onStarted(dest)
                            }.onFailure {
                                abortVideoRecording()
                                onError("High-speed recording failed: ${it.localizedMessage}")
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            abortVideoRecording()
                            onError("Device rejected high-speed slow-motion session.")
                        }
                    },
                    handler
                )
            } else {
                val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                    addTarget(previewSurface)
                    addTarget(recorderSurface)
                    applyRequestSettings(this, caps, forStillCapture = false)
                    caps.fpsRanges.firstOrNull { it.upper == fps }?.let {
                        set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it)
                    }
                }
                device.createCaptureSession(
                    listOf(previewSurface, recorderSurface),
                    object : CameraCaptureSession.StateCallback() {
                        override fun onConfigured(session: CameraCaptureSession) {
                            captureSession = session
                            runCatching {
                                session.setRepeatingRequest(builder.build(), null, handler)
                                recorder.start()
                                onStarted(dest)
                            }.onFailure {
                                abortVideoRecording()
                                onError("Recording failed to start: ${it.localizedMessage}")
                            }
                        }

                        override fun onConfigureFailed(session: CameraCaptureSession) {
                            abortVideoRecording()
                            onError("Could not configure video recording session.")
                        }
                    },
                    handler
                )
            }
        }.onFailure {
            abortVideoRecording()
            onError("Video setup error: ${it.localizedMessage}")
        }
    }

    fun pauseVideoRecording(): Boolean = runCatching {
        mediaRecorder?.pause()
        true
    }.getOrDefault(false)

    fun resumeVideoRecording(): Boolean = runCatching {
        mediaRecorder?.resume()
        true
    }.getOrDefault(false)

    fun stopVideoRecording(): Pair<VideoDestination, Long>? {
        val dest = activeVideoDestination ?: return null
        val recorder = mediaRecorder
        activeVideoDestination = null
        mediaRecorder = null
        val ok = runCatching {
            recorder?.stop()
            recorder?.release()
            true
        }.getOrElse {
            runCatching { recorder?.release() }
            false
        }
        createPreviewSession()
        return if (ok) {
            val size = storageManager.finalizeVideoDestination(dest)
            dest to size
        } else {
            storageManager.abortVideoDestination(dest)
            null
        }
    }

    fun abortVideoRecording() {
        val dest = activeVideoDestination
        activeVideoDestination = null
        releaseMediaRecorder()
        dest?.let { storageManager.abortVideoDestination(it) }
        createPreviewSession()
    }

    private fun releaseMediaRecorder() {
        val r = mediaRecorder
        mediaRecorder = null
        if (r != null) {
            runCatching { r.reset() }
            runCatching { r.release() }
        }
    }

    /**
     * Memory-safe multi-frame averaging for Night Mode low-light noise reduction.
     */
    fun blendLowLightFrames(frames: List<ByteArray>, jpegQuality: Int): ByteArray? {
        if (frames.isEmpty()) return null
        if (frames.size == 1) return frames.first()
        val firstOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(frames.first(), 0, frames.first().size, firstOpts)
        val sample = if (firstOpts.outWidth > 3000) 2 else 1
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }

        var acc: Bitmap? = null
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        frames.forEachIndexed { idx, bytes ->
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return@forEachIndexed
            if (idx == 0) {
                acc = bmp.copy(Bitmap.Config.ARGB_8888, true)
                bmp.recycle()
            } else {
                val base = acc
                if (base != null && base.width == bmp.width && base.height == bmp.height) {
                    paint.alpha = (255f / (idx + 1)).toInt().coerceIn(32, 200)
                    Canvas(base).drawBitmap(bmp, 0f, 0f, paint)
                }
                bmp.recycle()
            }
        }
        val finalBmp = acc ?: return frames.first()
        val out = ByteArrayOutputStream()
        finalBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(80, 99), out)
        finalBmp.recycle()
        return out.toByteArray()
    }

    private fun getJpegOrientation(caps: CameraCapabilities, deviceDegrees: Int): Int {
        val sensor = caps.sensorOrientation
        return if (caps.isFrontFacing) {
            (sensor + deviceDegrees) % 360
        } else {
            (sensor - deviceDegrees + 360) % 360
        }
    }

    private fun configureTransform(viewWidth: Int, viewHeight: Int) {
        val tv = textureView ?: return
        if (viewWidth == 0 || viewHeight == 0) return
        val matrix = Matrix()
        val viewRect = RectF(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val bufferRect = RectF(0f, 0f, previewSize.height.toFloat(), previewSize.width.toFloat())
        val centerX = viewRect.centerX()
        val centerY = viewRect.centerY()
        bufferRect.offset(centerX - bufferRect.centerX(), centerY - bufferRect.centerY())
        matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL)
        val scale = maxOf(
            viewHeight.toFloat() / previewSize.height,
            viewWidth.toFloat() / previewSize.width
        )
        matrix.postScale(scale, scale, centerX, centerY)
        tv.setTransform(matrix)
    }
}
