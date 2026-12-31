package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.camera.CameraCapabilities
import com.example.camera.CameraMode
import com.example.camera.DeviceCapabilityDetector
import com.example.camera.ProManualState
import com.example.camera.WhiteBalanceOption
import com.example.ui.theme.Graphite
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.OverlayScrim
import com.example.ui.theme.PureBlack
import com.example.ui.theme.RecordRed
import com.example.ui.theme.SoftWhite

/**
 * Physical-feeling circular DSLR shutter button with video morph & Live Photo ring.
 */
@Composable
fun ShutterButton(
    isVideoMode: Boolean,
    isRecording: Boolean,
    isLivePhotoActive: Boolean,
    isBusy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = spring(stiffness = 600f),
        label = "shutterScale"
    )
    val coreSize by animateDpAsState(
        targetValue = when {
            isRecording -> 28.dp
            else -> 58.dp
        },
        animationSpec = tween(160),
        label = "coreSize"
    )
    val coreCorner by animateDpAsState(
        targetValue = if (isRecording) 6.dp else 30.dp,
        animationSpec = tween(160),
        label = "coreCorner"
    )
    val coreColor by animateColorAsState(
        targetValue = when {
            isVideoMode || isRecording -> RecordRed
            isBusy -> MutedGrey
            else -> SoftWhite
        },
        label = "coreColor"
    )
    val ringColor by animateColorAsState(
        targetValue = if (isLivePhotoActive && !isVideoMode) {
            MaterialTheme.colorScheme.primary
        } else {
            SoftWhite.copy(alpha = 0.85f)
        },
        label = "ringColor"
    )

    Box(
        modifier = modifier
            .size(74.dp)
            .scale(scale)
            .border(width = 2.5.dp, color = ringColor, shape = CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = !isBusy || isRecording,
                onClick = onClick
            )
            .testTag("shutter_button"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(coreSize)
                .background(coreColor, RoundedCornerShape(coreCorner))
        )
    }
}

@Composable
fun ZoomPresetBar(
    currentZoom: Float,
    maxZoom: Float,
    onZoomSelected: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = remember(maxZoom) {
        buildList {
            add(1f)
            if (maxZoom >= 2f) add(2f)
            if (maxZoom >= 4f) add(4f)
            if (maxZoom >= 8f) add(8f)
        }
    }
    Row(
        modifier = modifier
            .background(OverlayScrim, RoundedCornerShape(24.dp))
            .border(0.8.dp, HairlineDivider, RoundedCornerShape(24.dp))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        presets.forEach { preset ->
            val selected = kotlin.math.abs(currentZoom - preset) < 0.25f ||
                (preset == presets.last() && currentZoom > preset)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { onZoomSelected(preset) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selected) String.format("%.1f×", currentZoom) else "${preset.toInt()}×",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else SoftWhite.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
fun ModeSelectorRow(
    currentMode: CameraMode,
    onModeSelected: (CameraMode) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        items(CameraMode.entries) { mode ->
            val selected = mode == currentMode
            Column(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onModeSelected(mode) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("mode_${mode.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = mode.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MutedGrey
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .size(width = if (selected) 16.dp else 0.dp, height = 2.dp)
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.dp))
                )
            }
        }
    }
}

@Composable
fun ProManualControlStrip(
    caps: CameraCapabilities,
    proState: ProManualState,
    onIsoChange: (Int?) -> Unit,
    onShutterChange: (Long?) -> Unit,
    onFocusChange: (Float?) -> Unit,
    onWbChange: (WhiteBalanceOption) -> Unit,
    onEvChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf("EV") }
    val tabs = remember(caps) {
        buildList {
            if (caps.exposureCompRange.lower != caps.exposureCompRange.upper) add("EV")
            if (caps.hasManualSensor && caps.isoRange != null) add("ISO")
            if (caps.hasManualSensor && caps.exposureTimeRangeNs != null) add("S")
            if (caps.hasManualSensor && caps.minFocusDistance > 0f) add("MF")
            add("WB")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(OverlayScrim, RoundedCornerShape(10.dp))
            .border(0.8.dp, HairlineDivider, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEach { tab ->
                val isSelected = activeTab == tab
                val valueLabel = when (tab) {
                    "EV" -> String.format("%+.1f", proState.evIndex * caps.exposureCompStep)
                    "ISO" -> proState.iso?.toString() ?: "AUTO"
                    "S" -> proState.shutterSpeedNs?.let { DeviceCapabilityDetector.formatShutterSpeed(it) } ?: "AUTO"
                    "MF" -> proState.focusDistance?.let { String.format("%.1fd", it) } ?: "AF"
                    "WB" -> proState.whiteBalance.label
                    else -> ""
                }
                Column(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) Graphite else Color.Transparent)
                        .clickable { activeTab = tab }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = tab,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MutedGrey
                    )
                    Text(
                        text = valueLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftWhite
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        when (activeTab) {
            "EV" -> {
                val range = caps.exposureCompRange
                Slider(
                    value = proState.evIndex.toFloat(),
                    onValueChange = { onEvChange(it.toInt()) },
                    valueRange = range.lower.toFloat()..range.upper.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = HairlineDivider
                    )
                )
            }
            "ISO" -> {
                val range = caps.isoRange
                if (range != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (proState.iso == null) MaterialTheme.colorScheme.primary else Graphite)
                                .clickable { onIsoChange(null) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "AUTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (proState.iso == null) PureBlack else SoftWhite
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Slider(
                            value = (proState.iso ?: range.lower).toFloat(),
                            onValueChange = { onIsoChange(it.toInt()) },
                            valueRange = range.lower.toFloat()..range.upper.toFloat(),
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = HairlineDivider
                            )
                        )
                    }
                }
            }
            "S" -> {
                val range = caps.exposureTimeRangeNs
                if (range != null) {
                    val stops = remember(range) {
                        listOf(
                            1_000_000L, 2_000_000L, 4_000_000L, 8_000_000L,
                            16_666_666L, 33_333_333L, 66_666_666L, 125_000_000L,
                            250_000_000L, 500_000_000L, 1_000_000_000L
                        ).filter { it in range.lower..range.upper }
                            .ifEmpty { listOf(range.lower, range.upper) }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            ChipOption("AUTO", proState.shutterSpeedNs == null) { onShutterChange(null) }
                        }
                        items(stops) { ns ->
                            ChipOption(
                                label = DeviceCapabilityDetector.formatShutterSpeed(ns),
                                selected = proState.shutterSpeedNs == ns
                            ) { onShutterChange(ns) }
                        }
                    }
                }
            }
            "MF" -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipOption("AF", proState.focusDistance == null) { onFocusChange(null) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Slider(
                        value = proState.focusDistance ?: 0f,
                        onValueChange = { onFocusChange(it) },
                        valueRange = 0f..caps.minFocusDistance.coerceAtLeast(0.1f),
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = HairlineDivider
                        )
                    )
                }
            }
            "WB" -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(WhiteBalanceOption.entries) { wb ->
                        ChipOption(wb.label, proState.whiteBalance == wb) { onWbChange(wb) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChipOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Graphite)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) PureBlack else SoftWhite
        )
    }
}
