package com.example

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.camera.VolumeKeyBehavior
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.OnboardingPermissionScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.PureBlack
import com.example.ui.theme.VCamTheme
import com.example.viewmodel.AppScreen
import com.example.viewmodel.VCamViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: VCamViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val screen by viewModel.currentScreen.collectAsStateWithLifecycle()

            VCamTheme(accentColor = Color(settings.accentGoldHex)) {
                Surface(modifier = Modifier.fillMaxSize(), color = PureBlack) {
                    Crossfade(
                        targetState = screen,
                        animationSpec = tween(if (settings.reducedAnimations) 0 else 180),
                        label = "screenTransition"
                    ) { target ->
                        when (target) {
                            AppScreen.Splash -> SplashScreen(
                                reducedAnimations = settings.reducedAnimations,
                                onFinished = { viewModel.onSplashFinished() }
                            )
                            AppScreen.Onboarding -> OnboardingPermissionScreen(
                                cameraGranted = viewModel.hasCameraPermission(),
                                audioGranted = viewModel.hasAudioPermission(),
                                permanentlyDeniedCamera = false,
                                onPermissionResult = { _, _, _ -> },
                                onProceed = { viewModel.onOnboardingComplete() }
                            )
                            AppScreen.Camera -> CameraScreen(viewModel = viewModel)
                            AppScreen.Gallery -> GalleryScreen(viewModel = viewModel)
                            AppScreen.Settings -> SettingsScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (viewModel.currentScreen.value == AppScreen.Camera &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            return when (viewModel.settings.value.volumeKeyBehavior) {
                VolumeKeyBehavior.SHUTTER -> {
                    viewModel.onShutterPressed()
                    true
                }
                VolumeKeyBehavior.ZOOM -> {
                    val delta = if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) 0.25f else -0.25f
                    viewModel.setZoom(viewModel.telemetry.value.zoomRatio + delta)
                    true
                }
                VolumeKeyBehavior.SYSTEM -> super.onKeyDown(keyCode, event)
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
