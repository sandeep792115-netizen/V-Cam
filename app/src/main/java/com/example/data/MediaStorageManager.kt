package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.location.Location
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageInfo(
    val availableBytes: Long,
    val totalBytes: Long,
    val usedByAppClipsBytes: Long
) {
    val isLowStorage: Boolean get() = availableBytes in 1L until (200L * 1024 * 1024)
    val isCriticallyLow: Boolean get() = availableBytes in 1L until (60L * 1024 * 1024)
    val usedPercent: Float
        get() = if (totalBytes > 0L) ((totalBytes - availableBytes).toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

/**
 * Handles automatic MediaStore gallery saving (API 24–37+), mirror selfie, watermark,
 * EXIF orientation, software portrait blur fallback, independent Live Photo export,
 * and safe FileProvider sharing.
 */
class MediaStorageManager(private val context: Context) {

    fun getStorageInfo(): StorageInfo {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val stat = runCatching { StatFs(dir.absolutePath) }.getOrNull()
        val avail = stat?.availableBytes ?: 0L
        val total = stat?.totalBytes ?: 0L
        val clipsBytes = runCatching {
            File(context.filesDir, "live_clips").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
        return StorageInfo(avail, total, clipsBytes)
    }

    suspend fun saveJpegBytes(
        jpegBytes: ByteArray,
        albumName: String,
        jpegQuality: Int,
        mirrorHorizontally: Boolean,
        watermarkEnabled: Boolean,
        dateWatermark: Boolean,
        portraitBlurStrength: Float = 0f,
        focusXFraction: Float = 0.5f,
        focusYFraction: Float = 0.5f,
        location: Location? = null,
        baseName: String = generateTimestampName(),
        isRawDng: Boolean = false
    ): SavedMediaResult? = withContext(Dispatchers.IO) {
        val sanitizedAlbum = albumName.trim().ifEmpty { "V-CAM" }.replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
        val extension = if (isRawDng) "dng" else "jpg"
        val mimeType = if (isRawDng) "image/x-adobe-dng" else "image/jpeg"
        val displayName = "${baseName}.${extension}"

        val finalBytes: ByteArray
        val width: Int
        val height: Int

        if (!isRawDng && (mirrorHorizontally || watermarkEnabled || dateWatermark || portraitBlurStrength > 0.05f)) {
            val processed = processBitmap(
                rawBytes = jpegBytes,
                jpegQuality = jpegQuality,
                mirror = mirrorHorizontally,
                watermark = watermarkEnabled,
                dateStamp = dateWatermark,
                portraitBlur = portraitBlurStrength,
                focusX = focusXFraction,
                focusY = focusYFraction
            )
            finalBytes = processed.bytes
            width = processed.width
            height = processed.height
        } else {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, opts)
            finalBytes = jpegBytes
            width = opts.outWidth.coerceAtLeast(0)
            height = opts.outHeight.coerceAtLeast(0)
        }

        val uri = insertImageIntoMediaStore(displayName, mimeType, sanitizedAlbum, finalBytes, location)
            ?: return@withContext null

        SavedMediaResult(
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            width = width,
            height = height,
            fileSizeBytes = finalBytes.size.toLong(),
            albumName = sanitizedAlbum
        )
    }

    suspend fun saveBitmapAsJpeg(
        bitmap: Bitmap,
        albumName: String,
        jpegQuality: Int,
        watermarkEnabled: Boolean = false,
        dateWatermark: Boolean = false,
        baseName: String = generateTimestampName()
    ): SavedMediaResult? = withContext(Dispatchers.IO) {
        val out = ByteArrayOutputStream()
        val working = if (watermarkEnabled || dateWatermark) {
            bitmap.copy(Bitmap.Config.ARGB_8888, true).also {
                drawWatermark(Canvas(it), it.width, it.height, watermarkEnabled, dateWatermark)
            }
        } else bitmap
        working.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(70, 100), out)
        val bytes = out.toByteArray()
        val w = working.width
        val h = working.height
        if (working !== bitmap) working.recycle()

        val sanitizedAlbum = albumName.trim().ifEmpty { "V-CAM" }
        val displayName = "${baseName}.jpg"
        val uri = insertImageIntoMediaStore(displayName, "image/jpeg", sanitizedAlbum, bytes, null)
            ?: return@withContext null

        SavedMediaResult(uri, displayName, "image/jpeg", w, h, bytes.size.toLong(), sanitizedAlbum)
    }

    fun createPendingVideoDestination(
        albumName: String,
        baseName: String = generateTimestampName()
    ): VideoDestination? {
        val sanitizedAlbum = albumName.trim().ifEmpty { "V-CAM" }
        val displayName = "${baseName}.mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$sanitizedAlbum")
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            VideoDestination(uri = uri, file = null, displayName = displayName, albumName = sanitizedAlbum)
        } else {
            val moviesDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                sanitizedAlbum
            )
            if (!moviesDir.exists() && !moviesDir.mkdirs()) return null
            val file = File(moviesDir, displayName)
            VideoDestination(uri = Uri.fromFile(file), file = file, displayName = displayName, albumName = sanitizedAlbum)
        }
    }

    fun finalizeVideoDestination(dest: VideoDestination): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            runCatching { context.contentResolver.update(dest.uri, values, null, null) }
            runCatching {
                context.contentResolver.openFileDescriptor(dest.uri, "r")?.use { it.statSize } ?: 0L
            }.getOrDefault(0L)
        } else {
            val file = dest.file ?: return 0L
            MediaScannerConnection.scanFile(
                context,
                arrayOf(file.absolutePath),
                arrayOf("video/mp4"),
                null
            )
            file.length()
        }
    }

    fun abortVideoDestination(dest: VideoDestination) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.contentResolver.delete(dest.uri, null, null) }
        } else {
            runCatching { dest.file?.delete() }
        }
    }

    suspend fun exportMotionClipToGallery(
        clipFile: File,
        albumName: String,
        displayBaseName: String
    ): Uri? = withContext(Dispatchers.IO) {
        if (!clipFile.exists()) return@withContext null
        val dest = createPendingVideoDestination(albumName, "${displayBaseName}_MOTION") ?: return@withContext null
        val copied = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.openOutputStream(dest.uri)?.use { out ->
                    FileInputStream(clipFile).use { input -> input.copyTo(out) }
                }
            } else {
                val target = dest.file ?: return@runCatching false
                FileInputStream(clipFile).use { input ->
                    FileOutputStream(target).use { out -> input.copyTo(out) }
                }
            }
            true
        }.getOrDefault(false)
        if (copied) {
            finalizeVideoDestination(dest)
            dest.uri
        } else {
            abortVideoDestination(dest)
            null
        }
    }

    suspend fun deleteMediaUri(uriString: String, motionClipPath: String?): Boolean =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val deleted = runCatching {
                if (uri.scheme == "file") {
                    uri.path?.let { File(it).delete() } ?: false
                } else {
                    context.contentResolver.delete(uri, null, null) > 0
                }
            }.getOrDefault(false)
            motionClipPath?.let { path ->
                runCatching { File(path).delete() }
            }
            deleted
        }

    fun buildShareIntent(uriString: String, mimeType: String, motionClipPath: String? = null): Intent {
        val targetUri = if (motionClipPath != null && mimeType.startsWith("video/")) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(motionClipPath)
            )
        } else {
            Uri.parse(uriString)
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, targetUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun insertImageIntoMediaStore(
        displayName: String,
        mimeType: String,
        albumName: String,
        bytes: ByteArray,
        location: Location?
    ): Uri? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$albumName")
                    put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                } ?: run {
                    context.contentResolver.delete(uri, null, null)
                    return@runCatching null
                }
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                context.contentResolver.update(uri, done, null, null)
                uri
            } else {
                val picturesDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    albumName
                )
                if (!picturesDir.exists() && !picturesDir.mkdirs()) return@runCatching null
                val outFile = File(picturesDir, displayName)
                FileOutputStream(outFile).use { it.write(bytes); it.flush() }
                if (location != null && mimeType == "image/jpeg") {
                    runCatching {
                        val exif = ExifInterface(outFile.absolutePath)
                        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, toExifDms(location.latitude))
                        exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, if (location.latitude >= 0.0) "N" else "S")
                        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, toExifDms(location.longitude))
                        exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, if (location.longitude >= 0.0) "E" else "W")
                        exif.saveAttributes()
                    }
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(outFile.absolutePath),
                    arrayOf(mimeType),
                    null
                )
                Uri.fromFile(outFile)
            }
        }.getOrNull()
    }

    private data class ProcessedImage(val bytes: ByteArray, val width: Int, val height: Int)

    private fun processBitmap(
        rawBytes: ByteArray,
        jpegQuality: Int,
        mirror: Boolean,
        watermark: Boolean,
        dateStamp: Boolean,
        portraitBlur: Float,
        focusX: Float,
        focusY: Float
    ): ProcessedImage {
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: return ProcessedImage(rawBytes, 0, 0)

        var working: Bitmap = if (mirror) {
            val matrix = Matrix().apply { preScale(-1f, 1f) }
            Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true).also {
                if (it !== original) original.recycle()
            }
        } else {
            original.copy(Bitmap.Config.ARGB_8888, true).also { original.recycle() }
        }

        if (portraitBlur > 0.05f) {
            working = applySoftwarePortraitBlur(working, portraitBlur, focusX, focusY)
        }

        if (watermark || dateStamp) {
            drawWatermark(Canvas(working), working.width, working.height, watermark, dateStamp)
        }

        val out = ByteArrayOutputStream()
        working.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 100), out)
        val result = ProcessedImage(out.toByteArray(), working.width, working.height)
        working.recycle()
        return result
    }

    /**
     * Memory-safe radial feather software portrait blur when hardware depth is unavailable.
     * Clearly disclosed in UI as software bokeh fallback.
     */
    private fun applySoftwarePortraitBlur(
        source: Bitmap,
        strength: Float,
        focusX: Float,
        focusY: Float
    ): Bitmap {
        val scale = (0.14f - strength * 0.06f).coerceIn(0.06f, 0.16f)
        val smallW = (source.width * scale).toInt().coerceAtLeast(16)
        val smallH = (source.height * scale).toInt().coerceAtLeast(16)
        val down = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val blurred = Bitmap.createScaledBitmap(down, source.width, source.height, true)
        down.recycle()

        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawBitmap(blurred, 0f, 0f, null)
        blurred.recycle()

        val sharpLayer = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val sharpCanvas = Canvas(sharpLayer)
        sharpCanvas.drawBitmap(source, 0f, 0f, null)

        val cx = source.width * focusX.coerceIn(0.15f, 0.85f)
        val cy = source.height * focusY.coerceIn(0.15f, 0.85f)
        val radius = kotlin.math.min(source.width, source.height) * (0.48f - strength * 0.12f)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            shader = RadialGradient(
                cx, cy, radius.coerceAtLeast(60f),
                intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        sharpCanvas.drawRect(0f, 0f, source.width.toFloat(), source.height.toFloat(), maskPaint)
        canvas.drawBitmap(sharpLayer, 0f, 0f, null)
        sharpLayer.recycle()
        source.recycle()
        return result
    }

    private fun drawWatermark(
        canvas: Canvas,
        width: Int,
        height: Int,
        brandMark: Boolean,
        dateStamp: Boolean
    ) {
        val textSize = (kotlin.math.min(width, height) * 0.024f).coerceAtLeast(20f)
        val pad = textSize * 1.1f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 245, 245, 242)
            this.textSize = textSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setShadowLayer(4f, 0f, 2f, Color.argb(180, 0, 0, 0))
        }
        val goldPaint = Paint(paint).apply {
            color = Color.argb(235, 199, 166, 106)
        }
        val baseline = height - pad
        if (brandMark) {
            canvas.drawText("V-CAM", pad, baseline, goldPaint)
        }
        if (dateStamp) {
            val stamp = SimpleDateFormat("yyyy.MM.dd  HH:mm", Locale.US).format(Date())
            val w = paint.measureText(stamp)
            canvas.drawText(stamp, width - pad - w, baseline, paint)
        }
    }

    companion object {
        fun generateTimestampName(timestampMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            return "V-CAM_${fmt.format(Date(timestampMs))}"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                else -> String.format(Locale.US, "%.0f KB", kb)
            }
        }

        private fun toExifDms(coord: Double): String {
            val absVal = kotlin.math.abs(coord)
            val degrees = absVal.toInt()
            val minutesFull = (absVal - degrees) * 60.0
            val minutes = minutesFull.toInt()
            val seconds = ((minutesFull - minutes) * 60.0 * 1000.0).toInt()
            return "$degrees/1,$minutes/1,$seconds/1000"
        }
    }
}

data class SavedMediaResult(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val albumName: String
)

data class VideoDestination(
    val uri: Uri,
    val file: File?,
    val displayName: String,
    val albumName: String
)
