package com.example.camera

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages bounded-duration Live Photo / Motion Photo MP4 clips stored in app-private storage
 * and linked to their full-resolution primary JPEG in Room.
 *
 * Uses strict memory and duration bounds (1.5s–3.0s) so 2 GB RAM devices remain stable.
 */
class LivePhotoEngine(private val context: Context) {

    private val clipsDir: File
        get() = File(context.filesDir, "live_clips").apply { if (!exists()) mkdirs() }

    private var activeRecorder: MediaRecorder? = null
    private var activeClipFile: File? = null
    private var recordingStartedAtMs: Long = 0L

    fun createClipFile(baseName: String): File {
        return File(clipsDir, "${baseName}_MOTION.mp4")
    }

    @Suppress("DEPRECATION")
    fun prepareMotionRecorder(
        outputFile: File,
        videoSize: Size,
        orientationHint: Int,
        includeAudio: Boolean
    ): MediaRecorder? {
        releaseRecorder()
        return runCatching {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            if (includeAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setOutputFile(outputFile.absolutePath)
            // Keep motion clips efficient (720p max) for fast saving & low memory footprint
            val targetW = videoSize.width.coerceAtMost(1280)
            val targetH = videoSize.height.coerceAtMost(720)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoEncodingBitRate(4_000_000)
            recorder.setVideoFrameRate(30)
            recorder.setVideoSize(targetW, targetH)
            if (includeAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(96_000)
                recorder.setAudioSamplingRate(44_100)
            }
            recorder.setOrientationHint(orientationHint)
            recorder.setMaxDuration(3500)
            recorder.prepare()
            activeRecorder = recorder
            activeClipFile = outputFile
            recorder
        }.onFailure {
            runCatching { outputFile.delete() }
            activeRecorder = null
            activeClipFile = null
        }.getOrNull()
    }

    fun startRecording(): Boolean {
        val recorder = activeRecorder ?: return false
        return runCatching {
            recorder.start()
            recordingStartedAtMs = System.currentTimeMillis()
            true
        }.getOrDefault(false)
    }

    fun stopRecordingAndGetFile(): Pair<File, Long>? {
        val recorder = activeRecorder ?: return null
        val file = activeClipFile ?: return null
        val duration = (System.currentTimeMillis() - recordingStartedAtMs).coerceAtLeast(0L)
        activeRecorder = null
        activeClipFile = null
        return runCatching {
            recorder.stop()
            recorder.release()
            if (file.exists() && file.length() > 1024L) {
                file to duration
            } else {
                file.delete()
                null
            }
        }.getOrElse {
            runCatching { recorder.release() }
            runCatching { file.delete() }
            null
        }
    }

    fun releaseRecorder() {
        val recorder = activeRecorder
        activeRecorder = null
        activeClipFile = null
        if (recorder != null) {
            runCatching { recorder.reset() }
            runCatching { recorder.release() }
        }
    }

    fun cleanupOrphanClips(referencedPaths: Set<String>) {
        runCatching {
            clipsDir.listFiles()?.forEach { file ->
                if (file.absolutePath !in referencedPaths &&
                    System.currentTimeMillis() - file.lastModified() > 60_000L
                ) {
                    file.delete()
                }
            }
        }
    }

    companion object {
        fun generateBaseFileName(timestampMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            return "V-CAM_${fmt.format(Date(timestampMs))}"
        }
    }
}
