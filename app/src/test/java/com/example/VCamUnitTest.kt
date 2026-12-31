package com.example

import com.example.camera.DeviceCapabilityDetector
import com.example.data.MediaStorageManager
import com.example.data.SettingsManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VCamUnitTest {

    @Test
    fun `app name matches V-CAM`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("V-CAM", context.getString(R.string.app_name))
    }

    @Test
    fun `timestamp naming follows V-CAM convention`() {
        val name = MediaStorageManager.generateTimestampName(1700000000000L)
        assertTrue("Expected V-CAM_ prefix, got $name", name.startsWith("V-CAM_"))
        assertEquals("Expected V-CAM_YYYYMMDD_HHMMSS length", 21, name.length)
    }

    @Test
    fun `shutter speed formatting handles auto fast and slow values`() {
        assertEquals("AUTO", DeviceCapabilityDetector.formatShutterSpeed(0L))
        assertEquals("1/1000s", DeviceCapabilityDetector.formatShutterSpeed(1_000_000L))
        assertEquals("1/125s", DeviceCapabilityDetector.formatShutterSpeed(8_000_000L))
        assertEquals("1.0s", DeviceCapabilityDetector.formatShutterSpeed(1_000_000_000L))
    }

    @Test
    fun `storage byte formatting produces readable units`() {
        assertEquals("0 B", MediaStorageManager.formatBytes(0L))
        assertEquals("512 KB", MediaStorageManager.formatBytes(512L * 1024L))
        assertEquals("2.0 MB", MediaStorageManager.formatBytes(2L * 1024L * 1024L))
    }

    @Test
    fun `settings manager persists offline camera preferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SettingsManager(context)
        manager.update {
            it.copy(
                livePhotoDurationMs = 2500,
                showHistogram = true,
                mirrorSelfie = false
            )
        }
        val reloaded = SettingsManager(context)
        assertEquals(2500, reloaded.settings.value.livePhotoDurationMs)
        assertTrue(reloaded.settings.value.showHistogram)
        assertEquals(false, reloaded.settings.value.mirrorSelfie)
    }
}
