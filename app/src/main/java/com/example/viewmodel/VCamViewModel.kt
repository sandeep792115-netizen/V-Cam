package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.content.Context
import android.content.pm.PackageManager
import android.Manifest
import android.util.Size
import android.view.TextureView
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.camera.AspectRatioOption
import com.example.camera.CameraCapabilities
import com.example.camera.CameraController
import com.example.camera.CameraMode
import com.example.camera.CameraTelemetry
import com.example.camera.FlashMode
import com.example.camera.FocusIndicatorState
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.HighSpeedConfig
import com.example.camera.LivePhotoEngine
import com.example.camera.LivePhotoMode
import com.example.camera.NightCaptureState
import com.example.camera.PanoramaState
import com.example.camera.PanoramaStitcher
import com.example.camera.ProManualState
import com.example.camera.QualityPreset
import com.example.camera.TimeLapseState
import com.example.camera.TimerOption
import com.example.camera.VideoRecordingState
import com.example.camera.WhiteBalanceOption
import com.example.data.MediaEntryEntity
import com.example.data.MediaRepository
import com.example.data.MediaStorageManager
import com.example.data.SettingsManager
import com.example.data.StorageInfo
import com.example.data.VCamDatabase
import com.example.data.VCamSettings
import com.example.hardware.HapticAndSoundFeedback
import com.example.hardware.OrientationAndLevelSensor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

sealed interface AppScreen {
    data object Splash : AppScreen
    data object Onboarding : AppScreen
    data object Camera : AppScreen
    data object Gallery : AppScreen
    data object Settings : AppScreen
}

class VCamViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    val settingsManager = SettingsManager(context)
    val storageManager = MediaStorageManager(context)
    private val livePhotoEngine = LivePhotoEngine(context)
    private val database = VCamDatabase.getInstance(context)
    val mediaRepository = MediaRepository(database.mediaEntryDao())
    val cameraController = CameraController(context, storageManager, livePhotoEngine)
    val feedback = HapticAndSoundFeedback(context)

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Splash)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    val settings: StateFlow<VCamSettings> = settingsManager.settings
    val allCameras: StateFlow<List<CameraCapabilities>> = cameraController.capabilities
    val activeCamera: StateFlow<CameraCapabilities?> = cameraController.activeCapabilities
    val isCameraOpen: StateFlow<Boolean> = cameraController.isCameraOpen
    val cameraError: StateFlow<String?> = cameraController.error
    val telemetry: StateFlow<CameraTelemetry> = cameraController.telemetry
    val focusIndicator: StateFlow<FocusIndicatorState> = cameraController.focusIndicator

    val allMedia: StateFlow<List<MediaEntryEntity>> = mediaRepository.allMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val latestMedia: StateFlow<MediaEntryEntity?> = mediaRepository.latestMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _currentMode = MutableStateFlow(CameraMode.PHOTO)
    val currentMode: StateFlow<CameraMode> = _currentMode.asStateFlow()

    private val _flashMode = MutableStateFlow(settings.value.defaultFlashMode)
    val flashMode: StateFlow<FlashMode> = _flashMode.asStateFlow()

    private val _hdrMode = MutableStateFlow(settings.value.defaultHdrMode)
    val hdrMode: StateFlow<HdrMode> = _hdrMode.asStateFlow()

    private val _livePhotoMode = MutableStateFlow(settings.value.livePhotoMode)
    val livePhotoMode: StateFlow<LivePhotoMode> = _livePhotoMode.asStateFlow()

    private val _aspectRatio = MutableStateFlow(settings.value.defaultAspectRatio)
    val aspectRatio: StateFlow<AspectRatioOption> = _aspectRatio.asStateFlow()

    private val _gridMode = MutableStateFlow(settings.value.gridMode)
    val gridMode: StateFlow<GridMode> = _gridMode.asStateFlow()

    private val _timerOption = MutableStateFlow(settings.value.timerOption)
    val timerOption: StateFlow<TimerOption> = _timerOption.asStateFlow()

    private val _proState = MutableStateFlow(ProManualState())
    val proState: StateFlow<ProManualState> = _proState.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _captureFlashPulse = MutableStateFlow(false)
    val captureFlashPulse: StateFlow<Boolean> = _captureFlashPulse.asStateFlow()

    private val _screenFlashActive = MutableStateFlow(false)
    val screenFlashActive: StateFlow<Boolean> = _screenFlashActive.asStateFlow()

    private val _countdownRemaining = MutableStateFlow(0)
    val countdownRemaining: StateFlow<Int> = _countdownRemaining.asStateFlow()

    private val _videoState = MutableStateFlow(VideoRecordingState())
    val videoState: StateFlow<VideoRecordingState> = _videoState.asStateFlow()

    private val _nightState = MutableStateFlow(NightCaptureState())
    val nightState: StateFlow<NightCaptureState> = _nightState.asStateFlow()

    private val _panoramaState = MutableStateFlow(PanoramaState())
    val panoramaState: StateFlow<PanoramaState> = _panoramaState.asStateFlow()

    private val _timeLapseState = MutableStateFlow(TimeLapseState(intervalSeconds = settings.value.timeLapseIntervalSeconds))
    val timeLapseState: StateFlow<TimeLapseState> = _timeLapseState.asStateFlow()

    private val _selectedSlowMoConfig = MutableStateFlow<HighSpeedConfig?>(null)
    val selectedSlowMoConfig: StateFlow<HighSpeedConfig?> = _selectedSlowMoConfig.asStateFlow()

    private val _horizonRollDeg = MutableStateFlow(0f)
    val horizonRollDeg: StateFlow<Float> = _horizonRollDeg.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _storageInfo = MutableStateFlow(storageManager.getStorageInfo())
    val storageInfo: StateFlow<StorageInfo> = _storageInfo.asStateFlow()

    private var timerJob: Job? = null
    private var videoTimerJob: Job? = null
    private var histogramJob: Job? = null
    private val panoramaFrames = mutableListOf<Bitmap>()
    private var lastPanoramaYawDeg = 0f

    private val orientationSensor = OrientationAndLevelSensor(
        context = context,
        onRollAngleChanged = { roll ->
            _horizonRollDeg.value = roll
            cameraController.setDeviceRotation(currentOrientationDeg())
        },
        onPanoramaYawDelta = { yaw ->
            if (_panoramaState.value.isCapturing && !_panoramaState.value.isStitching) {
                val delta = yaw - lastPanoramaYawDeg
                _panoramaState.value = _panoramaState.value.copy(
                    alignmentOffsetDeg = delta.coerceIn(-35f, 35f),
                    guidanceText = when {
                        kotlin.math.abs(delta) > 22f -> "Hold steady — capturing frame"
                        delta < -6f -> "Slowly pan right →"
                        else -> "Keep panning smoothly →"
                    }
                )
            }
        }
    )

    init {
        if (settings.value.defaultFrontCamera) {
            allCameras.value.firstOrNull { it.isFrontFacing }?.let {
                cameraController.selectCamera(it.cameraId)
            }
        }
        viewModelScope.launch {
            val refs = mediaRepository.getAllMotionClipPaths()
            livePhotoEngine.cleanupOrphanClips(refs)
        }
    }

    private fun currentOrientationDeg(): Int = orientationSensor.currentDeviceOrientationDegrees

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun onSplashFinished() {
        if (hasCameraPermission() && settings.value.onboardingComplete) {
            _currentScreen.value = AppScreen.Camera
        } else {
            _currentScreen.value = AppScreen.Onboarding
        }
    }

    fun onOnboardingComplete() {
        settingsManager.update { it.copy(onboardingComplete = true) }
        _currentScreen.value = AppScreen.Camera
    }

    fun navigateTo(screen: AppScreen) {
        if (_videoState.value.isRecording && screen != AppScreen.Camera) {
            showBanner("Stop recording before leaving the viewfinder.")
            return
        }
        _currentScreen.value = screen
        if (screen == AppScreen.Settings) {
            refreshStorageInfo()
        }
    }

    fun navigateBack() {
        when (_currentScreen.value) {
            AppScreen.Gallery, AppScreen.Settings -> _currentScreen.value = AppScreen.Camera
            else -> Unit
        }
    }

    fun attachPreview(tv: TextureView) {
        cameraController.attachTextureView(tv)
        syncCameraConfig()
    }

    fun onResumeCamera() {
        if (hasCameraPermission()) {
            orientationSensor.start()
            cameraController.startBackgroundThread()
            cameraController.openCameraIfReady()
            startHistogramLoopIfNeeded()
        }
        refreshStorageInfo()
    }

    fun onPauseCamera() {
        timerJob?.cancel()
        _countdownRemaining.value = 0
        histogramJob?.cancel()
        orientationSensor.stop()
        if (_videoState.value.isRecording || _timeLapseState.value.isRecording) {
            stopVideoOrTimeLapse()
        }
        cameraController.closeCamera()
        cameraController.stopBackgroundThread()
    }

    fun refreshStorageInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _storageInfo.value = storageManager.getStorageInfo()
        }
    }

    private fun startHistogramLoopIfNeeded() {
        histogramJob?.cancel()
        if (!settings.value.showHistogram) return
        histogramJob = viewModelScope.launch {
            while (true) {
                if (_currentScreen.value == AppScreen.Camera && isCameraOpen.value) {
                    cameraController.sampleHistogramFromPreview()
                }
                delay(320)
            }
        }
    }

    fun syncCameraConfig() {
        val s = settings.value
        val photoSize = if (s.preferredPhotoWidth > 0 && s.preferredPhotoHeight > 0) {
            Size(s.preferredPhotoWidth, s.preferredPhotoHeight)
        } else null
        val videoSize = if (s.preferredVideoWidth > 0 && s.preferredVideoHeight > 0) {
            Size(s.preferredVideoWidth, s.preferredVideoHeight)
        } else null
        cameraController.applyConfig(
            mode = _currentMode.value,
            aspectRatio = _aspectRatio.value,
            flashMode = _flashMode.value,
            hdrMode = _hdrMode.value,
            jpegQuality = s.qualityPreset.jpegQuality,
            preferredPhotoSize = photoSize,
            preferredVideoSize = videoSize,
            preferredVideoFps = s.preferredVideoFps,
            stabilization = s.videoStabilization
        )
        startHistogramLoopIfNeeded()
    }

    fun selectMode(mode: CameraMode) {
        if (_videoState.value.isRecording || _timeLapseState.value.isRecording || _isCapturing.value) return
        if (_currentMode.value == mode) return
        feedback.tick(settings.value.hapticsEnabled)
        _currentMode.value = mode
        if (mode == CameraMode.SLOW_MOTION) {
            _selectedSlowMoConfig.value = activeCamera.value?.highSpeedConfigs?.firstOrNull()
        }
        if (mode != CameraMode.PANORAMA) {
            cancelPanorama()
        }
        syncCameraConfig()
    }

    fun cycleFlash() {
        val caps = activeCamera.value
        val next = when {
            caps?.isFrontFacing == true -> if (_flashMode.value == FlashMode.OFF) FlashMode.ON else FlashMode.OFF
            _currentMode.value == CameraMode.VIDEO -> if (_flashMode.value == FlashMode.TORCH) FlashMode.OFF else FlashMode.TORCH
            else -> when (_flashMode.value) {
                FlashMode.OFF -> FlashMode.AUTO
                FlashMode.AUTO -> FlashMode.ON
                FlashMode.ON -> FlashMode.TORCH
                FlashMode.TORCH -> FlashMode.OFF
            }
        }
        feedback.tick(settings.value.hapticsEnabled)
        _flashMode.value = next
        cameraController.setFlashMode(next)
        settingsManager.update { it.copy(defaultFlashMode = next) }
    }

    fun cycleHdr() {
        val next = when (_hdrMode.value) {
            HdrMode.OFF -> HdrMode.AUTO
            HdrMode.AUTO -> HdrMode.ON
            HdrMode.ON -> HdrMode.OFF
        }
        feedback.tick(settings.value.hapticsEnabled)
        _hdrMode.value = next
        cameraController.setHdrMode(next)
        settingsManager.update { it.copy(defaultHdrMode = next) }
    }

    fun cycleLivePhoto() {
        val next = when (_livePhotoMode.value) {
            LivePhotoMode.OFF -> LivePhotoMode.ON
            LivePhotoMode.ON -> LivePhotoMode.AUTO
            LivePhotoMode.AUTO -> LivePhotoMode.OFF
        }
        feedback.tick(settings.value.hapticsEnabled)
        _livePhotoMode.value = next
        settingsManager.update { it.copy(livePhotoMode = next) }
        val note = when (next) {
            LivePhotoMode.ON -> "Live Photo ON (${settings.value.livePhotoDurationMs / 1000f}s motion clip)"
            LivePhotoMode.AUTO -> "Live Photo AUTO"
            LivePhotoMode.OFF -> "Live Photo OFF"
        }
        showBanner(note)
    }

    fun cycleAspectRatio() {
        val values = AspectRatioOption.entries
        val next = values[(values.indexOf(_aspectRatio.value) + 1) % values.size]
        feedback.tick(settings.value.hapticsEnabled)
        _aspectRatio.value = next
        settingsManager.update { it.copy(defaultAspectRatio = next) }
        syncCameraConfig()
    }

    fun cycleGrid() {
        val values = GridMode.entries
        val next = values[(values.indexOf(_gridMode.value) + 1) % values.size]
        feedback.tick(settings.value.hapticsEnabled)
        _gridMode.value = next
        settingsManager.update { it.copy(gridMode = next) }
    }

    fun cycleTimer() {
        val values = TimerOption.entries
        val next = values[(values.indexOf(_timerOption.value) + 1) % values.size]
        feedback.tick(settings.value.hapticsEnabled)
        _timerOption.value = next
        settingsManager.update { it.copy(timerOption = next) }
    }

    fun switchCamera() {
        if (_videoState.value.isRecording || _isCapturing.value) return
        feedback.tick(settings.value.hapticsEnabled)
        cameraController.switchCameraFacing()
        _selectedSlowMoConfig.value = activeCamera.value?.highSpeedConfigs?.firstOrNull()
    }

    fun setZoom(zoom: Float) {
        cameraController.setZoom(zoom)
    }

    fun tapToFocus(normX: Float, normY: Float, lock: Boolean = false) {
        feedback.focusLock(settings.value.hapticsEnabled, settings.value.shutterSoundEnabled && lock)
        cameraController.triggerTapToFocus(normX, normY, lockAfAe = lock)
    }

    fun updateExposureEvIndex(evIndex: Int) {
        val next = _proState.value.copy(evIndex = evIndex)
        _proState.value = next
        cameraController.updateProState(next)
    }

    fun updateProIso(iso: Int?) {
        val next = _proState.value.copy(iso = iso)
        _proState.value = next
        cameraController.updateProState(next)
    }

    fun updateProShutter(shutterNs: Long?) {
        val next = _proState.value.copy(shutterSpeedNs = shutterNs)
        _proState.value = next
        cameraController.updateProState(next)
    }

    fun updateProFocus(distance: Float?) {
        val next = _proState.value.copy(focusDistance = distance)
        _proState.value = next
        cameraController.updateProState(next)
    }

    fun updateProWb(wb: WhiteBalanceOption) {
        feedback.tick(settings.value.hapticsEnabled)
        val next = _proState.value.copy(whiteBalance = wb)
        _proState.value = next
        cameraController.updateProState(next)
    }

    fun updatePortraitBlur(strength: Float) {
        settingsManager.update { it.copy(portraitBlurStrength = strength.coerceIn(0f, 1f)) }
    }

    fun updateTimeLapseInterval(seconds: Int) {
        _timeLapseState.value = _timeLapseState.value.copy(intervalSeconds = seconds)
        settingsManager.update { it.copy(timeLapseIntervalSeconds = seconds) }
    }

    fun selectSlowMoConfig(config: HighSpeedConfig) {
        _selectedSlowMoConfig.value = config
    }

    fun cancelCountdown() {
        timerJob?.cancel()
        _countdownRemaining.value = 0
    }

    fun onShutterPressed() {
        val storage = storageManager.getStorageInfo()
        _storageInfo.value = storage
        if (storage.isCriticallyLow) {
            showBanner("Storage critically low. Free up space to capture.")
            return
        }
        if (storage.isLowStorage) {
            showBanner("Low storage warning (${MediaStorageManager.formatBytes(storage.availableBytes)} free)")
        }

        if (_countdownRemaining.value > 0) {
            cancelCountdown()
            return
        }

        when (_currentMode.value) {
            CameraMode.VIDEO -> {
                if (_videoState.value.isRecording) stopVideoOrTimeLapse() else startVideoRecording()
            }
            CameraMode.TIMELAPSE -> {
                if (_timeLapseState.value.isRecording) stopVideoOrTimeLapse() else startTimeLapse()
            }
            CameraMode.SLOW_MOTION -> {
                if (_videoState.value.isRecording) stopVideoOrTimeLapse() else startSlowMotionRecording()
            }
            CameraMode.PANORAMA -> {
                handlePanoramaShutter()
            }
            else -> {
                val secs = _timerOption.value.seconds
                if (secs > 0) {
                    startCountdownThen { executeStillCapture() }
                } else {
                    executeStillCapture()
                }
            }
        }
    }

    private fun startCountdownThen(action: () -> Unit) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            for (sec in _timerOption.value.seconds downTo 1) {
                _countdownRemaining.value = sec
                feedback.countdownTick(settings.value.hapticsEnabled)
                delay(1000L)
            }
            _countdownRemaining.value = 0
            action()
        }
    }

    private fun executeStillCapture() {
        if (_isCapturing.value) return
        _isCapturing.value = true
        val mode = _currentMode.value
        val s = settings.value
        val caps = activeCamera.value

        if (caps?.isFrontFacing == true && _flashMode.value == FlashMode.ON && s.screenFlashSelfie) {
            _screenFlashActive.value = true
        }

        if (mode == CameraMode.NIGHT) {
            captureNightMultiFrame()
            return
        }

        val liveEnabled = (mode == CameraMode.PHOTO || mode == CameraMode.PORTRAIT) &&
            (_livePhotoMode.value == LivePhotoMode.ON ||
                (_livePhotoMode.value == LivePhotoMode.AUTO && telemetry.value.iso < 800))

        triggerFlashPulse()
        feedback.shutter(s.hapticsEnabled, s.shutterSoundEnabled)

        if (liveEnabled) {
            val useAudio = s.livePhotoAudio && hasAudioPermission()
            cameraController.captureLivePhoto(
                durationMs = s.livePhotoDurationMs,
                includeAudio = useAudio
            ) { result ->
                _screenFlashActive.value = false
                viewModelScope.launch {
                    result.onSuccess { payload ->
                        persistCapturedPhoto(payload, mode, s, caps)
                    }.onFailure {
                        showBanner("Capture failed: ${it.localizedMessage}")
                    }
                    _isCapturing.value = false
                }
            }
        } else {
            cameraController.captureStillPhoto { result ->
                _screenFlashActive.value = false
                viewModelScope.launch {
                    result.onSuccess { payload ->
                        persistCapturedPhoto(payload, mode, s, caps)
                    }.onFailure {
                        showBanner("Capture failed: ${it.localizedMessage}")
                    }
                    _isCapturing.value = false
                }
            }
        }
    }

    private fun captureNightMultiFrame() {
        viewModelScope.launch {
            val s = settings.value
            val caps = activeCamera.value
            val totalFrames = 3
            val evRange = caps?.exposureCompRange
            val evOffsets = if (evRange != null && evRange.upper > evRange.lower) {
                listOf(-1, 0, 1).map { it.coerceIn(evRange.lower, evRange.upper) }
            } else listOf(0, 0, 0)

            val frames = mutableListOf<ByteArray>()
            _nightState.value = NightCaptureState(
                isCapturing = true,
                progress = 0.08f,
                framesCaptured = 0,
                totalFrames = totalFrames,
                guidanceText = "Hold steady — capturing low-light frames"
            )

            for ((idx, ev) in evOffsets.withIndex()) {
                val frameResult = suspendCancellableCoroutine<ByteArray?> { cont ->
                    cameraController.captureStillPhoto(evOverrideIndex = ev) { res ->
                        cont.resume(res.getOrNull()?.jpegBytes)
                    }
                }
                if (frameResult != null) frames.add(frameResult)
                _nightState.value = _nightState.value.copy(
                    framesCaptured = idx + 1,
                    progress = (idx + 1).toFloat() / (totalFrames + 1)
                )
            }

            _nightState.value = _nightState.value.copy(guidanceText = "Blending frames for noise reduction…")
            val blended = withContext(Dispatchers.Default) {
                cameraController.blendLowLightFrames(frames, s.qualityPreset.jpegQuality)
            }

            if (blended != null) {
                val saved = storageManager.saveJpegBytes(
                    jpegBytes = blended,
                    albumName = s.saveAlbumName,
                    jpegQuality = s.qualityPreset.jpegQuality,
                    mirrorHorizontally = caps?.isFrontFacing == true && s.mirrorSelfie,
                    watermarkEnabled = s.watermarkEnabled,
                    dateWatermark = s.dateWatermark,
                    location = if (s.geotagEnabled) getLastKnownLocation() else null
                )
                saved?.let {
                    mediaRepository.insert(
                        MediaEntryEntity(
                            mediaUri = it.uri.toString(),
                            displayName = it.displayName,
                            mimeType = it.mimeType,
                            modeName = CameraMode.NIGHT.name,
                            albumName = it.albumName,
                            width = it.width,
                            height = it.height,
                            fileSizeBytes = it.fileSizeBytes,
                            iso = telemetry.value.iso,
                            shutterSpeedNs = telemetry.value.shutterSpeedNs,
                            exposureEv = telemetry.value.exposureEv
                        )
                    )
                    feedback.shutter(s.hapticsEnabled, s.shutterSoundEnabled)
                    showBanner("Saved Night photo (${frames.size}-frame blend)")
                }
            } else {
                showBanner("Night capture failed. Try again with steadier grip.")
            }

            _nightState.value = NightCaptureState()
            _isCapturing.value = false
        }
    }

    private suspend fun persistCapturedPhoto(
        payload: com.example.camera.CapturedPhotoPayload,
        mode: CameraMode,
        s: VCamSettings,
        caps: CameraCapabilities?
    ) {
        val portraitBlur = if (mode == CameraMode.PORTRAIT && caps?.hasDepthSupport != true) {
            s.portraitBlurStrength
        } else 0f
        val baseName = LivePhotoEngine.generateBaseFileName()
        val saved = storageManager.saveJpegBytes(
            jpegBytes = payload.jpegBytes,
            albumName = s.saveAlbumName,
            jpegQuality = s.qualityPreset.jpegQuality,
            mirrorHorizontally = caps?.isFrontFacing == true && s.mirrorSelfie,
            watermarkEnabled = s.watermarkEnabled,
            dateWatermark = s.dateWatermark,
            portraitBlurStrength = portraitBlur,
            focusXFraction = focusIndicator.value.xFraction,
            focusYFraction = focusIndicator.value.yFraction,
            location = if (s.geotagEnabled) getLastKnownLocation() else null,
            baseName = baseName
        )
        if (saved != null) {
            val isLive = payload.motionClipFile != null && payload.motionClipFile.exists()
            mediaRepository.insert(
                MediaEntryEntity(
                    mediaUri = saved.uri.toString(),
                    displayName = saved.displayName,
                    mimeType = saved.mimeType,
                    isLivePhoto = isLive,
                    motionClipPath = payload.motionClipFile?.absolutePath,
                    motionDurationMs = payload.motionDurationMs,
                    modeName = mode.name,
                    albumName = saved.albumName,
                    width = saved.width,
                    height = saved.height,
                    fileSizeBytes = saved.fileSizeBytes,
                    iso = payload.iso,
                    shutterSpeedNs = payload.shutterSpeedNs,
                    exposureEv = payload.exposureEv,
                    orientationDegrees = payload.orientationDegrees
                )
            )
            if (isLive) showBanner("Live Photo saved to ${saved.albumName}")
        } else {
            showBanner("Failed to save image to gallery.")
        }
    }

    private fun handlePanoramaShutter() {
        val st = _panoramaState.value
        if (!st.isCapturing) {
            panoramaFrames.clear()
            orientationSensor.resetPanoramaYaw()
            lastPanoramaYawDeg = 0f
            _panoramaState.value = PanoramaState(
                isCapturing = true,
                framesCaptured = 0,
                maxFrames = 6,
                progress = 0f,
                guidanceText = "Tap shutter after each slight pan right"
            )
            captureNextPanoramaFrame()
        } else if (st.framesCaptured >= st.maxFrames) {
            finishPanoramaStitch()
        } else {
            captureNextPanoramaFrame()
        }
    }

    private fun captureNextPanoramaFrame() {
        if (_isCapturing.value) return
        _isCapturing.value = true
        feedback.tick(settings.value.hapticsEnabled)
        cameraController.captureStillPhoto { result ->
            viewModelScope.launch {
                result.onSuccess { payload ->
                    val bmp = withContext(Dispatchers.Default) {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeByteArray(payload.jpegBytes, 0, payload.jpegBytes.size, opts)
                    }
                    if (bmp != null) {
                        panoramaFrames.add(bmp)
                        val count = panoramaFrames.size
                        _panoramaState.value = _panoramaState.value.copy(
                            framesCaptured = count,
                            progress = count.toFloat() / _panoramaState.value.maxFrames,
                            guidanceText = if (count >= 2) "Pan right or tap Stitch ($count frames)" else "Pan slightly right and tap again"
                        )
                    }
                }.onFailure {
                    showBanner("Panorama frame capture failed.")
                }
                _isCapturing.value = false
            }
        }
    }

    fun finishPanoramaStitch() {
        if (panoramaFrames.size < 2) {
            showBanner("Capture at least 2 frames to stitch a panorama.")
            return
        }
        viewModelScope.launch {
            _panoramaState.value = _panoramaState.value.copy(
                isStitching = true,
                guidanceText = "Stitching ${panoramaFrames.size} frames…"
            )
            val stitched = withContext(Dispatchers.Default) {
                PanoramaStitcher.stitchHorizontally(panoramaFrames.toList())
            }
            panoramaFrames.forEach { it.recycle() }
            panoramaFrames.clear()

            if (stitched != null) {
                val s = settings.value
                val saved = storageManager.saveBitmapAsJpeg(
                    bitmap = stitched,
                    albumName = s.saveAlbumName,
                    jpegQuality = s.qualityPreset.jpegQuality,
                    watermarkEnabled = s.watermarkEnabled,
                    dateWatermark = s.dateWatermark
                )
                stitched.recycle()
                saved?.let {
                    mediaRepository.insert(
                        MediaEntryEntity(
                            mediaUri = it.uri.toString(),
                            displayName = it.displayName,
                            mimeType = it.mimeType,
                            modeName = CameraMode.PANORAMA.name,
                            albumName = it.albumName,
                            width = it.width,
                            height = it.height,
                            fileSizeBytes = it.fileSizeBytes
                        )
                    )
                    showBanner("Panorama saved (${it.width}×${it.height})")
                }
            } else {
                showBanner("Could not stitch panorama on this capture.")
            }
            _panoramaState.value = PanoramaState()
        }
    }

    fun cancelPanorama() {
        panoramaFrames.forEach { it.recycle() }
        panoramaFrames.clear()
        _panoramaState.value = PanoramaState()
    }

    private fun startVideoRecording() {
        val s = settings.value
        val useAudio = s.recordVideoAudio && hasAudioPermission()
        cameraController.startVideoRecording(
            includeAudio = useAudio,
            bitrateMultiplier = s.qualityPreset.bitrateMultiplier,
            onStarted = {
                feedback.recordStart(s.hapticsEnabled, s.shutterSoundEnabled)
                _videoState.value = VideoRecordingState(isRecording = true, isPaused = false, elapsedMs = 0L, isMuted = !useAudio)
                startElapsedTimer()
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    private fun startTimeLapse() {
        val s = settings.value
        val interval = _timeLapseState.value.intervalSeconds
        cameraController.startVideoRecording(
            includeAudio = false,
            isTimeLapse = true,
            timeLapseIntervalSec = interval,
            bitrateMultiplier = s.qualityPreset.bitrateMultiplier,
            onStarted = {
                feedback.recordStart(s.hapticsEnabled, s.shutterSoundEnabled)
                _timeLapseState.value = _timeLapseState.value.copy(isRecording = true, framesCaptured = 0, elapsedMs = 0L)
                videoTimerJob?.cancel()
                videoTimerJob = viewModelScope.launch {
                    val start = System.currentTimeMillis()
                    while (_timeLapseState.value.isRecording) {
                        val elapsed = System.currentTimeMillis() - start
                        _timeLapseState.value = _timeLapseState.value.copy(
                            elapsedMs = elapsed,
                            framesCaptured = (elapsed / (interval * 1000L)).toInt()
                        )
                        delay(500L)
                    }
                }
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    private fun startSlowMotionRecording() {
        val config = _selectedSlowMoConfig.value ?: activeCamera.value?.highSpeedConfigs?.firstOrNull()
        if (config == null) {
            showBanner("High-speed slow motion is not supported by this camera hardware.")
            return
        }
        val s = settings.value
        cameraController.startVideoRecording(
            includeAudio = false,
            isSlowMotion = true,
            highSpeedConfig = config,
            bitrateMultiplier = s.qualityPreset.bitrateMultiplier,
            onStarted = {
                feedback.recordStart(s.hapticsEnabled, s.shutterSoundEnabled)
                _videoState.value = VideoRecordingState(isRecording = true, isPaused = false, elapsedMs = 0L, isMuted = true)
                startElapsedTimer()
            },
            onError = { msg -> showBanner(msg) }
        )
    }

    fun togglePauseVideo() {
        if (!_videoState.value.isRecording) return
        val paused = _videoState.value.isPaused
        val ok = if (paused) cameraController.resumeVideoRecording() else cameraController.pauseVideoRecording()
        if (ok) {
            feedback.tick(settings.value.hapticsEnabled)
            _videoState.value = _videoState.value.copy(isPaused = !paused)
        }
    }

    fun stopVideoOrTimeLapse() {
        val wasTimeLapse = _timeLapseState.value.isRecording
        val duration = if (wasTimeLapse) _timeLapseState.value.elapsedMs else _videoState.value.elapsedMs
        videoTimerJob?.cancel()
        _videoState.value = VideoRecordingState()
        _timeLapseState.value = _timeLapseState.value.copy(isRecording = false)

        val result = cameraController.stopVideoRecording()
        val s = settings.value
        feedback.recordStop(s.hapticsEnabled, s.shutterSoundEnabled)
        if (result != null) {
            val (dest, sizeBytes) = result
            viewModelScope.launch {
                val vidSize = activeCamera.value?.maxVideoSize
                mediaRepository.insert(
                    MediaEntryEntity(
                        mediaUri = dest.uri.toString(),
                        displayName = dest.displayName,
                        mimeType = "video/mp4",
                        isVideo = true,
                        modeName = if (wasTimeLapse) CameraMode.TIMELAPSE.name else _currentMode.value.name,
                        albumName = dest.albumName,
                        width = vidSize?.width ?: 1920,
                        height = vidSize?.height ?: 1080,
                        fileSizeBytes = sizeBytes,
                        videoDurationMs = duration
                    )
                )
                showBanner("Saved video to ${dest.albumName}")
            }
        }
    }

    private fun startElapsedTimer() {
        videoTimerJob?.cancel()
        videoTimerJob = viewModelScope.launch {
            var elapsed = 0L
            while (_videoState.value.isRecording) {
                delay(250L)
                if (!_videoState.value.isPaused) {
                    elapsed += 250L
                    _videoState.value = _videoState.value.copy(elapsedMs = elapsed)
                }
            }
        }
    }

    private fun triggerFlashPulse() {
        if (settings.value.reducedAnimations) return
        viewModelScope.launch {
            _captureFlashPulse.value = true
            delay(110L)
            _captureFlashPulse.value = false
        }
    }

    fun showBanner(message: String) {
        _statusBanner.value = message
        viewModelScope.launch {
            delay(2600L)
            if (_statusBanner.value == message) _statusBanner.value = null
        }
    }

    fun toggleFavorite(entry: MediaEntryEntity) {
        viewModelScope.launch {
            mediaRepository.setFavorite(entry.id, !entry.isFavorite)
            feedback.tick(settings.value.hapticsEnabled)
        }
    }

    fun deleteMedia(entry: MediaEntryEntity) {
        viewModelScope.launch {
            storageManager.deleteMediaUri(entry.mediaUri, entry.motionClipPath)
            mediaRepository.deleteById(entry.id)
            showBanner("Deleted ${entry.displayName}")
            refreshStorageInfo()
        }
    }

    fun exportLiveStill(entry: MediaEntryEntity) {
        showBanner("Primary still JPEG is already in ${entry.albumName}")
    }

    fun exportLiveMotion(entry: MediaEntryEntity) {
        val path = entry.motionClipPath ?: return showBanner("No motion clip attached.")
        viewModelScope.launch {
            val baseName = entry.displayName.substringBeforeLast(".")
            val uri = storageManager.exportMotionClipToGallery(
                clipFile = java.io.File(path),
                albumName = entry.albumName,
                displayBaseName = baseName
            )
            if (uri != null) {
                showBanner("Motion clip exported to Movies/${entry.albumName}")
            } else {
                showBanner("Failed to export motion clip.")
            }
        }
    }

    fun updateSettings(transform: (VCamSettings) -> VCamSettings) {
        settingsManager.update(transform)
        syncCameraConfig()
    }

    private fun getLastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        orientationSensor.stop()
        cameraController.closeCamera()
        cameraController.stopBackgroundThread()
        feedback.release()
    }
}
