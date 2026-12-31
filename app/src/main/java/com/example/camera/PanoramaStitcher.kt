package com.example.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader

/**
 * Memory-safe horizontal panorama stitcher with feathered alpha overlap blending.
 * Caps frame height to avoid OOM on 2 GB RAM devices.
 */
object PanoramaStitcher {

    fun stitchHorizontally(frames: List<Bitmap>, overlapFraction: Float = 0.22f): Bitmap? {
        if (frames.size < 2) return null
        val maxFrameHeight = 1280
        val scaled = frames.map { bmp ->
            if (bmp.height > maxFrameHeight) {
                val scale = maxFrameHeight.toFloat() / bmp.height
                Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), maxFrameHeight, true)
            } else {
                bmp
            }
        }

        val targetHeight = scaled.minOf { it.height }
        val overlapPx = (scaled.first().width * overlapFraction).toInt().coerceAtLeast(24)
        var totalWidth = scaled.first().width
        for (i in 1 until scaled.size) {
            totalWidth += (scaled[i].width - overlapPx).coerceAtLeast(1)
        }
        // Cap max output width conservatively for 2 GB RAM stability
        val safeMaxWidth = 6400
        val outputScale = if (totalWidth > safeMaxWidth) safeMaxWidth.toFloat() / totalWidth else 1f
        val outW = (totalWidth * outputScale).toInt().coerceAtLeast(1)
        val outH = (targetHeight * outputScale).toInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        var cursorX = 0f
        scaled.forEachIndexed { idx, frame ->
            val drawW = frame.width * outputScale
            val drawH = frame.height * outputScale
            val drawOverlap = overlapPx * outputScale
            val topY = (outH - drawH) * 0.5f

            if (idx == 0) {
                canvas.drawBitmap(
                    frame,
                    null,
                    android.graphics.RectF(0f, topY, drawW, topY + drawH),
                    paint
                )
                cursorX = drawW - drawOverlap
            } else {
                // Feather left seam smoothly over overlap region
                val temp = Bitmap.createBitmap(
                    drawW.toInt().coerceAtLeast(1),
                    drawH.toInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                val tempCanvas = Canvas(temp)
                tempCanvas.drawBitmap(
                    frame,
                    null,
                    android.graphics.RectF(0f, 0f, temp.width.toFloat(), temp.height.toFloat()),
                    paint
                )
                val maskPaint = Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(
                        0f, 0f, drawOverlap.coerceAtLeast(4f), 0f,
                        intArrayOf(0x00FFFFFF, 0xFFFFFFFF.toInt()),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                tempCanvas.drawRect(0f, 0f, drawOverlap.coerceAtLeast(4f), temp.height.toFloat(), maskPaint)
                canvas.drawBitmap(temp, cursorX, topY, paint)
                temp.recycle()
                cursorX += drawW - drawOverlap
            }
        }

        scaled.forEachIndexed { index, bmp ->
            if (bmp !== frames[index]) bmp.recycle()
        }
        return result
    }
}
