package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MotionPhotosOn
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.camera.DeviceCapabilityDetector
import com.example.data.MediaEntryEntity
import com.example.data.MediaStorageManager
import com.example.data.ThumbnailLoader
import com.example.ui.theme.DeepCharcoal
import com.example.ui.theme.Graphite
import com.example.ui.theme.HairlineDivider
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.OverlayScrim
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SoftWhite
import com.example.viewmodel.VCamViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class GalleryFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    LIVE("Live"),
    FAVORITES("Favorites")
}

@Composable
fun GalleryScreen(viewModel: VCamViewModel) {
    val context = LocalContext.current
    val allMedia by viewModel.allMedia.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(GalleryFilter.ALL) }
    var viewerStartIndex by remember { mutableStateOf<Int?>(null) }
    var externalPickedUri by remember { mutableStateOf<Uri?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        externalPickedUri = uri
    }

    val filtered = remember(allMedia, filter) {
        when (filter) {
            GalleryFilter.ALL -> allMedia
            GalleryFilter.PHOTOS -> allMedia.filter { !it.isVideo }
            GalleryFilter.VIDEOS -> allMedia.filter { it.isVideo }
            GalleryFilter.LIVE -> allMedia.filter { it.isLivePhoto }
            GalleryFilter.FAVORITES -> allMedia.filter { it.isFavorite }
        }
    }

    BackHandler {
        when {
            externalPickedUri != null -> externalPickedUri = null
            viewerStartIndex != null -> viewerStartIndex = null
            else -> viewModel.navigateBack()
        }
    }

    if (externalPickedUri != null) {
        var extBmp by remember(externalPickedUri) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(externalPickedUri) {
            extBmp = ThumbnailLoader.loadFullPreviewBitmap(context, externalPickedUri.toString(), 1600)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            extBmp?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "Selected photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            IconButton(
                onClick = { externalPickedUri = null },
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back), tint = SoftWhite)
            }
        }
        return
    }

    val activeViewerIdx = viewerStartIndex
    if (activeViewerIdx != null && filtered.isNotEmpty()) {
        MediaViewerOverlay(
            items = filtered,
            initialIndex = activeViewerIdx.coerceIn(0, filtered.lastIndex),
            viewModel = viewModel,
            onClose = { viewerStartIndex = null }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { viewModel.navigateBack() },
                    modifier = Modifier.testTag("gallery_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back), tint = SoftWhite)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column {
                    Text("V-CAM GALLERY", style = MaterialTheme.typography.titleMedium, color = SoftWhite)
                    Text(
                        text = "${filtered.size} items • Offline MediaStore",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedGrey
                    )
                }
            }
            TextButton(
                onClick = {
                    pickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            ) {
                Text("BROWSE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        // Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(GalleryFilter.entries) { f ->
                val selected = filter == f
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primary else Graphite)
                        .clickable { filter = f }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = f.label.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) PureBlack else SoftWhite
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        tint = MutedGrey,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No captures in ${filter.label}",
                        style = MaterialTheme.typography.titleMedium,
                        color = SoftWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Photos, videos, and Live Photos save automatically here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGrey
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(filtered, key = { _, e -> e.id }) { idx, entry ->
                    GalleryThumbnailTile(
                        entry = entry,
                        onClick = { viewerStartIndex = idx }
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryThumbnailTile(
    entry: MediaEntryEntity,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var bmp by remember(entry.mediaUri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(entry.mediaUri) {
        bmp = ThumbnailLoader.loadThumbnail(context, entry.mediaUri, entry.isVideo, 280)
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(DeepCharcoal)
            .clickable(onClick = onClick)
    ) {
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = entry.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (entry.isLivePhoto) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .background(OverlayScrim, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.MotionPhotosOn,
                    contentDescription = "Live Photo",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("LIVE", style = MaterialTheme.typography.labelSmall, color = SoftWhite)
            }
        }
        if (entry.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .background(OverlayScrim, RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Movie,
                    contentDescription = "Video",
                    tint = SoftWhite,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                val secs = (entry.videoDurationMs / 1000L).coerceAtLeast(0L)
                Text(
                    String.format(Locale.US, "%d:%02d", secs / 60, secs % 60),
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftWhite
                )
            }
        }
        if (entry.isFavorite) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = "Favorite",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(14.dp)
            )
        }
    }
}

@Composable
private fun MediaViewerOverlay(
    items: List<MediaEntryEntity>,
    initialIndex: Int,
    viewModel: VCamViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = initialIndex) { items.size }
    val current = items.getOrNull(pagerState.currentPage) ?: return

    var playingMotion by remember(current.id) { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = items[page]
            if (item.isVideo || (playingMotion && page == pagerState.currentPage && item.motionClipPath != null)) {
                val targetUri = if (item.isVideo) {
                    Uri.parse(item.mediaUri)
                } else {
                    Uri.fromFile(File(item.motionClipPath!!))
                }
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            if (item.isVideo) setMediaController(controller)
                            setVideoURI(targetUri)
                            setOnCompletionListener {
                                if (!item.isVideo) playingMotion = false
                            }
                            start()
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                var bmp by remember(item.mediaUri) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(item.mediaUri) {
                    bmp = ThumbnailLoader.loadFullPreviewBitmap(context, item.mediaUri, 1800)
                }
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    bmp?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = item.displayName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(OverlayScrim)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back), tint = SoftWhite)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(current.displayName, style = MaterialTheme.typography.labelMedium, color = SoftWhite)
                Text(
                    text = if (current.isLivePhoto) "LIVE PHOTO • ${current.modeName}" else current.modeName,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (current.isLivePhoto) MaterialTheme.colorScheme.primary else MutedGrey
                )
            }
            IconButton(onClick = { showInfo = true }) {
                Icon(Icons.Outlined.Info, stringResource(R.string.cd_info), tint = SoftWhite)
            }
        }

        // Bottom Actions
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(OverlayScrim)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (current.isLivePhoto && current.motionClipPath != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { playingMotion = !playingMotion }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (playingMotion) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play_motion),
                            tint = PureBlack,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (playingMotion) "STOP MOTION" else "PLAY LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureBlack
                        )
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(Graphite)
                            .border(1.dp, HairlineDivider, RoundedCornerShape(6.dp))
                            .clickable { viewModel.exportLiveMotion(current) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdateAlt,
                            contentDescription = stringResource(R.string.cd_export_motion),
                            tint = SoftWhite,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("EXPORT MP4", style = MaterialTheme.typography.labelSmall, color = SoftWhite)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(onClick = { viewModel.toggleFavorite(current) }) {
                    Icon(
                        imageVector = if (current.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint = if (current.isFavorite) MaterialTheme.colorScheme.primary else SoftWhite
                    )
                }
                IconButton(onClick = {
                    val intent = viewModel.storageManager.buildShareIntent(current.mediaUri, current.mimeType)
                    context.startActivity(android.content.Intent.createChooser(intent, "Share via"))
                }) {
                    Icon(Icons.Outlined.Share, stringResource(R.string.cd_share), tint = SoftWhite)
                }
                IconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(Icons.Outlined.Delete, stringResource(R.string.cd_delete), tint = SoftWhite)
                }
            }
        }
    }

    if (showInfo) {
        val dateStr = remember(current.dateTakenMs) {
            SimpleDateFormat("yyyy-MM-dd  HH:mm:ss", Locale.US).format(Date(current.dateTakenMs))
        }
        AlertDialog(
            onDismissRequest = { showInfo = false },
            containerColor = DeepCharcoal,
            title = { Text("MEDIA DETAILS", style = MaterialTheme.typography.titleMedium, color = SoftWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("File", current.displayName)
                    InfoLine("Album", current.albumName)
                    InfoLine("Mode", current.modeName)
                    InfoLine("Resolution", "${current.width} × ${current.height}")
                    InfoLine("Size", MediaStorageManager.formatBytes(current.fileSizeBytes))
                    InfoLine("Captured", dateStr)
                    if (current.iso > 0) InfoLine("ISO", current.iso.toString())
                    if (current.shutterSpeedNs > 0L) {
                        InfoLine("Shutter", DeviceCapabilityDetector.formatShutterSpeed(current.shutterSpeedNs))
                    }
                    if (current.isLivePhoto) {
                        InfoLine("Live Clip", "${current.motionDurationMs / 1000f}s paired MP4")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) {
                    Text("CLOSE", color = MaterialTheme.colorScheme.primary)
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = DeepCharcoal,
            title = { Text("Delete media?", style = MaterialTheme.typography.titleMedium, color = SoftWhite) },
            text = {
                Text(
                    "This removes ${current.displayName} from your device gallery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedGrey
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteMedia(current)
                    if (items.size <= 1) onClose()
                }) {
                    Text("DELETE", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("CANCEL", color = SoftWhite)
                }
            }
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MutedGrey)
        Text(value, style = MaterialTheme.typography.labelSmall, color = SoftWhite)
    }
}
