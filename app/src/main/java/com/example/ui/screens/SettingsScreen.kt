package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.DeviceCapabilityDetector
import com.example.camera.QualityPreset
import com.example.camera.VolumeKeyBehavior
import com.example.data.MediaStorageManager
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.Graphite
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SoftWhite
import com.example.viewmodel.VCamViewModel

@Composable
fun SettingsScreen(viewModel: VCamViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val caps by viewModel.activeCamera.collectAsStateWithLifecycle()
    val storage by viewModel.storageInfo.collectAsStateWithLifecycle()

    BackHandler { viewModel.navigateBack() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.navigateBack() },
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back), tint = SoftWhite)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("SETTINGS", style = MaterialTheme.typography.titleMedium, color = SoftWhite)
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // CAMERA
                item { SectionHeader("CAMERA & QUALITY") }
                item {
                    ChipRowSetting("Image Quality Preset") {
                        QualityPreset.entries.forEach { preset ->
                            SelectablePill(
                                label = preset.label,
                                selected = settings.qualityPreset == preset
                            ) { viewModel.updateSettings { it.copy(qualityPreset = preset) } }
                        }
                    }
                }
                caps?.let { c ->
                    if (c.jpegSizes.isNotEmpty()) {
                        item {
                            ChipRowSetting("Photo Resolution (Max by default)") {
                                SelectablePill(
                                    label = "MAX (${DeviceCapabilityDetector.formatResolutionLabel(c.maxJpegSize)})",
                                    selected = settings.preferredPhotoWidth == 0
                                ) {
                                    viewModel.updateSettings { it.copy(preferredPhotoWidth = 0, preferredPhotoHeight = 0) }
                                }
                                c.jpegSizes.take(6).forEach { sz ->
                                    SelectablePill(
                                        label = DeviceCapabilityDetector.formatResolutionLabel(sz),
                                        selected = settings.preferredPhotoWidth == sz.width && settings.preferredPhotoHeight == sz.height
                                    ) {
                                        viewModel.updateSettings {
                                            it.copy(preferredPhotoWidth = sz.width, preferredPhotoHeight = sz.height)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (c.videoSizes.isNotEmpty()) {
                        item {
                            ChipRowSetting("Video Resolution") {
                                SelectablePill(
                                    label = "AUTO",
                                    selected = settings.preferredVideoWidth == 0
                                ) {
                                    viewModel.updateSettings { it.copy(preferredVideoWidth = 0, preferredVideoHeight = 0) }
                                }
                                c.videoSizes.take(5).forEach { sz ->
                                    SelectablePill(
                                        label = "${sz.width}×${sz.height}",
                                        selected = settings.preferredVideoWidth == sz.width && settings.preferredVideoHeight == sz.height
                                    ) {
                                        viewModel.updateSettings {
                                            it.copy(preferredVideoWidth = sz.width, preferredVideoHeight = sz.height)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    ChipRowSetting("Live Photo Duration") {
                        listOf(1500, 2000, 2500, 3000).forEach { ms ->
                            SelectablePill(
                                label = "${ms / 1000f}s",
                                selected = settings.livePhotoDurationMs == ms
                            ) { viewModel.updateSettings { it.copy(livePhotoDurationMs = ms) } }
                        }
                    }
                }
                item {
                    ToggleSetting("Live Photo Audio", "Include microphone sound in motion clips", settings.livePhotoAudio) {
                        v -> viewModel.updateSettings { it.copy(livePhotoAudio = v) }
                    }
                }
                item {
                    ToggleSetting("Video Audio", "Record microphone sound in video mode", settings.recordVideoAudio) {
                        v -> viewModel.updateSettings { it.copy(recordVideoAudio = v) }
                    }
                }
                item {
                    ToggleSetting("Video Stabilization", "Enable OIS/EIS when supported by hardware", settings.videoStabilization) {
                        v -> viewModel.updateSettings { it.copy(videoStabilization = v) }
                    }
                }
                item {
                    ToggleSetting("Mirror Selfie", "Flip front camera captures horizontally", settings.mirrorSelfie) {
                        v -> viewModel.updateSettings { it.copy(mirrorSelfie = v) }
                    }
                }
                item {
                    ToggleSetting("Screen Flash (Selfie)", "Soft ivory screen burst in low light", settings.screenFlashSelfie) {
                        v -> viewModel.updateSettings { it.copy(screenFlashSelfie = v) }
                    }
                }
                item {
                    ToggleSetting("V-CAM Watermark", "Stamp subtle V-CAM wordmark onto captures", settings.watermarkEnabled) {
                        v -> viewModel.updateSettings { it.copy(watermarkEnabled = v) }
                    }
                }
                item {
                    ToggleSetting("Date & Time Stamp", "Add capture timestamp in bottom-right corner", settings.dateWatermark) {
                        v -> viewModel.updateSettings { it.copy(dateWatermark = v) }
                    }
                }

                // CONTROLS & INTERFACE
                item { SectionHeader("CONTROLS & INTERFACE") }
                item {
                    ChipRowSetting("Volume Key Behavior") {
                        VolumeKeyBehavior.entries.forEach { b ->
                            SelectablePill(b.label, settings.volumeKeyBehavior == b) {
                                viewModel.updateSettings { it.copy(volumeKeyBehavior = b) }
                            }
                        }
                    }
                }
                item {
                    ToggleSetting("Horizon Level", "Live accelerometer tilt indicator", settings.showHorizonLevel) {
                        v -> viewModel.updateSettings { it.copy(showHorizonLevel = v) }
                    }
                }
                item {
                    ToggleSetting("Live Histogram", "Compact luminance graph in viewfinder", settings.showHistogram) {
                        v -> viewModel.updateSettings { it.copy(showHistogram = v) }
                    }
                }
                item {
                    ToggleSetting("Technical Telemetry HUD", "Show resolution, ISO, shutter & EV", settings.showCameraInfoOverlay) {
                        v -> viewModel.updateSettings { it.copy(showCameraInfoOverlay = v) }
                    }
                }
                item {
                    ToggleSetting("Haptic Feedback", "Tactile pulse on shutter, mode, and focus", settings.hapticsEnabled) {
                        v -> viewModel.updateSettings { it.copy(hapticsEnabled = v) }
                    }
                }
                item {
                    ToggleSetting("Shutter Sound", "Native audio feedback on capture", settings.shutterSoundEnabled) {
                        v -> viewModel.updateSettings { it.copy(shutterSoundEnabled = v) }
                    }
                }
                item {
                    ToggleSetting("Reduced Animations", "Minimize motion for 2 GB RAM devices", settings.reducedAnimations) {
                        v -> viewModel.updateSettings { it.copy(reducedAnimations = v) }
                    }
                }

                // STORAGE
                item { SectionHeader("STORAGE") }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeepCharcoal)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Available Device Space", style = MaterialTheme.typography.bodyMedium, color = SoftWhite)
                            Text(
                                MediaStorageManager.formatBytes(storage.availableBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { storage.usedPercent },
                            modifier = Modifier.fillMaxWidth().height(4.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = HairlineDivider
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Album: Pictures/${settings.saveAlbumName}  •  Live Clips: ${MediaStorageManager.formatBytes(storage.usedByAppClipsBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedGrey
                        )
                    }
                }

                // HARDWARE CAPABILITIES INSPECTOR
                caps?.let { c ->
                    item { SectionHeader("HARDWARE CAPABILITY INSPECTOR (REAL SENSOR)") }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DeepCharcoal)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            SpecRow("Camera ID / Lens", "${c.cameraId} (${if (c.isFrontFacing) "Front" else "Rear"})")
                            SpecRow("Hardware Level", c.hardwareLevelLabel)
                            SpecRow("Sensor Size", c.physicalSizeMm)
                            SpecRow("Max JPEG Resolution", DeviceCapabilityDetector.formatResolutionLabel(c.maxJpegSize))
                            SpecRow("Max Video Size", c.maxVideoSize?.let { "${it.width}×${it.height}" } ?: "—")
                            SpecRow("Flash Hardware", if (c.hasFlash) "Supported" else "Not present")
                            SpecRow("Stabilization", when {
                                c.hasOpticalStabilization -> "Optical (OIS)"
                                c.hasDigitalStabilization -> "Digital (EIS)"
                                else -> "None"
                            })
                            SpecRow("Manual Sensor (Pro)", if (c.hasManualSensor) "Full Manual" else "Auto / EV only")
                            SpecRow("RAW / DNG", if (c.hasRawSupport) "Supported" else "Not supported")
                            SpecRow("Depth Output", if (c.hasDepthSupport) "Hardware Depth" else "Software bokeh fallback")
                            SpecRow("High-Speed Video", if (c.highSpeedConfigs.isNotEmpty()) c.highSpeedConfigs.first().label else "Not supported")
                            SpecRow("Live Photo Pipeline", if (c.supportsLivePhotoConcurrent) "Full" else "Sequential fallback (LEGACY)")
                            SpecRow("Max Digital Zoom", String.format("%.1f×", c.maxDigitalZoom))
                        }
                    }
                }

                // ABOUT & PRIVACY
                item { SectionHeader("ABOUT & PRIVACY") }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DeepCharcoal)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("V-CAM v1.0.0", style = MaterialTheme.typography.titleSmall, color = SoftWhite)
                        Text(
                            "100% offline photography. Zero internet permission, zero telemetry, zero cloud uploads. " +
                                "All photos, videos, and Live Photo clips stay strictly on your device in MediaStore and app-private storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedGrey
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
    )
}

@Composable
private fun ToggleSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(DeepCharcoal)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = SoftWhite)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MutedGrey)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PureBlack,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MutedGrey,
                    uncheckedTrackColor = Graphite
                )
            )
        }
        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp)
    }
}

@Composable
private fun ChipRowSetting(
    title: String,
    chips: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DeepCharcoal)
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = SoftWhite,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips()
                }
            }
        }
        HorizontalDivider(color = HairlineDivider, thickness = 0.5.dp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SelectablePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Graphite)
            .border(0.8.dp, if (selected) MaterialTheme.colorScheme.primary else HairlineDivider, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) PureBlack else SoftWhite
        )
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MutedGrey)
        Text(value, style = MaterialTheme.typography.labelSmall, color = SoftWhite)
    }
}
