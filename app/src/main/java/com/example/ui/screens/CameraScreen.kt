package com.example.ui.screens

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.HdrOn
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.CameraMode
import com.example.camera.DeviceCapabilityDetector
import com.example.camera.FlashMode
import com.example.camera.GridMode
import com.example.camera.HdrMode
import com.example.camera.LivePhotoMode
import com.example.data.ThumbnailLoader
import com.example.ui.components.CompositionGridOverlay
import com.example.ui.components.FocusReticleOverlay
import com.example.ui.components.HorizonLevelOverlay
import com.example.ui.components.MiniHistogramOverlay
import com.example.ui.components.ModeSelectorRow
import com.example.ui.components.ProManualControlStrip
import com.example.ui.components.ShutterButton
import com.example.ui.components.ZoomPresetBar
import com.example.ui.theme.Graphite
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.OverlayScrim
import com.example.ui.theme.PureBlack
import com.example.ui.theme.RecordRed
import com.example.ui.theme.SoftWhite
import com.example.viewmodel.AppScreen
import com.example.viewmodel.VCamViewModel
import java.util.Locale

@Composable
fun CameraScreen(viewModel: VCamViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val caps by viewModel.activeCamera.collectAsStateWithLifecycle()
    val allCameras by viewModel.allCameras.collectAsStateWithLifecycle()
    val mode by viewModel.currentMode.collectAsStateWithLifecycle()
    val flash by viewModel.flashMode.collectAsStateWithLifecycle()
    val hdr by viewModel.hdrMode.collectAsStateWithLifecycle()
    val livePhoto by viewModel.livePhotoMode.collectAsStateWithLifecycle()
    val ratio by viewModel.aspectRatio.collectAsStateWithLifecycle()
    val grid by viewModel.gridMode.collectAsStateWithLifecycle()
    val timer by viewModel.timerOption.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val focus by viewModel.focusIndicator.collectAsStateWithLifecycle()
    val proState by viewModel.proState.collectAsStateWithLifecycle()
    val isCapturing by viewModel.isCapturing.collectAsStateWithLifecycle()
    val flashPulse by viewModel.captureFlashPulse.collectAsStateWithLifecycle()
    val screenFlash by viewModel.screenFlashActive.collectAsStateWithLifecycle()
    val countdown by viewModel.countdownRemaining.collectAsStateWithLifecycle()
    val videoState by viewModel.videoState.collectAsStateWithLifecycle()
    val nightState by viewModel.nightState.collectAsStateWithLifecycle()
    val panoState by viewModel.panoramaState.collectAsStateWithLifecycle()
    val tlState by viewModel.timeLapseState.collectAsStateWithLifecycle()
    val selectedSlowMo by viewModel.selectedSlowMoConfig.collectAsStateWithLifecycle()
    val rollDeg by viewModel.horizonRollDeg.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val cameraError by viewModel.cameraError.collectAsStateWithLifecycle()
    val latestMedia by viewModel.latestMedia.collectAsStateWithLifecycle()

    var previewWidthPx by remember { mutableIntStateOf(0) }
    var previewHeightPx by remember { mutableIntStateOf(0) }
    var showZoomSlider by remember { mutableStateOf(false) }
    var thumbBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(latestMedia?.mediaUri) {
        thumbBitmap = latestMedia?.let {
            ThumbnailLoader.loadThumbnail(context, it.mediaUri, it.isVideo, 160)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onResumeCamera()
                Lifecycle.Event.ON_PAUSE -> viewModel.onPauseCamera()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isRecordingAny = videoState.isRecording || tlState.isRecording

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
    ) {
        // 1. Real-time hardware Camera2 TextureView preview
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    viewModel.attachPreview(tv)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged {
                    previewWidthPx = it.width
                    previewHeightPx = it.height
                }
                .pointerInput(caps?.maxDigitalZoom) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        if (kotlin.math.abs(zoomChange - 1f) > 0.01f) {
                            viewModel.setZoom(telemetry.zoomRatio * zoomChange)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { offset ->
                            if (previewWidthPx > 0 && previewHeightPx > 0) {
                                viewModel.tapToFocus(
                                    offset.x / previewWidthPx,
                                    offset.y / previewHeightPx,
                                    lock = false
                                )
                            }
                        },
                        onLongPress = { offset ->
                            if (previewWidthPx > 0 && previewHeightPx > 0) {
                                viewModel.tapToFocus(
                                    offset.x / previewWidthPx,
                                    offset.y / previewHeightPx,
                                    lock = true
                                )
                            }
                        }
                    )
                }
        )

        // 2. Viewfinder Overlays (never burned into saved images)
        CompositionGridOverlay(gridMode = grid)
        if (settings.showHorizonLevel && !isRecordingAny) {
            HorizonLevelOverlay(rollDegrees = rollDeg)
        }
        FocusReticleOverlay(
            state = focus,
            previewWidthPx = previewWidthPx,
            previewHeightPx = previewHeightPx
        )

        // 3. Top Control Deck
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(OverlayScrim)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.cycleFlash() },
                    modifier = Modifier.testTag("flash_button")
                ) {
                    Icon(
                        imageVector = when (flash) {
                            FlashMode.OFF -> Icons.Outlined.FlashOff
                            FlashMode.AUTO -> Icons.Outlined.FlashAuto
                            FlashMode.ON -> Icons.Outlined.FlashOn
                            FlashMode.TORCH -> Icons.Outlined.Highlight
                        },
                        contentDescription = stringResource(R.string.cd_flash),
                        tint = if (flash != FlashMode.OFF) MaterialTheme.colorScheme.primary else SoftWhite,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.cycleHdr() },
                    modifier = Modifier.testTag("hdr_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HdrOn,
                        contentDescription = stringResource(R.string.cd_hdr),
                        tint = if (hdr != HdrMode.OFF) MaterialTheme.colorScheme.primary else MutedGrey,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Live Photo primary control
                IconButton(
                    onClick = { viewModel.cycleLivePhoto() },
                    modifier = Modifier.testTag("live_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MotionPhotosOn,
                        contentDescription = stringResource(R.string.cd_live_photo),
                        tint = when (livePhoto) {
                            LivePhotoMode.ON -> MaterialTheme.colorScheme.primary
                            LivePhotoMode.AUTO -> SoftWhite
                            LivePhotoMode.OFF -> MutedGrey
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { viewModel.cycleAspectRatio() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("aspect_ratio_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ratio.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftWhite
                    )
                }

                IconButton(
                    onClick = { viewModel.cycleGrid() },
                    modifier = Modifier.testTag("grid_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.GridOn,
                        contentDescription = stringResource(R.string.cd_grid),
                        tint = if (grid != GridMode.OFF) MaterialTheme.colorScheme.primary else MutedGrey,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.cycleTimer() },
                    modifier = Modifier.testTag("timer_button")
                ) {
                    if (timer.seconds > 0) {
                        Text(
                            text = timer.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = stringResource(R.string.cd_timer),
                            tint = MutedGrey,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.navigateTo(AppScreen.Settings) },
                    modifier = Modifier.testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = SoftWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Live technical camera telemetry HUD strip
            if (settings.showCameraInfoOverlay && !settings.minimalInterface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = buildString {
                            append(telemetry.activeResolutionLabel.ifEmpty { "AUTO" })
                            if (livePhoto == LivePhotoMode.ON && (mode == CameraMode.PHOTO || mode == CameraMode.PORTRAIT)) {
                                append("  •  LIVE")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (livePhoto == LivePhotoMode.ON) MaterialTheme.colorScheme.primary else MutedGrey
                    )
                    Text(
                        text = "ISO ${if (telemetry.iso > 0) telemetry.iso else "—"}  " +
                            "${DeviceCapabilityDetector.formatShutterSpeed(telemetry.shutterSpeedNs)}  " +
                            String.format(Locale.US, "%+.1f EV", telemetry.exposureEv),
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftWhite.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // 4. Optional Live Luminance Histogram
        if (settings.showHistogram && !isRecordingAny) {
            MiniHistogramOverlay(
                bins = telemetry.histogramBins,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 78.dp, end = 12.dp)
            )
        }

        // 5. Recording Timer Pill
        AnimatedVisibility(
            visible = isRecordingAny,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 80.dp)
        ) {
            val ms = if (tlState.isRecording) tlState.elapsedMs else videoState.elapsedMs
            val sec = (ms / 1000L) % 60L
            val min = (ms / 60000L) % 60L
            Row(
                modifier = Modifier
                    .background(OverlayScrim, RoundedCornerShape(20.dp))
                    .border(1.dp, RecordRed.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (videoState.isPaused) MaterialTheme.colorScheme.primary else RecordRed, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (tlState.isRecording) {
                        String.format(Locale.US, "%02d:%02d  •  %d FRAMES", min, sec, tlState.framesCaptured)
                    } else {
                        String.format(Locale.US, "%02d:%02d%s", min, sec, if (videoState.isPaused) " PAUSED" else "")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftWhite
                )
            }
        }

        // 6. Status / Hardware Error Banner
        val activeMsg = statusBanner ?: cameraError
        AnimatedVisibility(
            visible = activeMsg != null && !isRecordingAny,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 86.dp, start = 20.dp, end = 20.dp)
        ) {
            Text(
                text = activeMsg.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = SoftWhite,
                modifier = Modifier
                    .background(OverlayScrim, RoundedCornerShape(6.dp))
                    .border(0.8.dp, HairlineDivider, RoundedCornerShape(6.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }

        // 7. Timer Countdown Center Overlay
        if (countdown > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PureBlack.copy(alpha = 0.35f))
                    .clickable { viewModel.cancelCountdown() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = countdown.toString(),
                        style = MaterialTheme.typography.displaySmall.copy(fontSize = 86.sp),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "TAP TO CANCEL",
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftWhite
                    )
                }
            }
        }

        // 8. Bottom Controls Deck
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(OverlayScrim)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(top = 8.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mode-specific contextual strip
            when (mode) {
                CameraMode.NIGHT -> if (nightState.isCapturing) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = nightState.guidanceText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { nightState.progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = HairlineDivider
                        )
                    }
                }
                CameraMode.PORTRAIT -> {
                    val hasDepth = caps?.hasDepthSupport == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (hasDepth) "DEPTH BOKEH" else "SOFT BLUR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Slider(
                            value = settings.portraitBlurStrength,
                            onValueChange = { viewModel.updatePortraitBlur(it) },
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = HairlineDivider
                            )
                        )
                        Text(
                            text = "${(settings.portraitBlurStrength * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftWhite
                        )
                    }
                }
                CameraMode.PANORAMA -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = panoState.guidanceText,
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftWhite
                            )
                            if (panoState.isCapturing && panoState.framesCaptured >= 2 && !panoState.isStitching) {
                                Button(
                                    onClick = { viewModel.finishPanoramaStitch() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = PureBlack
                                    ),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("STITCH", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (panoState.isCapturing) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { panoState.progress },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = HairlineDivider
                            )
                        }
                    }
                }
                CameraMode.TIMELAPSE -> if (!tlState.isRecording) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        items(listOf(1, 2, 3, 5, 10, 30)) { sec ->
                            val selected = tlState.intervalSeconds == sec
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Graphite)
                                    .clickable { viewModel.updateTimeLapseInterval(sec) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) PureBlack else SoftWhite
                                )
                            }
                        }
                    }
                }
                CameraMode.SLOW_MOTION -> {
                    val configs = caps?.highSpeedConfigs.orEmpty()
                    if (configs.isEmpty()) {
                        Text(
                            text = "High-speed slow motion unavailable on this sensor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrey,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            items(configs) { cfg ->
                                val selected = cfg == selectedSlowMo
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary else Graphite)
                                        .clickable { viewModel.selectSlowMoConfig(cfg) }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = cfg.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) PureBlack else SoftWhite
                                    )
                                }
                            }
                        }
                    }
                }
                CameraMode.PRO -> caps?.let { c ->
                    ProManualControlStrip(
                        caps = c,
                        proState = proState,
                        onIsoChange = { viewModel.updateProIso(it) },
                        onShutterChange = { viewModel.updateProShutter(it) },
                        onFocusChange = { viewModel.updateProFocus(it) },
                        onWbChange = { viewModel.updateProWb(it) },
                        onEvChange = { viewModel.updateExposureEvIndex(it) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                else -> Unit
            }

            // Zoom presets + expandable fine slider
            if (!isRecordingAny && mode != CameraMode.PRO && (caps?.maxDigitalZoom ?: 1f) > 1.1f) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    ZoomPresetBar(
                        currentZoom = telemetry.zoomRatio,
                        maxZoom = caps?.maxDigitalZoom ?: 1f,
                        onZoomSelected = { viewModel.setZoom(it) }
                    )
                    IconButton(onClick = { showZoomSlider = !showZoomSlider }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Fine zoom slider",
                            tint = if (showZoomSlider) MaterialTheme.colorScheme.primary else MutedGrey,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (showZoomSlider) {
                    Slider(
                        value = telemetry.zoomRatio,
                        onValueChange = { viewModel.setZoom(it) },
                        valueRange = 1f..(caps?.maxDigitalZoom ?: 4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 28.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = HairlineDivider
                        )
                    )
                }
            }

            // Horizontal Mode Selector
            if (!isRecordingAny) {
                ModeSelectorRow(
                    currentMode = mode,
                    onModeSelected = { viewModel.selectMode(it) }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Primary Capture Row: Gallery thumbnail | Shutter | Switch / Pause
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Recent Gallery Thumbnail
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Graphite)
                        .border(1.dp, HairlineDivider, RoundedCornerShape(8.dp))
                        .clickable { viewModel.navigateTo(AppScreen.Gallery) }
                        .testTag("gallery_thumbnail_button"),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = thumbBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.cd_open_gallery),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = stringResource(R.string.cd_open_gallery),
                            tint = MutedGrey,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Physical Circular Shutter Button
                ShutterButton(
                    isVideoMode = mode == CameraMode.VIDEO || mode == CameraMode.TIMELAPSE || mode == CameraMode.SLOW_MOTION,
                    isRecording = isRecordingAny,
                    isLivePhotoActive = livePhoto == LivePhotoMode.ON && (mode == CameraMode.PHOTO || mode == CameraMode.PORTRAIT),
                    isBusy = isCapturing,
                    onClick = { viewModel.onShutterPressed() }
                )

                // Pause/Resume (during video recording) or Camera Facing Switch
                if (videoState.isRecording) {
                    IconButton(
                        onClick = { viewModel.togglePauseVideo() },
                        modifier = Modifier
                            .size(50.dp)
                            .background(Graphite, CircleShape)
                            .border(1.dp, HairlineDivider, CircleShape)
                            .testTag("pause_video_button")
                    ) {
                        Icon(
                            imageVector = if (videoState.isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                            contentDescription = if (videoState.isPaused) {
                                stringResource(R.string.cd_record_resume)
                            } else {
                                stringResource(R.string.cd_record_pause)
                            },
                            tint = SoftWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = { viewModel.switchCamera() },
                        enabled = allCameras.size > 1,
                        modifier = Modifier
                            .size(50.dp)
                            .background(Graphite, CircleShape)
                            .border(1.dp, HairlineDivider, CircleShape)
                            .testTag("switch_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cameraswitch,
                            contentDescription = stringResource(R.string.cd_switch_camera),
                            tint = if (allCameras.size > 1) SoftWhite else MutedGrey,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 9. Capture Flash Pulse & Screen Flash Overlay
        if (flashPulse) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PureBlack.copy(alpha = 0.72f))
            )
        }
        if (screenFlash) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFDFBF5))
            )
        }
    }
}
