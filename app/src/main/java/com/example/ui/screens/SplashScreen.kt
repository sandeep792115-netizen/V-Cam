package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.VCamApertureMark
import com.example.ui.theme.MutedGrey
import com.example.ui.theme.PureBlack
import com.example.ui.theme.SoftWhite
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    reducedAnimations: Boolean,
    onFinished: () -> Unit
) {
    val alpha = remember { Animatable(if (reducedAnimations) 1f else 0f) }
    val rotation = remember { Animatable(if (reducedAnimations) 0f else -28f) }

    LaunchedEffect(Unit) {
        if (!reducedAnimations) {
            alpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
            rotation.animateTo(0f, tween(480, easing = FastOutSlowInEasing))
            delay(320)
        } else {
            delay(280)
        }
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.alpha(alpha.value)
        ) {
            VCamApertureMark(
                modifier = Modifier.size(92.dp),
                accentColor = MaterialTheme.colorScheme.primary,
                rotationDegrees = rotation.value
            )
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "V-CAM",
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 6.sp),
                color = SoftWhite
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "PRECISION OFFLINE OPTICS",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.5.sp),
                color = MutedGrey
            )
        }
    }
}
